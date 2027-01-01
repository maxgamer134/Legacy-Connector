package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

/**
 * The work of an effect that took the name of one of the game's. Up to 1.20.1 {@code MobEffect} itself held what poison, wither, regeneration, hunger,
 * saturation, instant health and instant damage do, and how often, and asked {@code this == MobEffects.POISON}; Forge pointed {@code MobEffects} at an
 * override. So a mod's effect registered as {@code minecraft:poison} came round as often as poison does, and did poison's work where the mod left it to
 * {@code super}. 1.21.1 moved that into a class per effect and the base class does nothing: an override never had a turn. Here the base class of an override
 * asks the game's effect it replaced.
 */
public final class EffectNames1201 {
    private EffectNames1201() {}

    private static final Set<String> TIMED = Set.of("regeneration", "poison", "wither", "hunger");
    private static final Set<String> INSTANT = Set.of("instant_health", "instant_damage");
    private static final Map<MobEffect, MobEffect> REPLACED = new ConcurrentHashMap<>();
    /** What {@link #REPLACED} holds for an effect with a name of its own. */
    private static final MobEffect NONE = MobEffects.LUCK.value();

    /** The game's effect whose turns {@code effect} has, or null. */
    public static MobEffect turns(MobEffect effect) {
        MobEffect game = replaced(effect);
        return game != null && TIMED.contains(name(effect)) ? game : null;
    }

    /** The game's effect whose work {@code effect} does, or null. */
    public static MobEffect work(MobEffect effect) {
        MobEffect game = replaced(effect);
        if (game == null) return null;
        String name = name(effect);
        return TIMED.contains(name) || INSTANT.contains(name) || name.equals("saturation") ? game : null;
    }

    /** The game's effect whose work of a splash {@code effect} does, or null. */
    public static MobEffect instant(MobEffect effect) {
        MobEffect game = replaced(effect);
        return game != null && INSTANT.contains(name(effect)) ? game : null;
    }

    private static String name(MobEffect effect) {
        return BuiltInRegistries.MOB_EFFECT.getKey(effect).getPath();
    }

    private static MobEffect replaced(MobEffect effect) {
        if (!RegistryOverrides1201.any()) return null;
        if (effect != null) return null;
        MobEffect game = REPLACED.get(effect);
        if (game == null) {
            ResourceKey<MobEffect> key = BuiltInRegistries.MOB_EFFECT.getResourceKey(effect).orElse(null);
            if (key == null) return null; // not registered yet: asked again
            game = NONE;
            if (BuiltInRegistries.MOB_EFFECT.get(key) == effect) {
                for (var old : RegistryOverrides1201.replaced(Registries.MOB_EFFECT).entrySet()) {
                    if (old.getValue() == key && old.getKey() instanceof MobEffect e && e.getClass().getName().startsWith("net.minecraft.")) game = e;
                }
            }
            REPLACED.put(effect, game);
        }
        return game == NONE ? null : game;
    }
}
