package dev.voicepanel.core;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Per-port data outside shared profiles. Migration runs on the Remote Apps worker. */
record LocalStorage(Path base, int port) {
  private Path root() {
    return base.resolve("TeamSpeak6Addon");
  }

  private Path legacy() {
    return base.resolve("TS6VoicePanel");
  }

  Path keyFile() {
    return root().resolve("remote-" + port + ".key");
  }

  Path ranks() {
    return root().resolve("ranks-" + port);
  }

  boolean usable() {
    return Files.notExists(root(), NOFOLLOW_LINKS) || Files.isDirectory(root(), NOFOLLOW_LINKS);
  }

  void migrateKey() {
    try {
      if (!usable() || !Files.isDirectory(legacy(), NOFOLLOW_LINKS)) return;
      Path source = legacy().resolve(keyFile().getFileName());
      Path skipped = root().resolve("remote-" + port + ".migrated");
      if (!Files.isRegularFile(source, NOFOLLOW_LINKS) || !Files.notExists(skipped, NOFOLLOW_LINKS))
        return;
      if (Files.isRegularFile(keyFile(), NOFOLLOW_LINKS)) {
        // Never resurrect the old credential if the current one is revoked later.
        Files.createFile(skipped);
        return;
      }
      if (!Files.notExists(keyFile(), NOFOLLOW_LINKS)
          || Files.size(source) == 0
          || Files.size(source) >= 4096) return;
      Files.createDirectories(root());
      Files.move(source, keyFile());
      removeIfEmpty(legacy());
    } catch (IOException | SecurityException ignored) {
      // Leave blocked files for the next activation. Pairing can still run in memory.
    }
  }

  void migrateRanks() {
    try {
      if (!usable() || !Files.isDirectory(legacy(), NOFOLLOW_LINKS)) return;
      Path source = legacy().resolve(ranks().getFileName());
      if (!Files.isDirectory(source, NOFOLLOW_LINKS)) return;
      Files.createDirectories(ranks());
      if (!Files.isDirectory(ranks(), NOFOLLOW_LINKS)) return;
      try (var files = Files.newDirectoryStream(source, "*.json")) {
        for (Path file : files) {
          if (Thread.currentThread().isInterrupted()) return;
          if (!GroupCache.isCacheFile(file) || !Files.isRegularFile(file, NOFOLLOW_LINKS)) continue;
          Path target = ranks().resolve(file.getFileName());
          try {
            if (Files.notExists(target, NOFOLLOW_LINKS)) Files.move(file, target);
          } catch (IOException | SecurityException ignored) {
            // A locked file must not block other servers or overwrite a concurrent save.
          }
        }
      }
      removeIfEmpty(source);
      removeIfEmpty(legacy());
    } catch (IOException | RuntimeException ignored) {
      // A missing or unreadable cache does not affect live ranks.
    }
  }

  private static void removeIfEmpty(Path folder) {
    try {
      if (Files.isDirectory(folder, NOFOLLOW_LINKS)) Files.delete(folder);
    } catch (IOException | SecurityException ignored) {
      // Other ports, conflicts and unrelated files stay in place.
    }
  }
}
