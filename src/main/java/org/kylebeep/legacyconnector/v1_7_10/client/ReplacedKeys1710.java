package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.core.input.KeyRepeats;

/**
 * A key of the game that a mod put a binding of its own in place of ({@code gameSettings.keyBindSneak = new ToggledKey(...)}). 1.7.10 read the field each tick
 * and asked what stood there; the game asks its own mapping, which is given the answers of the mod's binding before the tick reads it.
 */
public final class ReplacedKeys1710 {
    private ReplacedKeys1710() {}

    /** How often the game asks {@code isPressed} in a tick: never (keys that are held), once, or until it says no. */
    enum Presses { NONE, ONCE, ALL }

    /** At the start of a tick, after the mods' own tick handlers. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null || mc.player == null) return;
        GameSettings s = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(null);
        if (s == null) return;
        var o = mc.options;
        boolean playing = mc.screen == null && mc.getOverlay() == null;
        ask(s.keyBindForward, o.keyUp, Presses.NONE, playing);
        ask(s.keyBindLeft, o.keyLeft, Presses.NONE, playing);
        ask(s.keyBindBack, o.keyDown, Presses.NONE, playing);
        ask(s.keyBindRight, o.keyRight, Presses.NONE, playing);
        ask(s.keyBindJump, o.keyJump, Presses.NONE, playing);
        ask(s.keyBindSneak, o.keyShift, Presses.NONE, playing);
        ask(s.keyBindSprint, o.keySprint, Presses.NONE, playing);
        ask(s.keyBindPlayerList, o.keyPlayerList, Presses.NONE, playing);
        ask(s.keyBindAttack, o.keyAttack, Presses.ALL, playing);
        ask(s.keyBindUseItem, o.keyUse, Presses.ALL, playing);
        ask(s.keyBindPickBlock, o.keyPickItem, Presses.ALL, playing);
        ask(s.keyBindDrop, o.keyDrop, Presses.ALL, playing);
        ask(s.keyBindInventory, o.keyInventory, Presses.ALL, playing);
        ask(s.keyBindChat, o.keyChat, Presses.ALL, playing);
        ask(s.keyBindCommand, o.keyCommand, Presses.ONCE, playing);
        for (int i = 0; i < o.keyHotbarSlots.length && i < s.keyBindsHotbar.length; i++) ask(s.keyBindsHotbar[i], o.keyHotbarSlots[i], Presses.ONCE, playing);
    }

    /** {@code own} takes over what the binding standing in the field answers; nothing while that is the game's own. */
    static void ask(KeyBinding standing, KeyMapping own, Presses presses, boolean playing) {
        if (standing == null || standing.mcc$ofGame()) return;
        standing.mcc$modern(); // one that was never registered hears of its key too: 1.7.10 knew every binding that was made
        hold(own, standing.getIsKeyPressed());
        if (presses == Presses.NONE) return;
        int count = 0;
        // a binding that always says yes would have hung 1.7.10
        if (playing) while (count < (presses == Presses.ONCE ? 1 : 100) && standing.isPressed()) count++;
        KeyRepeats.set(own, count);
    }

    private static void hold(KeyMapping own, boolean down) {
        if (own.isDown() == down) return;
        own.setDown(down);
        if (own.isDown() != down) own.setDown(true); // sneaking and sprinting set to toggle: a press turns it over
    }
}
