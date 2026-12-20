package dev.voicepanel.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalStorageTest {
  @TempDir Path base;

  private Path legacy() throws IOException {
    return Files.createDirectories(base.resolve("TS6VoicePanel"));
  }

  @Test
  void freshInstallDoesNotCreateUnnecessaryFiles() throws IOException {
    var storage = new LocalStorage(base, 5899);
    storage.migrateKey();
    storage.migrateRanks();
    try (var files = Files.list(base)) {
      assertEquals(0, files.count());
    }
  }

  @Test
  void movesOnlyTheSelectedPortAndLeavesUnrelatedFiles() throws IOException {
    Path old = legacy();
    Files.writeString(old.resolve("remote-6500.key"), "test-pairing");
    Path other = Files.writeString(old.resolve("remote-5899.key"), "other");
    Path note = Files.writeString(old.resolve("note.txt"), "keep");
    var storage = new LocalStorage(base, 6500);
    storage.migrateKey();
    storage.migrateKey();
    assertEquals("test-pairing", Files.readString(base.resolve("TeamSpeak6Addon/remote-6500.key")));
    assertFalse(Files.exists(old.resolve("remote-6500.key")));
    assertEquals("other", Files.readString(other));
    assertEquals("keep", Files.readString(note));
  }

  @Test
  void preservesCurrentKeyAndNeverRestoresAnOlderKeyAfterRevocation() throws IOException {
    var storage = new LocalStorage(base, 5899);
    Path old = Files.writeString(legacy().resolve("remote-5899.key"), "old");
    Files.createDirectories(storage.keyFile().getParent());
    Files.writeString(storage.keyFile(), "current");
    storage.migrateKey();
    assertEquals("current", Files.readString(storage.keyFile()));
    assertEquals("old", Files.readString(old));
    Files.delete(storage.keyFile());
    storage.migrateKey();
    assertFalse(Files.exists(storage.keyFile()));
  }

  @Test
  void retriesAfterDestinationBecomesAvailable() throws IOException {
    var storage = new LocalStorage(base, 5899);
    Path source = Files.writeString(legacy().resolve("remote-5899.key"), "fixture");
    Path blocked = Files.createFile(storage.keyFile().getParent());
    storage.migrateKey();
    assertEquals("fixture", Files.readString(source));
    Files.delete(blocked);
    storage.migrateKey();
    assertEquals("fixture", Files.readString(storage.keyFile()));
    assertFalse(Files.exists(source.getParent()));
  }

  @Test
  void rejectsNonFilesAndOversizedKeys() throws IOException {
    var storage = new LocalStorage(base, 5899);
    Path source = Files.createDirectory(legacy().resolve("remote-5899.key"));
    storage.migrateKey();
    assertTrue(Files.isDirectory(source));
    Files.delete(source);
    Files.writeString(source, "x".repeat(4096));
    storage.migrateKey();
    assertTrue(Files.exists(source));
    assertFalse(Files.exists(storage.keyFile()));
  }

  @Test
  void migratesRealCacheFormatOnlyAfterOptInAndPreservesExpiry() throws IOException {
    long now = System.currentTimeMillis();
    Path old = legacy().resolve("ranks-5899");
    var event =
        JsonParser.parseString("{'type':0,'data':[{'id':'7','nameMode':1,'name':'Sr Mod'}]}")
            .getAsJsonObject();
    new GroupCache(old).save("server", GroupDirectory.EMPTY.update(event, now));
    var storage = new LocalStorage(base, 5899);
    var remote = new Remote(storage, "test");
    storage.migrateKey();
    assertNull(remote.activeCache());
    assertTrue(Files.exists(old));
    assertFalse(Files.exists(storage.ranks()));
    remote.remember(true);
    var cache = remote.activeCache();
    assertEquals("Sr Mod", cache.load("server", now).server().labels().get("7").name());
    assertEquals(GroupDirectory.EMPTY, cache.load("server", now + GroupDirectory.TTL));
    assertFalse(Files.exists(old));
    remote.remember(false);
    assertNull(remote.activeCache());
    assertTrue(Files.isDirectory(storage.ranks()));
  }

  @Test
  void resumesPartialRankMigrationWithoutOverwritingOrMovingUnknownData() throws IOException {
    var storage = new LocalStorage(base, 5899);
    Path old = Files.createDirectories(legacy().resolve("ranks-5899"));
    String a = "a".repeat(64) + ".json", b = "b".repeat(64) + ".json";
    Files.writeString(old.resolve(a), "old");
    Files.writeString(old.resolve(b), "remaining");
    Files.writeString(old.resolve("notes.json"), "unrelated");
    Files.createDirectories(storage.ranks());
    Files.writeString(storage.ranks().resolve(a), "new");
    storage.migrateRanks();
    storage.migrateRanks();
    assertEquals("new", Files.readString(storage.ranks().resolve(a)));
    assertEquals("old", Files.readString(old.resolve(a)));
    assertEquals("unrelated", Files.readString(old.resolve("notes.json")));
    assertEquals("remaining", Files.readString(storage.ranks().resolve(b)));
    assertFalse(Files.exists(old.resolve(b)));
  }
}
