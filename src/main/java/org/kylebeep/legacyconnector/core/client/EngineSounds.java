package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.kylebeep.legacyconnector.v1_12_2.client.Fields1122;

/** What the sound engine plays now, whoever started it. */
public final class EngineSounds {
    private EngineSounds() {}

    /** The sounds a mod took out of the old sound manager's list: they go on, but no longer count as playing there and are not stopped through it. */
    private static final java.util.Set<SoundInstance> TAKEN_OUT = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    public static void takeOut(SoundInstance sound) {
        if (sound != null) TAKEN_OUT.add(sound);
    }

    /** The sound was started again. */
    public static void putBack(SoundInstance sound) {
        TAKEN_OUT.remove(sound);
    }

    public static boolean takenOut(SoundInstance sound) {
        return TAKEN_OUT.contains(sound);
    }

    /** Empty off the game's thread, which alone changes the engine's list. */
    public static List<SoundInstance> now() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread() || mc.getSoundManager() == null) return List.of();
        Object engine = Fields1122.get(SoundManager.class, mc.getSoundManager(), "soundEngine");
        List<SoundInstance> out = new ArrayList<>();
        if (engine != null && Fields1122.get(SoundEngine.class, engine, "instanceToChannel") instanceof Map<?, ?> channels) {
            for (Object sound : channels.keySet()) if (sound instanceof SoundInstance one) out.add(one);
        }
        return out;
    }
}
