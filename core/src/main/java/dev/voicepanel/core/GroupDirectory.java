package dev.voicepanel.core;

import static dev.voicepanel.core.Roster.*;

import com.google.gson.JsonObject;
import java.util.*;
import java.util.regex.Pattern;

/** Immutable full group lists. Channel and server IDs are independent number spaces. */
record GroupDirectory(Table server, Table channel) {
  static final GroupDirectory EMPTY = new GroupDirectory(Table.EMPTY, Table.EMPTY);
  static final long TTL = 7L * 24 * 60 * 60 * 1000;
  private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,19}");

  record Rank(String name, int mode, String sort, String id) {}

  record Table(Map<String, Rank> labels, long time, boolean live) {
    static final Table EMPTY = new Table(Map.of(), 0, false);

    boolean current(long now) {
      return live || (time > 0 && time <= now && now - time < TTL);
    }

    Table fallback(Table cached) {
      return live ? this : cached;
    }
  }

  GroupDirectory withCache(GroupDirectory cached) {
    return new GroupDirectory(server.fallback(cached.server), channel.fallback(cached.channel));
  }

  GroupDirectory liveOnly() {
    return withCache(EMPTY);
  }

  boolean received(long now) {
    // An empty, current list can legitimately mean that all names are hidden.
    return server.current(now) && channel.current(now);
  }

  // The client's groupInfo handler replaces one whole list, including deletions.
  GroupDirectory update(JsonObject p, long now) {
    String kind = str(p, "type");
    if (!kind.equals("0") && !kind.equals("1")) return this;
    Table table = parse(p, now, true);
    if (table == null) return this;
    return kind.equals("0")
        ? new GroupDirectory(table, channel)
        : new GroupDirectory(server, table);
  }

  static Table parse(JsonObject p, long time, boolean live) {
    if (!p.has("data") || !p.get("data").isJsonArray()) return null;
    var rows = p.getAsJsonArray("data");
    if (rows.size() > 4096) return null;
    Map<String, Rank> names = new HashMap<>();
    for (var element : rows) {
      if (!element.isJsonObject()) return null;
      var row = element.getAsJsonObject();
      String id = str(row, "id");
      if (!ID.matcher(id).matches()
          || !row.has("name")
          || !row.get("name").isJsonPrimitive()
          || !row.getAsJsonPrimitive("name").isString()) return null;
      // TS6 only renders modes 1 (prefix) and 2 (suffix). Group membership
      // alone includes icon-only roles and permissions such as Channel Join.
      String mode = str(row, "nameMode");
      if (!live && mode.isEmpty()) return Table.EMPTY;
      if (!"1".equals(mode) && !"2".equals(mode)) continue;
      String name = label(str(row, "name"));
      if (name.isBlank()) continue;
      String sort = str(row, "sortId");
      if (!ID.matcher(sort).matches()) sort = "0";
      Rank rank = new Rank(name, Integer.parseInt(mode), sort, id);
      Rank old = names.put(id, rank);
      if (old != null && !old.equals(rank)) return null;
    }
    return new Table(Map.copyOf(names), time, live);
  }

  String badge(Person person, String defaultServer, String defaultChannel, long now) {
    List<Rank> ranks = new ArrayList<>();
    if (server.current(now)) {
      for (String id : person.groups()) {
        Rank rank = server.labels.get(id);
        if (rank != null && !id.equals(defaultServer)) ranks.add(rank);
      }
    }
    ranks.sort(ORDER);
    Rank local = channel.current(now) ? channel.labels.get(person.channelGroup()) : null;
    Set<String> result = new LinkedHashSet<>();
    for (int mode = 1; mode <= 2; mode++) {
      if (local != null && local.mode == mode && !person.channelGroup().equals(defaultChannel))
        result.add(local.name);
      for (Rank rank : ranks) if (rank.mode == mode) result.add(rank.name);
    }
    return String.join(" / ", result);
  }

  private static final Comparator<String> NUMBER =
      Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder());
  private static final Comparator<Rank> ORDER =
      Comparator.comparing(Rank::sort, NUMBER).thenComparing(Rank::id, NUMBER);

  int count(boolean live, long now) {
    int total = 0;
    for (Table t : List.of(server, channel))
      if (t.live == live && t.current(now)) total += t.labels.size();
    return total;
  }
}
