package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.16's {@code PotionBrewing.MixPredicate(T from, Ingredient, T to)} (Forge 36: {@code T extends ForgeRegistryEntry}, {@code Object} here), which
 * Quark's PotionReflection finds by reflection in its class initializer: the stand-in class has it, public, and the handle Quark makes of it links.
 */
class LegacyBrewingMix1165Test {
    @BeforeAll
    static void game() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void forge36ConstructorIsThere() throws Exception {
        // the class name string becomes the stand-in (stage D's class renames reach class-name strings), the class literal ForgeRegistryEntry Object
        var ctor = LegacyBrewing.Mix.class.getConstructor(MethodType.methodType(void.class, Object.class, Ingredient.class, Object.class).parameterArray());
        assertNotNull(ctor);
        // Quark: lookup().unreflectConstructor(ctor).asType(methodType(Object, ForgeRegistryEntry, Ingredient, ForgeRegistryEntry))
        var handle = MethodHandles.lookup().unreflectConstructor(ctor)
                .asType(MethodType.methodType(Object.class, Object.class, Ingredient.class, Object.class));
        assertEquals(3, handle.type().parameterCount());
    }

    @Test
    void nothingDoesNotMix() {
        assertThrows(IllegalArgumentException.class, () -> LegacyBrewing.Mix.registeredHolder(null));
    }

    /** An entry type of a mod's own (weapon oils): Forge 36 to 40 took any registry entry. */
    static final class Oil {}

    @Test
    void entriesOfAModsOwnMix() {
        Oil from = new Oil(), to = new Oil();
        var mix = new LegacyBrewing.Mix<>((Object) from, (Ingredient) null, (Object) to);
        assertSame(from, mix.from.value());
        assertSame(to, mix.to.value());
        assertSame(from, LegacyBrewing.Mix.fromDelegate(mix).get(), "the from field mods read is a delegate of the entry");
        assertSame(to, LegacyBrewing.Mix.toDelegate(mix).get());
        assertSame(from, LegacyBrewing.Mix.fromValue(mix));
    }

    @Test
    void anEntryOfAnotherRegistryIsItsRegisteredOne() {
        var sound = net.minecraft.sounds.SoundEvents.ANVIL_BREAK;
        var holder = LegacyBrewing.Mix.registeredHolder(sound);
        assertSame(sound, holder.value());
        assertEquals(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getKey(sound), holder.key().location());
    }
}
