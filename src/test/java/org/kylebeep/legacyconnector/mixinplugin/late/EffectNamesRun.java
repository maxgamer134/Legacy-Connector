package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Field;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.monster.Zombie;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryOverrides1201;

/** An old mod's effects under names of the game's and one of its own; prints their turns out of 100 ticks and what they do to a mob. */
public final class EffectNamesRun {
    private EffectNamesRun() {}

    /** {@code super} for the turns; the work as the mod says. */
    private static final class Own extends MobEffect {
        Own() {
            super(MobEffectCategory.HARMFUL, 0);
        }
    }

    /** A mob that is hurt and wants healing; it writes down what it gets. */
    private static class Mob extends Zombie {
        private float healed;

        private Mob() {
            super(null);
        }

        @Override
        public float getHealth() {
            return 5;
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 20;
        }

        @Override
        public boolean isInvertedHealAndHarm() {
            return false;
        }

        @Override
        public void heal(float amount) {
            healed += amount;
        }
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Mob mob = (Mob) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Mob.class);
        MappedRegistry<MobEffect> effects = (MappedRegistry<MobEffect>) BuiltInRegistries.MOB_EFFECT;
        effects.unfreeze();
        for (String name : new String[] {"poison", "wither", "regeneration", "hunger", "instant_health", "saturation", "speed", "own"}) {
            MobEffect effect = new Own();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(name.equals("own") ? "m" : "minecraft", name);
            if (name.equals("own")) effects.register(net.minecraft.resources.ResourceKey.create(effects.key(), id), effect, new net.minecraft.core.RegistrationInfo(java.util.Optional.empty(), Lifecycle.stable()));
            else if (!RegistryOverrides1201.take(effects, id, effect)) throw new IllegalStateException(name);
            int turns = 0;
            for (int tick = 1; tick <= 100; tick++) if (effect.shouldApplyEffectTickThisTick(tick, 0)) turns++;
            String work = "";
            if (name.equals("regeneration") || name.equals("instant_health") || name.equals("own")) {
                mob.healed = 0;
                boolean stays = effect.applyEffectTick(mob, 0);
                work = " heals " + mob.healed + " stays " + stays;
                mob.healed = 0;
                effect.applyInstantenousEffect(null, null, mob, 0, 0.5);
                work += " half splash " + mob.healed;
            }
            System.out.println("EFFECT " + name + " " + turns + work);
        }
        System.out.flush();
        System.exit(0);
    }
}
