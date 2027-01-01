package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.MakingRegistries1201;

/** A mod's effect read by its hook in the game's code while another mod makes its registries, before anything is registered. */
class EntryReadEarly1201Test {
    private static final class Glow extends MobEffect {
        private Glow() {
            super(MobEffectCategory.HARMFUL, 0x77FF00);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static EarlyHolder1201<MobEffect, MobEffect> holder(String name, java.util.function.Supplier<MobEffect> maker) {
        ResourceKey<MobEffect> key = ResourceKey.create(Registries.MOB_EFFECT, ResourceLocation.fromNamespaceAndPath("mymod", name));
        return new EarlyHolder1201<>(key, new EarlyHolder1201.Entry<>(maker));
    }

    @Test
    void theEntryIsMadeWhenItIsReadWhileRegistriesAreMade() {
        int[] made = {0};
        var glow = holder("glow", () -> {
            made[0]++;
            return new Glow();
        });
        assertThrows(NullPointerException.class, glow::value, "at any other time it is not there yet");
        MobEffect[] read = new MobEffect[1];
        MakingRegistries1201.during(() -> read[0] = glow.value());
        assertSame(read[0], glow.value(), "the one that is registered later");
        assertSame(1, made[0]);
        assertThrows(NullPointerException.class, holder("other", Glow::new)::value, "over with the handler");
    }

    @Test
    void anEntryThatNeedsItselfIsNotThereYet() {
        EarlyHolder1201<?, ?>[] self = new EarlyHolder1201<?, ?>[1];
        self[0] = holder("self", () -> (MobEffect) self[0].value());
        MakingRegistries1201.during(() -> assertThrows(NullPointerException.class, self[0]::value));
    }
}
