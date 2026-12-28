package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

/** The game rules of any level. Since 1.21.2 only server levels have them; a client level always answered with the defaults. */
public final class OldRules {
    private static final Map<Level, GameRules> CLIENT = new WeakHashMap<>();

    private OldRules() {}

    public static GameRules of(Level level) {
        if (level instanceof ServerLevel server) return server.getGameRules();
        synchronized (CLIENT) {
            return CLIENT.computeIfAbsent(level, l -> new GameRules(l.enabledFeatures()));
        }
    }
}
