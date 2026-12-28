package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.effect.MobEffect;

/**
 * 1.13.2's icon of a potion: a number, the cell of 18 by 18 pixels in the texture bound when it is drawn, twelve cells in a row ({@code setIconIndex(x, y)}
 * keeps {@code x + y * 12}; no number, no icon). 1.14 gave every effect a sprite of its own name instead. Drawn by {@code client.EffectIcons1132}.
 */
public final class EffectIcon1132 {
    private static final Map<MobEffect, Integer> CELLS = new ConcurrentHashMap<>();

    private EffectIcon1132() {}

    /** A mod's effect with its own {@code hasStatusIcon()}, where mods bind the texture of their icons. */
    public interface OwnHasIcon {
        boolean func_76400_d();
    }

    /** A mod's effect with its own {@code getStatusIconIndex()}. */
    public interface OwnIndex {
        int func_76392_e();
    }

    /** {@code potion.setIconIndex(x, y)}. */
    public static MobEffect setIconIndex(MobEffect effect, int x, int y) {
        CELLS.put(effect, x + y * 12);
        return effect;
    }

    /** {@code potion.hasStatusIcon()}. */
    public static boolean hasIcon(MobEffect effect) {
        return effect instanceof OwnHasIcon own ? own.func_76400_d() : superHasIcon(effect);
    }

    /** {@code super.hasStatusIcon()}. */
    public static boolean superHasIcon(MobEffect effect) {
        return superIndex(effect) >= 0;
    }

    /** {@code potion.getStatusIconIndex()}. */
    public static int index(MobEffect effect) {
        return effect instanceof OwnIndex own ? own.func_76392_e() : superIndex(effect);
    }

    /** {@code super.getStatusIconIndex()}. */
    public static int superIndex(MobEffect effect) {
        Integer cell = CELLS.get(effect);
        return cell != null ? cell : VanillaCells.of(effect);
    }

    /** The cells the vanilla effects had in 1.13.2 (read from {@code Potion}'s registration). */
    static final class VanillaCells {
        private static final Map<String, Integer> CELL = Map.ofEntries(Map.entry("speed", 0), Map.entry("slowness", 1), Map.entry("haste", 2),
                Map.entry("mining_fatigue", 3), Map.entry("strength", 4), Map.entry("weakness", 5), Map.entry("poison", 6), Map.entry("regeneration", 7),
                Map.entry("slow_falling", 8), Map.entry("conduit_power", 9), Map.entry("dolphins_grace", 10), Map.entry("invisibility", 12),
                Map.entry("hunger", 13), Map.entry("jump_boost", 14), Map.entry("nausea", 15), Map.entry("night_vision", 16), Map.entry("blindness", 17),
                Map.entry("resistance", 18), Map.entry("fire_resistance", 19), Map.entry("water_breathing", 24), Map.entry("wither", 25),
                Map.entry("absorption", 26), Map.entry("levitation", 27), Map.entry("glowing", 28), Map.entry("luck", 29), Map.entry("unluck", 30),
                Map.entry("health_boost", 31));

        private VanillaCells() {}

        static int of(MobEffect effect) {
            var id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect);
            return id == null || !id.getNamespace().equals("minecraft") ? -1 : CELL.getOrDefault(id.getPath(), -1);
        }

        /** The vanilla effect whose icon was in this cell, or null. */
        static MobEffect at(int cell) {
            for (var e : CELL.entrySet()) {
                if (e.getValue() == cell) {
                    return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(e.getKey()));
                }
            }
            return null;
        }
    }

    /** The vanilla effect whose icon was in this cell of the inventory texture, or null. */
    public static MobEffect vanillaAt(int cell) {
        return VanillaCells.at(cell);
    }
}
