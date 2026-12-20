package dev.voicepanel.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;

/** Optional per-server cache. All file access happens on the Remote Apps worker. */
final class GroupCache {
  private static final int LIMIT = 1024 * 1024;
  private final Path folder;

  GroupCache(Path folder) {
    this.folder = folder;
  }

  static boolean isCacheFile(Path path) {
    return path.getFileName().toString().matches("[0-9a-f]{64}\\.json");
  }

  void prune(long now) {
    if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return;
    try (var files = Files.newDirectoryStream(folder, "*.json")) {
      for (Path path : files) {
        if (isCacheFile(path)
            && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
            && now - Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS).toMillis()
                >= GroupDirectory.TTL) Files.deleteIfExists(path);
      }
    } catch (IOException | RuntimeException ignored) {
      // Loading still enforces the age of each individual list.
    }
  }

  private Path file(String uid) {
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
      return folder.resolve(HexFormat.of().formatHex(hash) + ".json");
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private static GroupDirectory.Table read(JsonObject p, long now) {
    if (!p.has("time")) return GroupDirectory.Table.EMPTY;
    long time = p.get("time").getAsLong();
    var t = GroupDirectory.parse(p, time, false);
    return t != null && t.current(now) ? t : GroupDirectory.Table.EMPTY;
  }

  GroupDirectory load(String uid, long now) {
    if (uid.isBlank()) return GroupDirectory.EMPTY;
    try {
      Path path = file(uid);
      if (Files.isSymbolicLink(folder) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
        return GroupDirectory.EMPTY;
      try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
        byte[] bytes = in.readNBytes(LIMIT + 1);
        if (bytes.length > LIMIT) return GroupDirectory.EMPTY;
        var root =
            JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        return new GroupDirectory(
            read(Roster.obj(root, "server"), now), read(Roster.obj(root, "channel"), now));
      }
    } catch (IOException | RuntimeException badCache) {
      return GroupDirectory.EMPTY;
    }
  }

  private static JsonObject encode(GroupDirectory.Table table) {
    JsonObject result = new JsonObject();
    result.addProperty("time", table.time());
    JsonArray rows = new JsonArray();
    table
        .labels()
        .forEach(
            (id, rank) -> {
              JsonObject row = new JsonObject();
              row.addProperty("id", id);
              row.addProperty("name", rank.name());
              row.addProperty("nameMode", rank.mode());
              row.addProperty("sortId", rank.sort());
              rows.add(row);
            });
    result.add("data", rows);
    return result;
  }

  void save(String uid, GroupDirectory groups) {
    if (uid.isBlank() || (!groups.server().live() && !groups.channel().live())) return;
    try {
      if (Files.isSymbolicLink(folder)) return;
      Files.createDirectories(folder);
      JsonObject root = new JsonObject();
      root.add("server", encode(groups.server()));
      root.add("channel", encode(groups.channel()));
      byte[] data = root.toString().getBytes(StandardCharsets.UTF_8);
      if (data.length > LIMIT) return;
      Path temp = Files.createTempFile(folder, "groups-", ".tmp");
      try {
        Files.write(temp, data, LinkOption.NOFOLLOW_LINKS);
        try {
          Files.move(
              temp, file(uid), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
          Files.move(temp, file(uid), StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(temp);
      }
    } catch (IOException | RuntimeException unavailable) {
      // The live directory still works on read-only filesystems.
    }
  }
}
