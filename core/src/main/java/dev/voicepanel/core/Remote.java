package dev.voicepanel.core;

import static dev.voicepanel.core.Roster.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.*;

final class Remote {
  enum Status {
    OFFLINE,
    APPROVAL,
    DENIED,
    ONLINE,
    INVALID
  }

  record View(Status status, Channel channel) {}

  static final View OFF = new View(Status.OFFLINE, Channel.EMPTY);
  private final LocalStorage storage;
  private final Path keyFile;
  private final int port;
  private final String description;
  private GroupCache cache;
  private volatile boolean remember;
  private volatile View current = OFF;
  private Thread worker;

  private record Update(long time, String type, JsonObject payload) {}

  Remote(LocalStorage storage, String description) {
    this.storage = storage;
    this.port = storage.port();
    this.keyFile = storage.keyFile();
    this.description = description;
  }

  // Called on the worker before authentication and when the setting changes at runtime.
  GroupCache activeCache() {
    if (!remember) {
      cache = null;
    } else if (cache == null && storage.usable()) {
      storage.migrateRanks();
      cache = new GroupCache(storage.ranks());
    }
    return cache;
  }

  void remember(boolean enabled) {
    remember = enabled;
  }

  View view() {
    return current;
  }

  synchronized void start() {
    if (worker != null) return;
    worker = Thread.ofPlatform().daemon().name("TeamSpeak 6 HUD").unstarted(this::run);
    worker.start();
  }

  synchronized void stop() {
    Thread old = worker;
    worker = null;
    if (old != null) old.interrupt();
    current = OFF;
  }

  private synchronized boolean running() {
    return Thread.currentThread() == worker;
  }

  private synchronized void publish(View view) {
    if (running()) current = view;
  }

  /**
   * Persist only the local Remote Apps credential, outside of shared LabyMod profiles. The key is
   * scoped to the configured loopback port and is never logged.
   */
  private String loadKey() {
    try {
      if (!storage.usable()) return "";
      if (Files.isRegularFile(keyFile, java.nio.file.LinkOption.NOFOLLOW_LINKS)
          && Files.size(keyFile) < 4096) return Files.readString(keyFile).strip();
    } catch (IOException | SecurityException ignored) {
    }
    return "";
  }

  private void saveKey(String key) {
    try {
      if (!storage.usable()) return;
      Files.createDirectories(keyFile.getParent());
      if (Files.isSymbolicLink(keyFile)) return;
      if (key.isEmpty()) {
        Files.deleteIfExists(keyFile);
        return;
      }
      if (keyFile.getFileSystem().supportedFileAttributeViews().contains("posix")) {
        var mode = java.nio.file.attribute.PosixFilePermissions.fromString("rw-------");
        if (!Files.exists(keyFile))
          Files.createFile(
              keyFile, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(mode));
        else Files.setPosixFilePermissions(keyFile, mode);
      }
      Files.writeString(
          keyFile,
          key,
          java.nio.file.StandardOpenOption.CREATE,
          java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
          java.nio.file.LinkOption.NOFOLLOW_LINKS);
    } catch (IOException | SecurityException | UnsupportedOperationException ignored) {
      // Session-only pairing if storage is read-only or secure file options are unavailable.
    }
  }

  private void authenticate(WebSocket ws, String key) throws Exception {
    JsonObject auth = new JsonObject(), payload = new JsonObject(), content = new JsonObject();
    auth.addProperty("type", "auth");
    payload.addProperty("identifier", "dev.voicepanel.tsvoice");
    payload.addProperty("name", "TeamSpeak 6");
    payload.addProperty("version", "1.0.0");
    payload.addProperty("description", description);
    content.addProperty("apiKey", key);
    payload.add("content", content);
    auth.add("payload", payload);
    ws.sendText(auth.toString(), true).get(4, TimeUnit.SECONDS);
  }

  // TS6 sends the full connection list only on the first auth of a socket.
  // Keep the event stream alive while a short, read-only connection obtains
  // the roster. A failed refresh never revokes the existing pairing.
  private final class SnapshotRequest implements AutoCloseable {
    private final Inbox inbox = new Inbox();
    private final CompletableFuture<WebSocket> opening;
    private final long deadline = System.nanoTime() + 4_000_000_000L;
    private boolean sent;

    SnapshotRequest(HttpClient http, URI uri) {
      opening =
          http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(3)).buildAsync(uri, inbox);
    }

    JsonObject poll(String key) throws InterruptedException {
      if (!sent && opening.isDone()) {
        try {
          authenticate(opening.join(), key);
          sent = true;
        } catch (InterruptedException stopped) {
          throw stopped;
        } catch (Exception failed) {
          inbox.closed = true;
        }
      }
      String raw;
      while ((raw = inbox.messages.poll()) != null) {
        try {
          JsonObject event = JsonParser.parseString(raw).getAsJsonObject();
          if (!"auth".equals(str(event, "type"))) continue;
          inbox.closed = true;
          String code = str(obj(event, "status"), "code");
          JsonObject p = obj(event, "payload");
          if ((code.isEmpty() || code.equals("0") || code.equals("200")) && p.has("connections"))
            return p;
        } catch (RuntimeException malformed) {
          // Ignore unrelated or malformed frames on this short-lived socket.
        }
      }
      return null;
    }

    boolean expired(long now) {
      return inbox.closed || now - deadline >= 0;
    }

    @Override
    public void close() {
      opening.thenAccept(WebSocket::abort);
    }
  }

  private void run() {
    storage.migrateKey();
    activeCache();
    String key = loadKey();
    URI uri = URI.create("ws://127.0.0.1:" + port + "/");
    HttpClient http =
        HttpClient.newBuilder()
            .proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    try {
      while (running()) {
        WebSocket socket = null;
        SnapshotRequest request = null;
        Inbox inbox = new Inbox();
        try {
          socket =
              http.newWebSocketBuilder()
                  .connectTimeout(Duration.ofSeconds(4))
                  .buildAsync(uri, inbox)
                  .get(6, TimeUnit.SECONDS);
          if (!running()) return;
          authenticate(socket, key);
          if (key.isEmpty()) publish(new View(Status.APPROVAL, Channel.EMPTY));
          Roster roster = new Roster();
          ArrayDeque<Update> recent = new ArrayDeque<>();
          boolean accepted = false;
          int retries = 0;
          long refresh = 0, lastPing = System.nanoTime(), sent = lastPing;
          while (running()) {
            String msg = inbox.messages.poll(request == null ? 250 : 40, TimeUnit.MILLISECONDS);
            long now = System.nanoTime();
            if (!running() || (inbox.closed && msg == null)) break;
            if (roster.useCache(activeCache()) && accepted)
              publish(new View(Status.ONLINE, roster.snapshot()));
            while (!recent.isEmpty() && now - recent.getFirst().time() > 2_000_000_000L)
              recent.removeFirst();
            if (now - lastPing > 15_000_000_000L) {
              if (now - inbox.alive > 45_000_000_000L) break;
              socket.sendPing(ByteBuffer.wrap(new byte[] {1})).get(3, TimeUnit.SECONDS);
              lastPing = now;
            }
            if (!accepted && now - sent > 2_000_000_000L && current.status() != Status.APPROVAL)
              publish(new View(Status.APPROVAL, Channel.EMPTY));
            if (accepted && request == null && refresh != 0 && now - refresh >= 0) {
              recent.clear();
              request = new SnapshotRequest(http, uri);
              refresh = 0;
            }
            if (request != null) {
              JsonObject snapshot = request.poll(key);
              if (snapshot != null || request.expired(now)) {
                request.close();
                request = null;
                if (snapshot != null) {
                  roster.event("auth", snapshot);
                  for (Update u : recent) roster.event(u.type(), u.payload());
                  publish(new View(Status.ONLINE, roster.snapshot()));
                }
                if ((snapshot == null || roster.snapshot().people().isEmpty()) && retries > 0) {
                  retries--;
                  refresh = now + 1_000_000_000L;
                }
              }
            }
            if (msg == null) continue;
            try {
              JsonObject event = JsonParser.parseString(msg).getAsJsonObject();
              String type = str(event, "type");
              JsonObject p = obj(event, "payload");
              if (!p.has("connectionId") && event.has("connectionId"))
                p.add("connectionId", event.get("connectionId"));
              if ("auth".equals(type)) {
                String code = str(obj(event, "status"), "code");
                if (!code.isEmpty() && !code.equals("0") && !code.equals("200")) {
                  saveKey("");
                  publish(new View(Status.DENIED, Channel.EMPTY));
                  return;
                }
                String newKey = str(p, "apiKey");
                if (!newKey.isBlank() && newKey.length() < 4096 && !newKey.equals(key)) {
                  key = newKey;
                  saveKey(key);
                }
                accepted = true;
                roster.event(type, p);
                // TS may deliver a snapshot that predates a live move or speech event.
                for (Update u : recent) roster.event(u.type(), u.payload());
              } else {
                if (type.equals("connectStatusChanged") && str(p, "status").equals("0")) {
                  if (request != null) {
                    request.close();
                    request = null;
                  }
                  refresh = 0;
                  retries = 0;
                  String closed = str(p, "connectionId");
                  recent.removeIf(u -> closed.equals(str(u.payload(), "connectionId")));
                }
                if (type.equals("talkStatusChanged")
                    || type.equals("clientMoved")
                    || type.equals("clientChannelGroupChanged")
                    || type.equals("clientPropertiesUpdated")
                    || type.equals("clientSelfPropertyUpdated")) {
                  if (recent.size() == 128) recent.removeFirst();
                  recent.add(new Update(now, type, p));
                }
                if (!accepted) {
                  if (type.equals("groupInfo")) roster.event(type, p);
                  continue;
                }
                if (roster.event(type, p) && !key.isBlank()) {
                  retries = 2;
                  if (type.equals("connectStatusChanged")) refresh = now + 650_000_000L;
                  else if (refresh == 0) refresh = now + 550_000_000L;
                }
              }
              Channel next = roster.snapshot();
              if (current.status() != Status.ONLINE || !current.channel().equals(next))
                publish(new View(Status.ONLINE, next));
            } catch (RuntimeException ignored) {
              // Do not log Remote Apps payloads or credentials.
            }
          }
        } catch (InterruptedException stopped) {
          return;
        } catch (Exception unavailable) {
          // TeamSpeak may start later or shut down while the game stays open.
        } finally {
          if (request != null) request.close();
          if (socket != null) socket.abort();
        }
        publish(OFF);
        try {
          Thread.sleep(4000);
        } catch (InterruptedException stopped) {
          return;
        }
      }
    } finally {
      http.shutdownNow();
    }
  }

  private static final class Inbox implements WebSocket.Listener {
    final BlockingQueue<String> messages = new ArrayBlockingQueue<>(512);
    private final StringBuilder fragments = new StringBuilder();
    volatile long alive = System.nanoTime();
    volatile boolean closed;

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence part, boolean last) {
      alive = System.nanoTime();
      if (fragments.length() + part.length() > 16 * 1024 * 1024) {
        closed = true;
        ws.abort();
        return null;
      }
      fragments.append(part);
      if (last) {
        if (!messages.offer(fragments.toString())) {
          messages.clear();
          closed = true;
          ws.abort();
          return null;
        }
        fragments.setLength(0);
      }
      ws.request(1);
      return null;
    }

    @Override
    public CompletionStage<?> onPong(WebSocket ws, ByteBuffer data) {
      alive = System.nanoTime();
      ws.request(1);
      return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
      closed = true;
      return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
      closed = true;
    }
  }
}
