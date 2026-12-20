package dev.voicepanel.core;

import dev.voicepanel.core.Roster.Channel;
import dev.voicepanel.core.Roster.Person;
import java.util.ArrayList;
import java.util.List;
import net.labymod.api.client.gfx.pipeline.renderer.text.TextRenderer;
import net.labymod.api.client.gui.hud.binding.category.HudWidgetCategory;
import net.labymod.api.client.gui.hud.hudwidget.HudWidgetConfig;
import net.labymod.api.client.gui.hud.hudwidget.SimpleHudWidget;
import net.labymod.api.client.gui.hud.position.HudSize;
import net.labymod.api.client.gui.icon.Icon;
import net.labymod.api.client.gui.screen.ScreenContext;
import net.labymod.api.client.gui.screen.state.RoundedData;
import net.labymod.api.client.gui.screen.state.ScreenCanvas;
import net.labymod.api.util.I18n;

public final class VoiceWidget extends SimpleHudWidget<HudWidgetConfig> {
  private static final int BLUE = 0xff69baff, GREEN = 0xff5af1b0;
  private static final int WIDTH = 180, ROW = 20;
  private static final Channel PREVIEW =
      new Channel(
          "TeamSpeak 6",
          List.of(
              new Person("Alex", true, false, false, false, false, false, false, List.of(), "", 1),
              new Person("Luna", false, true, false, false, false, false, false, List.of(), "", 2),
              new Person("Noah", false, false, true, false, false, false, false, List.of(), "", 3),
              new Person("Mika", false, false, false, true, true, false, false, List.of(), "", 4)),
          true,
          "",
          "");
  private final VoiceAddon addon;
  private final Icon profile, mic, sound, local, away, rec, channel;
  private final Groups groups = new Groups();
  private Panel frame;
  private Remote.View displayed;
  private Object labels, lastFont;
  private String language;
  private boolean wasEditor;
  private long checkedAt;
  private long nextCacheCheck;
  private static final RoundedData TILE = RoundedData.builder().setRadius(4).build();
  private static final RoundedData BACK = RoundedData.builder().setRadius(5).build();
  private static final RoundedData RING = RoundedData.builder().setRadius(9.5f).build();
  private static final RoundedData SMALL_RING = RoundedData.builder().setRadius(7).build();
  private static final String PREFIX = "tsvoice.hud.";
  private static final int[] RANK_COLORS = {
    0xffbfd6fc, 0xffcebcff, 0xff82e8ed, 0xffffd699, 0xffa4edc1
  };

  private static String tr(String id, Object... args) {
    return I18n.translate(PREFIX + id, args);
  }

  private record Row(
      Person person,
      String name,
      List<String> ranks,
      float width,
      int height,
      float iconStart,
      float nameStart) {}

  private record Panel(
      String title,
      List<Row> rows,
      String footer,
      boolean background,
      boolean plates,
      int height,
      int step,
      int alpha) {
    int top() {
      return (background ? 3 : 0) + (title.isEmpty() ? 0 : 18);
    }
  }

  VoiceWidget(VoiceAddon addon) {
    super("tsvoice", HudWidgetConfig.class);
    this.addon = addon;
    addon
        .configuration()
        .onChange(
            () -> {
              frame = null;
              VoiceConfig c = addon.configuration();
              if (!autoRanks(c)) addon.ranks().close();
            });
    bindCategory(HudWidgetCategory.SERVICE);
    setIcon(Icon.texture(addon.resource("textures/icon.png")));
    profile = icon("profile");
    mic = icon("mic");
    sound = icon("sound");
    local = icon("local");
    away = icon("away");
    rec = icon("rec");
    channel = icon("channel");
  }

  private Icon icon(String key) {
    return Icon.svg(addon.resource("icons/" + key + ".svg"));
  }

  private static boolean autoRanks(VoiceConfig c) {
    return c.enabled().get() && c.autoGroups.get() && c.showGroups.get() && !c.streamer.get();
  }

  @Override
  public boolean isVisibleInGame() {
    VoiceConfig c = addon.configuration();
    if (!addon.active()) return false;
    Remote.View view = addon.view();
    List<Person> members = view.channel().people();
    if (members.isEmpty())
      return !c.hideOffline.get()
          || switch (view.status()) {
            case APPROVAL, DENIED, INVALID -> true;
            default -> false;
          };
    if (c.hideAlone.get() && members.size() == 1 && members.get(0).self()) return false;
    for (int i = 0; i < members.size(); i++) {
      if (PanelFilter.include(
          members.get(i),
          c.showSelf.get(),
          c.speakersOnly.get(),
          c.hideAway.get(),
          c.hideMuted.get())) return true;
    }
    return false;
  }

  private String rank(Channel ch, Person p, VoiceConfig config, boolean editor) {
    if (config.streamer.get() || !config.showGroups.get()) return "";
    if (editor && config.showIds.get()) return String.join(",", p.groups());
    long now = System.currentTimeMillis();
    String api = ch.rank(p, now);
    if (!api.isEmpty() || ch.directory().received(now)) return api;
    if (autoRanks(config) && ch != PREVIEW) {
      String label = addon.ranks().lookup(ch, p);
      if (label != null && !label.isBlank()) return label;
    }
    return groups.badge(
        p.groups(), config.groupMap.get(), false, ch.home() || !config.homeOnly.get());
  }

  private Panel panel(Remote.View view, boolean editor, TextRenderer font) {
    Channel ch = view.channel();
    String hint = "";
    if (ch.people().isEmpty()) {
      hint = tr(view.status().name().toLowerCase(java.util.Locale.ROOT));
      if (editor) {
        ch = PREVIEW;
        hint = tr("preview") + " / " + hint;
      }
    }
    VoiceConfig c = addon.configuration();
    PanelFilter.Result result =
        PanelFilter.select(
            ch.people(),
            c.showSelf.get(),
            c.speakersOnly.get(),
            c.hideAway.get(),
            c.hideMuted.get(),
            c.speakersFirst.get(),
            c.limit.get());
    if (result.rows().isEmpty() && hint.isEmpty())
      hint = tr(c.speakersOnly.get() ? "silent" : "empty");
    int alpha = Math.round(Math.clamp(c.opacity.get(), 0, 100) * 2.55f);
    boolean bg = c.panelBackground.get() && alpha > 0;
    boolean plates = !bg && c.nameBackground.get() && alpha > 0;
    String title = c.showChannel.get() && !c.streamer.get() ? ch.name() : "";
    if (c.showCount.get() && !ch.people().isEmpty()) {
      String number = Integer.toString(ch.people().size());
      String suffix = "  (" + number + ")";
      title =
          title.isEmpty()
              ? tr("count", number)
              : fit(font, title, WIDTH - 30 - font.getWidth(suffix)) + suffix;
    }
    String footer = result.more() > 0 ? tr("more", result.more()) : hint;
    if (editor
        && c.showGroups.get()
        && !c.streamer.get()
        && !c.showIds.get()
        && ch != PREVIEW
        && footer.isEmpty()
        && !ch.people().isEmpty()
        && !ch.directory().server().current(System.currentTimeMillis())
        && !addon.ranks().available(ch)) footer = tr("rank");
    int step = c.compact.get() ? 16 : ROW;
    List<Row> lines = new ArrayList<>(result.rows().size());
    int height = (bg ? 6 : 0) + (title.isEmpty() ? 0 : 18) + (footer.isEmpty() ? 0 : 16);
    for (Person p : result.rows()) {
      String name = c.streamer.get() ? (p.self() ? tr("self") : tr("alias", p.alias())) : p.name();
      Row row = layout(font, p, rank(ch, p, c, editor), name, step);
      lines.add(row);
      height += row.height();
    }
    return new Panel(
        fit(font, title, WIDTH - 30),
        lines,
        fit(font, footer, (WIDTH - 16) / .8f),
        bg,
        plates,
        height,
        step,
        alpha << 24);
  }

  private static Row layout(TextRenderer font, Person p, String group, String display, int step) {
    int icons =
        (p.mic() ? 1 : 0)
            + (p.sound() ? 1 : 0)
            + (p.away() ? 1 : 0)
            + (p.localMute() ? 1 : 0)
            + (p.recording() ? 1 : 0);
    float available = WIDTH - 37;
    float statusWidth = icons * 13;
    float badgeWidth = group.isBlank() ? 0 : font.getWidth(group) * .82f + 6;
    boolean wrap = badgeWidth + font.getWidth(display) + statusWidth > available && badgeWidth > 0;
    String name = fit(font, display, available - statusWidth - (wrap ? 0 : badgeWidth));
    float width = font.getWidth(name) + statusWidth;
    float iconStart = 29 + font.getWidth(name) + (wrap ? 0 : badgeWidth);
    List<String> badges = new ArrayList<>();
    if (wrap) {
      String pending = group;
      while (!pending.isBlank() && badges.size() < 5) {
        String line = font.trimTextToWidth(pending, available / .82f);
        if (line.isEmpty() || !pending.startsWith(line)) break;
        if (line.length() < pending.length() && line.lastIndexOf(" / ") > 0)
          line = line.substring(0, line.lastIndexOf(" / "));
        if (badges.size() == 4 && pending.length() > line.length()) {
          line = font.trimTextToWidth(line, available / .82f - font.getWidth("...")) + "...";
          pending = line;
        }
        badges.add(line);
        width = Math.max(width, font.getWidth(line) * .82f);
        pending = pending.substring(line.length()).stripLeading();
        if (pending.startsWith("/ ")) pending = pending.substring(2);
      }
    } else {
      if (badgeWidth > 0) badges.add(group);
      width += badgeWidth;
    }
    return new Row(
        p,
        name,
        badges,
        width + 9,
        step + (wrap ? badges.size() * 10 : 0),
        iconStart,
        27 + (wrap ? 0 : badgeWidth));
  }

  private static void box(ScreenCanvas c, float x, float y, float w, float h, float r, int argb) {
    // Explicit bounds are screen-space and override the position of a dragged HUD widget.
    c.submitRelativeRoundedRect(
        x, y, w, h, argb, r == 4 ? TILE : r == 5 ? BACK : r == 7 ? SMALL_RING : RING);
  }

  private static String fit(TextRenderer font, String name, float width) {
    if (font.getWidth(name) <= width) return name;
    return font.trimTextToWidth(name, Math.max(1, width - font.getWidth(".."))) + "..";
  }

  private static float statusIcon(ScreenCanvas c, Icon icon, float x, int y) {
    c.submitIcon(icon, x + 1, y + 4, 12, 12);
    return x + 13;
  }

  private void row(ScreenCanvas c, Row r, Panel panel, int y) {
    Person p = r.person();
    boolean compact = panel.step() < ROW;
    boolean large = panel.background();
    int flags = large ? 0 : 1;
    if (large && p.talking()) box(c, 3, y, WIDTH - 6, r.height() - 1, 4, 0x332bdd96);
    if (panel.plates())
      box(
          c,
          23,
          y + (compact ? 1 : 3),
          r.width(),
          r.height() - (compact ? 2 : 6),
          4,
          panel.alpha() | (p.talking() ? 0x0c3025 : 0x080b12));
    int cy = y + panel.step() / 2;
    float radius = compact ? 7 : 9.5f;
    if (p.talking()) box(c, 11.5f - radius, cy - radius, radius * 2, radius * 2, radius, GREEN);
    float half = radius - (p.talking() ? 2 : 1);
    c.submitIcon(profile, 11.5f - half, cy - half, half * 2, half * 2);
    float x = 27;
    boolean wrapped = r.height() > panel.step();
    for (int i = 0; i < r.ranks().size(); i++) {
      String rank = r.ranks().get(i);
      int color = RANK_COLORS[Math.floorMod(r.ranks().getFirst().hashCode(), RANK_COLORS.length)];
      c.submitText(rank, x, wrapped ? cy + 6 + i * 10 : cy - 3.5f, color, .82f, flags);
    }
    c.submitText(
        r.name(),
        r.nameStart(),
        cy - 4,
        p.talking() ? 0xffffffff : p.self() ? BLUE : 0xffe6edf9,
        flags);
    x = r.iconStart();
    if (p.mic()) x = statusIcon(c, mic, x, cy - 10);
    if (p.sound()) x = statusIcon(c, sound, x, cy - 10);
    if (p.localMute()) x = statusIcon(c, local, x, cy - 10);
    if (p.away()) x = statusIcon(c, away, x, cy - 10);
    if (p.recording()) statusIcon(c, rec, x, cy - 10);
  }

  @Override
  public void render(RenderPhase phase, ScreenContext context, boolean editor, HudSize size) {
    VoiceConfig config = addon.configuration();
    if (!addon.active()) {
      size.set(0f, 0f);
      return;
    }
    Remote.View view = addon.view();
    TextRenderer font = net.labymod.api.Laby.references().textRenderer();
    Object face = font.getCurrentFont();
    long now = System.nanoTime();
    if (config.rememberGroups.get() && now - nextCacheCheck >= 0) {
      nextCacheCheck = now + 30_000_000_000L;
      frame = null;
    }
    if (frame == null || displayed != view || now - checkedAt > 500_000_000L) {
      checkedAt = now;
      String selected = labyAPI.internationalization().getSelectedLanguage();
      if (!java.util.Objects.equals(language, selected)) {
        language = selected;
        frame = null;
      }
      if (autoRanks(config)
          && !view.channel().people().isEmpty()
          && !view.channel().directory().received(System.currentTimeMillis()))
        addon.ranks().request(view.channel());
      else addon.ranks().close();
    }
    Object revision = addon.ranks().revision();
    if (frame == null
        || displayed != view
        || wasEditor != editor
        || labels != revision
        || face != lastFont) {
      frame = panel(view, editor, font);
      displayed = view;
      wasEditor = editor;
      labels = revision;
      lastFont = face;
    }
    Panel f = frame;
    size.set((float) WIDTH, (float) f.height());
    if (!phase.canRender()) return;
    ScreenCanvas c = context.canvas();
    if (f.background()) box(c, 0, 0, WIDTH, f.height(), 5, f.alpha() | 0x1b2639);
    if (!f.title().isEmpty()) {
      if (f.background()) box(c, 2, 2, WIDTH - 4, 15, 4, f.alpha() | 0x10192a);
      c.submitIcon(channel, 6, 4, 11, 11);
      c.submitText(f.title(), 24, 6, 0xffeff5ff, f.background() ? 0 : 1);
    }
    int y = f.top();
    for (int i = 0; i < f.rows().size(); i++) {
      Row r = f.rows().get(i);
      row(c, r, f, y);
      y += r.height();
    }
    if (!f.footer().isEmpty()) c.submitText(f.footer(), 8, y + 4, 0xffcbd9ee, .8f, 1);
  }
}
