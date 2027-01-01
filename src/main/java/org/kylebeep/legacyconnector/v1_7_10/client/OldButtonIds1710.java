package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * The ids 1.7.10's own screens gave their buttons (read from its classes, with Forge's two "Mods" buttons), by today's screen and the button's text. A button of
 * today that 1.7.10 had none for is not listed.
 */
final class OldButtonIds1710 {
    static final Map<Class<? extends Screen>, Map<String, Integer>> IDS = Map.ofEntries(
            Map.entry(net.minecraft.client.gui.screens.TitleScreen.class, Map.of("menu.singleplayer", 1, "menu.multiplayer", 2, "menu.online", 14, "fml.menu.mods", 6, "menu.options", 0, "menu.quit", 4, "options.language", 5)),
            Map.entry(net.minecraft.client.gui.screens.PauseScreen.class, Map.of("menu.returnToGame", 4, "gui.advancements", 5, "gui.stats", 6, "menu.shareToLan", 7, "menu.options", 0, "menu.returnToMenu", 1, "menu.disconnect", 1, "fml.menu.mods", 12)),
            Map.entry(net.minecraft.client.gui.screens.options.OptionsScreen.class, Map.of("options.difficulty", 11, "options.sounds", 106, "options.video", 101, "options.controls", 100, "options.language", 102, "options.chat", 103, "options.resourcepack", 105, "gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.VideoSettingsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.controls.ControlsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.controls.KeyBindsScreen.class, Map.of("controls.resetAll", 201, "gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.SoundOptionsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.ChatOptionsScreen.class, Map.of("gui.done", 200)),
            Map.entry(net.minecraft.client.gui.screens.options.LanguageSelectScreen.class, Map.of("gui.done", 6)),
            Map.entry(net.minecraft.client.gui.screens.packs.PackSelectionScreen.class, Map.of("pack.openFolder", 2, "gui.done", 1)),
            Map.entry(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class, Map.of("selectWorld.select", 1, "selectWorld.create", 3, "selectWorld.edit", 6, "selectWorld.delete", 2, "selectWorld.recreate", 7, "gui.back", 0)),
            Map.entry(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class, Map.of("selectServer.select", 1, "selectServer.edit", 7, "selectServer.delete", 2, "selectServer.direct", 4, "selectServer.add", 3, "selectServer.refresh", 8, "gui.back", 0)),
            Map.entry(net.minecraft.client.gui.screens.InBedChatScreen.class, Map.of("multiplayer.stopSleeping", 1)),
            Map.entry(net.minecraft.client.gui.screens.DisconnectedScreen.class, Map.of("gui.toMenu", 0, "gui.toTitle", 0)),
            Map.entry(net.minecraft.client.gui.screens.ShareToLanScreen.class, Map.of("lanServer.start", 101, "gui.cancel", 102, "selectWorld.gameMode", 104, "selectWorld.allowCommands.new", 103)),
            Map.entry(net.minecraft.client.gui.screens.DeathScreen.class, Map.of("deathScreen.respawn", 0, "deathScreen.spectate", 0, "deathScreen.titleScreen", 1)),
            Map.entry(net.minecraft.client.gui.screens.achievement.StatsScreen.class, Map.of("gui.done", 0, "stat.generalButton", 1, "stat.itemsButton", 3, "stat.mobsButton", 4)));

    private OldButtonIds1710() {}

    /** The old id of a button with this text key, or null. */
    static Integer of(Screen screen, String key) {
        for (Class<?> c = screen.getClass(); c != null && c != Screen.class; c = c.getSuperclass()) {
            Map<String, Integer> ids = IDS.get(c);
            if (ids != null) return ids.get(key);
        }
        return null;
    }

    /** The translation key of a button's text, a setting's without its value ("Difficulty: Hard"); empty for a text without one. */
    static String textKey(Component text) {
        if (!(text.getContents() instanceof TranslatableContents t)) return "";
        boolean setting = t.getKey().equals("options.generic_value") && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component;
        return setting ? textKey((Component) t.getArgs()[0]) : t.getKey();
    }
}
