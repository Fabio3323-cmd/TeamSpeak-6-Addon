package dev.voicepanel.core;

import net.labymod.api.addon.AddonConfig;
import net.labymod.api.client.gui.screen.widget.widgets.input.NumberTextFieldWidget.NumberTextFieldSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.SliderWidget.SliderSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.SwitchWidget.SwitchSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.TextFieldWidget.TextFieldSetting;
import net.labymod.api.configuration.loader.annotation.ConfigName;
import net.labymod.api.configuration.loader.property.ConfigProperty;
import net.labymod.api.configuration.settings.annotation.SettingRequires;
import net.labymod.api.configuration.settings.annotation.SettingSection;

@ConfigName("settings")
public final class VoiceConfig extends AddonConfig {
  @SwitchSetting final ConfigProperty<Boolean> enabled = new ConfigProperty<>(true);

  @SettingSection("display")
  @SwitchSetting
  final ConfigProperty<Boolean> showChannel = new ConfigProperty<>(true);

  @SwitchSetting final ConfigProperty<Boolean> showCount = new ConfigProperty<>(false);
  @SwitchSetting final ConfigProperty<Boolean> compact = new ConfigProperty<>(false);
  @SwitchSetting final ConfigProperty<Boolean> panelBackground = new ConfigProperty<>(false);

  @SettingRequires(value = "panelBackground", invert = true)
  @SwitchSetting
  final ConfigProperty<Boolean> nameBackground = new ConfigProperty<>(true);

  @SliderSetting(min = 0, max = 100, steps = 5)
  final ConfigProperty<Integer> opacity = new ConfigProperty<>(75);

  @SettingSection("people")
  @SwitchSetting
  final ConfigProperty<Boolean> showSelf = new ConfigProperty<>(true);

  @SwitchSetting final ConfigProperty<Boolean> speakersOnly = new ConfigProperty<>(false);

  @SettingRequires(value = "speakersOnly", invert = true)
  @SwitchSetting
  final ConfigProperty<Boolean> speakersFirst = new ConfigProperty<>(false);

  @SettingRequires(value = "speakersOnly", invert = true)
  @SwitchSetting
  final ConfigProperty<Boolean> hideAway = new ConfigProperty<>(false);

  @SettingRequires(value = "speakersOnly", invert = true)
  @SwitchSetting
  final ConfigProperty<Boolean> hideMuted = new ConfigProperty<>(false);

  @SwitchSetting final ConfigProperty<Boolean> hideAlone = new ConfigProperty<>(false);
  @SwitchSetting final ConfigProperty<Boolean> hideOffline = new ConfigProperty<>(true);

  @SliderSetting(min = 1, max = 20, steps = 1)
  final ConfigProperty<Integer> limit = new ConfigProperty<>(8);

  @SettingSection("privacy")
  @SwitchSetting
  final ConfigProperty<Boolean> streamer = new ConfigProperty<>(false);

  @SettingSection("ranks")
  @SwitchSetting
  final ConfigProperty<Boolean> showGroups = new ConfigProperty<>(true);

  @SwitchSetting final ConfigProperty<Boolean> rememberGroups = new ConfigProperty<>(false);

  @SettingSection("advanced")
  @SettingRequires("showGroups")
  @SwitchSetting
  final ConfigProperty<Boolean> autoGroups = new ConfigProperty<>(false);

  @SettingRequires("showGroups")
  @TextFieldSetting(maxLength = 256)
  final ConfigProperty<String> groupMap = new ConfigProperty<>("");

  @SettingRequires("showGroups")
  @SwitchSetting
  final ConfigProperty<Boolean> homeOnly = new ConfigProperty<>(true);

  @SettingRequires("showGroups")
  @SwitchSetting
  final ConfigProperty<Boolean> showIds = new ConfigProperty<>(false);

  @SettingSection("connection")
  @NumberTextFieldSetting
  final ConfigProperty<Integer> port = new ConfigProperty<>(5899);

  @Override
  public ConfigProperty<Boolean> enabled() {
    return enabled;
  }

  void onChange(Runnable invalidate) {
    for (ConfigProperty<?> property :
        new ConfigProperty<?>[] {
          enabled,
          showChannel,
          showCount,
          compact,
          panelBackground,
          nameBackground,
          opacity,
          showSelf,
          speakersOnly,
          speakersFirst,
          hideAway,
          hideMuted,
          hideAlone,
          hideOffline,
          limit,
          streamer,
          showGroups,
          rememberGroups,
          autoGroups,
          groupMap,
          homeOnly,
          showIds,
          port
        }) property.addChangeListener(invalidate);
  }
}
