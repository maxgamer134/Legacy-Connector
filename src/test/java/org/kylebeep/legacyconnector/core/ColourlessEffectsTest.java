package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;

/** Until 1.20.1 a mob gave off particles only when the colour of its effects was not 0; mods hide the swirls of an effect that way. */
class ColourlessEffectsTest {
    private static final class Effect extends MobEffect {
        Effect(int colour) {
            super(MobEffectCategory.BENEFICIAL, colour);
        }
    }

    private static Holder<MobEffect> hostedPlain, hostedRed, modernPlain;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        var registry = (MappedRegistry<?>) BuiltInRegistries.MOB_EFFECT;
        boolean closed = registry.frozen;
        registry.unfreeze();
        LegacyProblems.markLegacyNamespace("oldeffects");
        hostedPlain = effect("oldeffects", "plain", 0);
        hostedRed = effect("oldeffects", "red", 0xFF0000);
        modernPlain = effect("neweffects", "plain", 0);
        registry.frozen = closed; // left open it takes the effects of later tests, which count on it not to
    }

    private static Holder<MobEffect> effect(String namespace, String name, int colour) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, ResourceLocation.fromNamespaceAndPath(namespace, name), new Effect(colour));
    }

    @Test
    void anOldModsEffectWithoutColourGivesNoParticles() {
        var plain = new MobEffectInstance(hostedPlain, 100);
        var red = new MobEffectInstance(hostedRed, 100);
        assertEquals(List.of(), List.copyOf(ColourlessEffects.withParticles(List.of(plain))));
        assertEquals(List.of(red), List.copyOf(ColourlessEffects.withParticles(List.of(plain, red))));
    }

    @Test
    void theEffectsOfTheGameAndOfModernModsStayAsTheyAre() {
        var effects = List.of(new MobEffectInstance(modernPlain, 100), new MobEffectInstance(MobEffects.POISON, 100), new MobEffectInstance(hostedRed, 100));
        assertSame(effects, ColourlessEffects.withParticles(effects));
    }
}
