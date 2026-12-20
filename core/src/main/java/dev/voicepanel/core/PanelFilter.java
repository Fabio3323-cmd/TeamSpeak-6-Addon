package dev.voicepanel.core;

import dev.voicepanel.core.Roster.Person;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class PanelFilter {
  private static final Comparator<Person> BY_VOICE =
      Comparator.comparing(Person::talking).reversed();

  static boolean include(
      Person p, boolean self, boolean speaking, boolean hideAway, boolean hideMuted) {
    if (p.self() && !self) return false;
    return p.talking()
        || (!speaking
            && (!hideAway || !p.away())
            && (!hideMuted || !(p.mic() || p.sound() || p.localMute())));
  }

  record Result(List<Person> rows, int more) {}

  static Result select(
      List<Person> members,
      boolean self,
      boolean speaking,
      boolean hideAway,
      boolean hideMuted,
      boolean speakersFirst,
      int limit) {
    int max = Math.clamp(limit, 1, 20);
    ArrayList<Person> rows = new ArrayList<>(members.size());
    for (Person p : members) if (include(p, self, speaking, hideAway, hideMuted)) rows.add(p);
    int more = Math.max(0, rows.size() - max);
    if (speakersFirst || more > 0) rows.sort(BY_VOICE);
    if (more > 0) rows.subList(max, rows.size()).clear();
    return new Result(rows, more);
  }
}
