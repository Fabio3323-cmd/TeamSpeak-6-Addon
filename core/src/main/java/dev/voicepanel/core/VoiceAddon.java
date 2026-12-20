package dev.voicepanel.core;

import java.nio.file.Path;
import net.labymod.api.addon.LabyAddon;
import net.labymod.api.event.Subscribe;
import net.labymod.api.event.client.lifecycle.ShutdownEvent;
import net.labymod.api.models.addon.annotation.AddonMain;
import net.labymod.api.util.I18n;

@AddonMain
public final class VoiceAddon extends LabyAddon<VoiceConfig> {
  private Remote remote;
  private volatile boolean activated;
  private boolean invalidPort;
  private static final Remote.View INVALID =
      new Remote.View(Remote.Status.INVALID, Roster.Channel.EMPTY);
  private final RankReader ranks = new RankReader();

  RankReader ranks() {
    return ranks;
  }

  @Override
  protected void enable() {
    registerSettingCategory();
    configuration().rememberGroups.addChangeListener(this::updateCache);
    labyAPI().hudWidgetRegistry().register(new VoiceWidget(this));
    registerListener(new Shutdown(this));
    if (configuration().enabled().get()) onActivated();
  }

  @Override
  protected void onActivated() {
    activated = true;
    if (remote != null) return;
    int port = configuration().port.get();
    invalidPort = port < 1024 || port > 65535;
    if (invalidPort) return;
    String local = System.getenv("LOCALAPPDATA");
    Path base =
        local != null ? Path.of(local) : Path.of(System.getProperty("user.home"), ".config");
    remote = new Remote(new LocalStorage(base, port), I18n.translate("tsvoice.hud.pairing"));
    updateCache();
    remote.start();
  }

  private void updateCache() {
    if (remote != null) remote.remember(configuration().rememberGroups.get());
  }

  @Override
  protected void onDeactivated() {
    activated = false;
    invalidPort = false;
    ranks.close();
    if (remote != null) remote.stop();
    remote = null;
  }

  boolean active() {
    return activated && configuration().enabled().get();
  }

  Remote.View view() {
    return invalidPort ? INVALID : remote == null ? Remote.OFF : remote.view();
  }

  @Override
  protected Class<VoiceConfig> configurationClass() {
    return VoiceConfig.class;
  }

  public static final class Shutdown {
    private final VoiceAddon addon;

    Shutdown(VoiceAddon addon) {
      this.addon = addon;
    }

    @Subscribe
    public void shutdown(ShutdownEvent event) {
      addon.onDeactivated();
    }
  }
}
