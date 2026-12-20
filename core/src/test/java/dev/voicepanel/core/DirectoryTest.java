package dev.voicepanel.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DirectoryTest {
  @Test
  void ts6JoinWithClientIdOnlyPreservesGroupsUntilTheFullSnapshotArrives(@TempDir Path temp) {
    var r = connected();
    r.useCache(new GroupCache(temp));
    r.event("connectStatusChanged", json("{'connectionId':1,'status':0}"));
    r.event(
        "connectStatusChanged",
        json("{'connectionId':2,'status':2,'info':{'clientId':1,'serverUid':'server-a'}}"));
    r.event("groupInfo", json(CHANNEL.replace("Id':1", "Id':2")));
    r.event("groupInfo", json(SERVER.replace("Id':1", "Id':2")));
    r.event("channels", json("{'connectionId':2,'info':{}}"));
    assertTrue(
        r.event(
            "connectStatusChanged", json("{'connectionId':2,'status':4,'info':{'clientId':1}}")));
    assertTrue(r.snapshot().people().isEmpty());
    String resync =
        AUTH.replace("'id':1,'clientId'", "'id':2,'clientId'")
            .replace("'connections':", "'currentConnectionId':0,'connections':");
    r.event("auth", json(resync));
    assertEquals("Dev / VIP / Mod", label(r));
    assertEquals(5, r.snapshot().directory().count(true, System.currentTimeMillis()));
    var restarted = new Roster();
    restarted.useCache(new GroupCache(temp));
    restarted.event("auth", json(resync));
    assertEquals("Dev / VIP / Mod", label(restarted));
  }

  @Test
  void zeroSelectionUsesTheConnectedServer() {
    var r = connected();
    r.event("currentConnectionChanged", json("{'currentConnectionId':0}"));
    assertEquals(1, r.snapshot().people().size());
  }

  @Test
  void displayOnlyRankLabelsAndRespectTeamSpeakOrder() {
    var r = connected();
    r.event(
        "groupInfo",
        json(
            "{'type':0,'data':[{'id':7,'nameMode':0,'name':'Channel"
                + " Join'},{'id':8,'nameMode':0,'name':'✧+'}]}"));
    r.event("groupInfo", json("{'type':1,'data':[{'id':7,'nameMode':0,'name':'Join'}]}"));
    assertEquals("", label(r));
    r.event(
        "groupInfo",
        json(
            "{'type':0,'data':[{'id':7,'sortId':20,'nameMode':1,'name':'Sr"
                + " Mod'},{'id':8,'sortId':'3','nameMode':'1','name':'Team'}]}"));
    r.event("groupInfo", json("{'type':1,'data':[{'id':7,'nameMode':1,'name':'Lead'}]}"));
    assertEquals("Lead / Team / Sr Mod", label(r));
    r.event("groupInfo", json("{'type':1,'data':[{'id':7,'nameMode':2,'name':'Lead'}]}"));
    assertEquals("Team / Sr Mod / Lead", label(r));
  }

  @Test
  void olderCachesWithNoVisibilityInformationCannotShowPermissionNames() {
    var t = GroupDirectory.parse(json("{'data':[{'id':7,'name':'Channel Join'}]}"), 100, false);
    assertTrue(t.labels().isEmpty());
    assertFalse(t.current(101));
  }

  @Test
  void validEmptyListsDifferFromMissingLists() {
    var d = GroupDirectory.EMPTY.update(json("{'type':0,'data':[]}"), 100);
    assertFalse(d.received(150));
    d = d.update(json("{'type':1,'data':[]}"), 130);
    assertTrue(d.received(150));
    assertEquals(0, d.count(true, 150));
  }

  @Test
  void completeRosterAfterConnectingWithOnlySelf() {
    var r = new Roster();
    r.event("auth", json("{'connections':[]}"));
    assertTrue(
        r.event(
            "connectStatusChanged",
            json(
                "{'connectionId':1,'status':4,'info':"
                    + json(AUTH).getAsJsonArray("connections").get(0)
                    + "}")));
    assertEquals(1, r.snapshot().people().size());
    r.event(
        "groupInfo",
        json(
            "{'connectionId':1,'type':0,'data':[{'id':7,'nameMode':0,'name':'Channel"
                + " Join'},{'id':22,'nameMode':1,'name':'Sr Mod'}]}"));
    assertTrue(r.event("channelsSubscribed", json("{'connectionId':1,'channelIds':[2]}")));
    r.event(
        "auth",
        json(
            AUTH.replace(
                "'clientInfos':[",
                "'clientInfos':[{'id':2,'channelId':2,'properties':{'nickname':'Member','serverGroups':'22'}},"
                    + " ")));
    var c = r.snapshot();
    assertEquals(2, c.people().size());
    assertEquals("", label(r));
    assertEquals("Sr Mod", c.rank(c.people().get(1), System.currentTimeMillis()));
  }

  @Test
  void cleanUpOnlyExpiredRankFiles(@TempDir Path temp) throws IOException {
    var cache = new GroupCache(temp);
    long now = System.currentTimeMillis();
    cache.save("expired", GroupDirectory.EMPTY.update(json(SERVER), now));
    try (var files = Files.list(temp)) {
      Files.setLastModifiedTime(
          files.findFirst().orElseThrow(),
          java.nio.file.attribute.FileTime.fromMillis(now - GroupDirectory.TTL - 1000));
    }
    cache.save("fresh", GroupDirectory.EMPTY.update(json(SERVER), now));
    Path other = Files.writeString(temp.resolve("other.json"), "{}");
    Files.setLastModifiedTime(other, java.nio.file.attribute.FileTime.fromMillis(0));
    cache.prune(now);
    assertTrue(Files.exists(other));
    assertEquals(GroupDirectory.EMPTY, cache.load("expired", now));
    assertEquals(3, cache.load("fresh", now).count(false, now));
  }

  private static final String SERVER =
      "{'connectionId':1,'type':0,'data':[{'id':'7','nameMode':1,'name':'Dev'},{'id':8,'nameMode':1,'name':'VIP'},{'id':9,'nameMode':1,'name':'Guest'}]}";
  private static final String CHANNEL =
      "{'connectionId':1,'type':1,'data':[{'id':7,'nameMode':2,'name':'Mod'},{'id':9,'nameMode':1,'name':'Guest'}]}";
  private static final String AUTH =
      """
      {'connections':[{'id':1,'clientId':1,'properties':{'uniqueIdentifier':'server-a','defaultServerGroup':9,'defaultChannelGroup':9},
      'clientInfos':[{'id':1,'channelId':2,'properties':{'nickname':'PrivateName','serverGroups':'7,8,9','channelGroupId':7}}]}]}
      """;

  private static JsonObject json(String value) {
    return JsonParser.parseString(value.replace('\'', '"')).getAsJsonObject();
  }

  private static Roster connected() {
    var r = new Roster();
    r.event("auth", json(AUTH));
    return r;
  }

  private static String label(Roster r) {
    var c = r.snapshot();
    return c.rank(c.people().getFirst(), System.currentTimeMillis());
  }

  @Test
  void matchBothKindsAndRefreshAfterMembershipChanges() {
    var r = connected();
    assertEquals("", label(r));
    r.event("groupInfo", json(CHANNEL));
    r.event("groupInfo", json(SERVER));
    assertEquals("Dev / VIP / Mod", label(r));
    r.event("clientSelfPropertyUpdated", json("{'flag':'serverGroups','newValue':[8,9]}"));
    r.event("clientChannelGroupChanged", json("{'clientId':1,'channelId':2,'channelGroupId':9}"));
    assertEquals("VIP", label(r));
  }

  @Test
  void groupEventBeforeAuthAndDuringRefresh() {
    var r = new Roster();
    r.event("groupInfo", json(SERVER));
    r.event("groupInfo", json(CHANNEL));
    r.event("auth", json(AUTH));
    r.event("auth", json(AUTH));
    assertEquals("Dev / VIP / Mod", label(r));
    r.event("auth", json(AUTH.replace("server-a", "server-b")));
    assertEquals("", label(r));
  }

  @Test
  void discardPendingOnDisconnectAndIsolateConnections() {
    var r = connected();
    r.event("groupInfo", json(SERVER.replace("Id':1", "Id':2")));
    assertEquals("", label(r));
    r.event("connectStatusChanged", json("{'connectionId':2,'status':0}"));
    r.event("auth", json(AUTH.replace("'id':1,'clientId'", "'id':2,'clientId'")));
    assertEquals("", label(r));
  }

  @Test
  void ignoreInvalidListsAndApplyAuthoritativeRenamesAndRemovals() {
    var r = connected();
    r.event("groupInfo", json(SERVER));
    r.event("groupInfo", json("{'type':0,'data':[{'id':8}]}"));
    r.event(
        "groupInfo",
        json(
            "{'type':0,'data':[{'id':7,'nameMode':2,'name':'Mod'},{'id':7,'nameMode':1,'name':'Fake'}]}"));
    r.event("groupInfo", json("{'type':2,'data':[]}"));
    assertEquals("Dev / VIP", label(r));
    r.event("groupInfo", json("{'type':'0','data':[{'id':7,'nameMode':1,'name':'§aSupport'}]}"));
    assertEquals("Support", label(r));
    r.event("groupInfo", json("{'type':0,'data':[]}"));
    assertEquals("", label(r));
  }

  @Test
  void cacheUsesOnlyHashedServerAndGroupData(@TempDir Path temp) throws IOException {
    var cache = new GroupCache(temp);
    var r = connected();
    r.event("groupInfo", json(SERVER));
    r.useCache(cache);
    r.event("groupInfo", json(CHANNEL));
    try (var files = Files.list(temp)) {
      var file = files.findFirst().orElseThrow();
      assertTrue(file.getFileName().toString().matches("[a-f0-9]{64}\\.json"));
      String value = Files.readString(file);
      assertFalse(value.contains("PrivateName"));
      assertFalse(value.contains("server-a"));
    }
    var other = connected();
    other.useCache(cache);
    assertEquals("Dev / VIP / Mod", label(other));
    assertEquals(5, other.snapshot().directory().count(false, System.currentTimeMillis()));
    other.event("groupInfo", json("{'type':0,'data':[]}"));
    assertEquals("Mod", label(other));
    other.useCache(null);
    assertEquals("", label(other));
    other.useCache(cache);
    assertEquals("Mod", label(other));
    other.event("auth", json(AUTH.replace("server-a", "server-b")));
    assertEquals("", label(other));
  }

  @Test
  void rejectExpiredFutureAndCorruptCache(@TempDir Path temp) throws IOException {
    var cache = new GroupCache(temp);
    var dir = GroupDirectory.EMPTY.update(json(SERVER), 100).update(json(CHANNEL), 300);
    cache.save("abc", dir);
    assertEquals(0, cache.load("abc", 90).count(false, 90));
    long later = 100 + GroupDirectory.TTL;
    assertEquals(2, cache.load("abc", later).count(false, later));
    assertEquals(0, cache.load("abc", later + 201).count(false, later + 201));
    try (var files = Files.list(temp)) {
      Files.writeString(files.findFirst().orElseThrow(), "{x");
    }
    assertEquals(GroupDirectory.EMPTY, cache.load("abc", 500));
  }

  @Test
  void cacheDoesNotTransferAcrossLiveServers(@TempDir Path temp) {
    var cache = new GroupCache(temp);
    var r = connected();
    r.useCache(cache);
    r.event("groupInfo", json(SERVER));
    r.event(
        "connectStatusChanged",
        json(
            "{'connectionId':2,'status':4,'info':{'clientId':1,'properties':{'uniqueIdentifier':'other'},'clientInfos':[{'id':1,'channelId':2,'properties':{'serverGroups':[7]}}]}}"));
    r.event("currentConnectionChanged", json("{'currentConnectionId':2}"));
    assertEquals("", label(r));
    r.event("groupInfo", json(SERVER.replace("Id':1", "Id':2").replace("Dev", "Team")));
    assertEquals("Team", label(r));
    r.event("currentConnectionChanged", json("{'currentConnectionId':1}"));
    assertEquals("Dev / VIP", label(r));
  }
}
