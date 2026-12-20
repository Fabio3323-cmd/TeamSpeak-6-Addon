package dev.voicepanel.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.voicepanel.core.Roster.Person;
import java.util.*;
import org.junit.jupiter.api.Test;

class PanelTest {
  private static JsonObject json(String value) {
    return JsonParser.parseString(value.replace('\'', '"')).getAsJsonObject();
  }

  private static Roster connected() {
    Roster r = new Roster();
    r.event(
        "auth",
        json(
            """
            {'connections':[{'id':1,'clientId':1,'properties':{'uniqueIdentifier':'first'},
            'channelInfos':{'subChannels':{'1':[{'id':2,'properties':{'name':'Studio'}}]}},
            'clientInfos':[{'id':1,'channelId':2,'properties':{'nickname':'Alex'}},
            {'id':2,'channelId':2,'properties':{'nickname':'Sam','serverGroups':'3,7','away':true}},
            {'id':3,'channelId':2,'properties':{'nickname':'Thi','flagTalking':true}},
            {'id':4,'channelId':7,'properties':{'nickname':'Other'}},
            {'id':5,'channelId':2,'properties':{'nickname':'Bot','type':1}}]}]}
            """));
    return r;
  }

  @Test
  void onlyVoiceMembersOfOwnChannel() {
    var c = connected().snapshot();
    assertEquals("Studio", c.name());
    assertEquals(3, c.people().size());
    assertTrue(c.people().getFirst().self());
    assertEquals(List.of("3", "7"), c.people().get(1).groups());
  }

  @Test
  void filtersCombineAndTalkersOverrideAway() {
    Roster r = connected();
    r.event("talkStatusChanged", json("{'connectionId':1,'clientId':2,'status':1}"));
    List<Person> members = r.snapshot().people();
    var result = PanelFilter.select(members, false, true, true, false, true, 8);
    assertEquals(2, result.rows().size());
    assertTrue(result.rows().getFirst().away());
  }

  @Test
  void awayFilterAndHiddenSelf() {
    var result =
        PanelFilter.select(connected().snapshot().people(), false, false, true, false, false, 8);
    assertEquals(1, result.rows().size());
    assertEquals("Thi", result.rows().getFirst().name());
  }

  @Test
  void speakersGetPriorityAtLimit() {
    var result =
        PanelFilter.select(connected().snapshot().people(), true, false, false, false, false, 1);
    assertEquals("Thi", result.rows().getFirst().name());
    assertEquals(2, result.more());
  }

  @Test
  void speakerOrderLeavesSourceUntouched() {
    var people = connected().snapshot().people();
    assertEquals(
        "Thi",
        PanelFilter.select(people, true, false, false, false, true, 8).rows().getFirst().name());
    assertEquals("Alex", people.getFirst().name());
    assertTrue(
        PanelFilter.select(people, true, false, false, false, false, 8).rows().getFirst().self());
  }

  @Test
  void corruptLimitCannotCrash() {
    var p = connected().snapshot().people();
    assertEquals(1, PanelFilter.select(p, true, false, false, false, false, -1).rows().size());
    assertEquals(3, PanelFilter.select(p, true, false, false, false, false, 999).rows().size());
  }

  @Test
  void mutedFilterHandlesMicrophoneAudioAndLocalMute() {
    for (String flag : List.of("inputMuted", "outputMuted", "outputOnlyMuted", "isMuted")) {
      Roster r = connected();
      r.event("clientPropertiesUpdated", json("{'clientId':2,'properties':{'" + flag + "':true}}"));
      var people = r.snapshot().people();
      assertEquals(
          3, PanelFilter.select(people, true, false, false, false, false, 8).rows().size());
      var result = PanelFilter.select(people, true, false, false, true, false, 8);
      assertEquals(2, result.rows().size());
      assertEquals(0, result.more());
      assertFalse(PanelFilter.include(people.get(1), true, false, false, true));
      r.event("talkStatusChanged", json("{'clientId':2,'status':1}"));
      assertTrue(PanelFilter.include(r.snapshot().people().get(1), true, true, true, true));
    }
  }

  @Test
  void clearingCustomNamesClearsAllPreviousMappings() {
    var g = new Groups();
    assertEquals("", g.badge(List.of("9", "10", "11"), "", false, true));
    assertEquals("Guide", g.badge(List.of("44"), "44=Guide", false, true));
    assertEquals("", g.badge(List.of("44"), "", false, true));
  }

  @Test
  void aliasSurvivesRenameAndPatch() {
    Roster r = connected();
    int a = r.snapshot().people().get(1).alias();
    r.event(
        "clientPropertiesUpdated",
        json("{'clientId':2,'properties':{'nickname':'Zoë','inputMuted':true}}"));
    var changed = r.snapshot().people().get(2);
    assertEquals(a, changed.alias());
    assertTrue(changed.away() && changed.mic());
    assertEquals(List.of("3", "7"), changed.groups());
  }

  @Test
  void staleSpeakingFlagClearsOnMove() {
    Roster r = connected();
    r.event("clientMoved", json("{'clientId':3,'newChannelId':7}"));
    r.event("clientMoved", json("{'clientId':1,'newChannelId':7}"));
    assertEquals(3, r.snapshot().people().size());
    for (Person p : r.snapshot().people()) assertFalse(p.talking());
  }

  @Test
  void waitForSelectedConnectionInsteadOfShowingPreviousChannel() {
    Roster r = connected();
    assertTrue(r.event("activeConnectionChanged", json("{'activeConnectionId':2}")));
    assertEquals(Roster.Channel.EMPTY, r.snapshot());
    r.event(
        "connectStatusChanged",
        json(
            "{'connectionId':2,'status':4,'info':{'clientId':1,'clientInfos':[{'id':1,'channelId':8,'properties':{'nickname':'New'}}]}}"));
    assertEquals("New", r.snapshot().people().getFirst().name());
  }

  @Test
  void incompleteAuthCannotExposeUnselectedServer() {
    Roster r = connected();
    r.event(
        "auth",
        json(
            "{'activeConnectionId':2,'connections':[{'id':1,'clientId':1,'clientInfos':[{'id':1,'channelId':2}]}]}"));
    assertEquals(Roster.Channel.EMPTY, r.snapshot());
    r.event("currentConnectionChanged", json("{'currentConnectionId':1}"));
    assertEquals(1, r.snapshot().people().size());
  }

  @Test
  void ownDepartureCannotExposeOtherServer() {
    Roster r = connected();
    r.event(
        "connectStatusChanged",
        json(
            "{'connectionId':2,'status':4,'info':{'clientId':1,'clientInfos':[{'id':1,'channelId':2}]}}"));
    r.event("currentConnectionChanged", json("{'currentConnectionId':1}"));
    r.event("clientMoved", json("{'connectionId':1,'clientId':1,'newChannelId':0}"));
    assertTrue(r.snapshot().people().isEmpty());
  }

  @Test
  void scopedLabelsDoNotCrossServers() {
    Roster r = connected();
    assertTrue(r.snapshot().home());
    r.event(
        "connectStatusChanged",
        json(
            "{'connectionId':2,'status':4,'info':{'properties':{'uniqueIdentifier':'two'},'clientId':1,'clientInfos':[{'id':1,'channelId':2}]}}"));
    r.event("currentConnectionChanged", json("{'currentConnectionId':2}"));
    assertFalse(r.snapshot().home());
    assertEquals("", new Groups().badge(List.of("7"), "7=Team", false, false));
  }

  @Test
  void readRanksOnlyFromExactMembers() {
    var labels = new HashMap<String, String>();
    var names = Set.of("Sam", "Alex");
    RankReader.match("DevSamVIP", List.of("Dev", "Sam", "VIP"), names, labels);
    RankReader.match("ModAlexander", List.of("Mod", "Alexander"), names, labels);
    RankReader.match("AlexSam", List.of("Alex", "Sam"), names, labels);
    assertEquals(Map.of("Sam", "Dev / VIP"), labels);
  }

  @Test
  void selfGroupChangesReplaceMembershipAndIgnoreDuplicates() {
    Roster r = connected();
    r.event("clientSelfPropertyUpdated", json("{'flag':'serverGroups','newValue':'7,8,7'}"));
    assertEquals(List.of("7", "8"), r.snapshot().people().getFirst().groups());
    r.event("clientSelfPropertyUpdated", json("{'flag':'serverGroups','newValue':[]}"));
    assertTrue(r.snapshot().people().getFirst().groups().isEmpty());
  }

  @Test
  void hiddenRankExpiresEvenIfOtherMembersAreVisible() {
    var c = connected().snapshot();
    var cache = new RankReader.Cache();
    cache.update(c, Map.of("Alex", "Mod", "Sam", "Dev"), 0);
    cache.update(c, Map.of("Alex", "Mod"), 45_000_000_000L);
    assertEquals("Dev", cache.lookup(c, c.people().get(1)));
    cache.update(c, Map.of("Alex", "Mod"), 91_000_000_000L);
    assertNull(cache.lookup(c, c.people().get(1)));
    assertEquals("Mod", cache.lookup(c, c.people().getFirst()));
  }

  @Test
  void rankCannotCrossChannelGroupOrSameNamedChannels() {
    Roster r = connected();
    var c = r.snapshot();
    var cache = new RankReader.Cache();
    cache.update(c, Map.of("Sam", "Dev"), 0);
    var other = new Roster.Channel(c.name(), c.people(), c.home(), c.server(), "99");
    assertNull(cache.lookup(other, c.people().get(1)));
    r.event("clientChannelGroupChanged", json("{'clientId':2,'channelId':9,'channelGroupId':6}"));
    assertEquals(c, r.snapshot());
    r.event("clientChannelGroupChanged", json("{'clientId':2,'channelId':2,'channelGroupId':6}"));
    var changed = r.snapshot();
    assertEquals("6", changed.people().get(1).channelGroup());
    assertNull(cache.lookup(changed, changed.people().get(1)));
  }

  @Test
  void ambiguousNamesCannotReceiveAnotherMembersRank() {
    Roster r = connected();
    r.event("clientPropertiesUpdated", json("{'clientId':3,'properties':{'nickname':'Sam'}}"));
    var c = r.snapshot();
    var cache = new RankReader.Cache();
    cache.update(c, Map.of("Sam", "Mod"), 0);
    for (Person p : c.people()) assertNull(cache.lookup(c, p));
  }

  @Test
  void updateChannelAndGroupFormats() {
    Roster r = connected();
    r.event("channelPropertiesUpdated", json("{'channelId':2,'properties':{'name':'Lab'}}"));
    r.event(
        "clientPropertiesUpdated",
        json("{'clientId':2,'properties':{'serverGroups':[8,{'id':9}]}}"));
    assertEquals("Lab", r.snapshot().name());
    assertEquals(List.of("8", "9"), r.snapshot().people().get(1).groups());
  }
}
