package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Map;
import net.minecraft.client.gui.screens.Screen;

/**
 * The ids 1.12.2's own screens gave their buttons (read from its classes, Forge's two "Mods" buttons too), by today's screen and the button's text. Mods find a button by its id, and
 * hear of its press with it. A button of today that 1.12.2 had none for is not listed.
 */
final class OldButtonIds1122 {
    static final Map<Class<? extends Screen>, Map<String, Integer>> IDS = Map.ofEntries(
            Map.entry(net.minecraft.client.gui.screens.options.OptionsScreen.class, Map.of("options.skinCustomisation", 110, "options.sounds", 106, "options.video", 101, "options.controls", 100, "options.language", 102, "options.chat", 103, "options.resourcepack", 105, "options.difficulty", 108, "gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.VideoSettingsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.controls.ControlsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.controls.KeyBindsScreen.class, Map.of("controls.resetAll", 201, "gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.SoundOptionsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.ChatOptionsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.SkinCustomizationScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.LanguageSelectScreen.class, Map.of("gui.done", 6)),
            Map.entry(net.minecraft.client.gui.screens.packs.PackSelectionScreen.class, Map.of("pack.openFolder", 2, "gui.done", 1)),
            Map.entry(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class, Map.of("selectWorld.select", 1, "selectWorld.create", 3, "selectWorld.edit", 4, "selectWorld.delete", 2, "selectWorld.recreate", 5, "gui.back", 0)),
            Map.entry(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class, Map.of("selectServer.select", 1, "selectServer.edit", 7, "selectServer.delete", 2, "selectServer.direct", 4, "selectServer.add", 3, "selectServer.refresh", 8, "gui.back", 0)),
            Map.entry(net.minecraft.client.gui.screens.InBedChatScreen.class, Map.of("multiplayer.stopSleeping", 1)),
            Map.entry(net.minecraft.client.gui.screens.DisconnectedScreen.class, Map.of("gui.toMenu", 0, "gui.toTitle", 0)),
            Map.entry(net.minecraft.client.gui.screens.ShareToLanScreen.class, Map.of("lanServer.start", 101, "gui.cancel", 102, "selectWorld.gameMode", 104, "selectWorld.allowCommands.new", 103)),
            Map.entry(net.minecraft.client.gui.screens.DeathScreen.class, Map.of("deathScreen.respawn", 0, "deathScreen.spectate", 0, "deathScreen.titleScreen", 1)),
            Map.entry(net.minecraft.client.gui.screens.achievement.StatsScreen.class, Map.of("gui.done", 0, "stat.generalButton", 1, "stat.itemsButton", 3, "stat.mobsButton", 4)),
            Map.entry(net.minecraft.client.gui.screens.TitleScreen.class, Map.of("fml.menu.mods", 6)),
            Map.entry(net.minecraft.client.gui.screens.PauseScreen.class, Map.of("fml.menu.mods", 12)));

    private OldButtonIds1122() {}

    /** The old id of a button with this text key, or null. */
    static Integer of(Screen screen, String key) {
        for (Class<?> c = screen.getClass(); c != null && c != Screen.class; c = c.getSuperclass()) {
            Map<String, Integer> ids = IDS.get(c);
            if (ids != null) return ids.get(key);
        }
        return null;
    }
}
