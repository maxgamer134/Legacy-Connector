package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;

/** A food's effect made with the mod's effect object before the effect is registered, as an item handler makes it; prints what the game finds afterwards. */
public final class LateEffectsRun {
    private LateEffectsRun() {}

    private static final class Own extends MobEffect {
        Own() {
            super(MobEffectCategory.BENEFICIAL, 0);
        }
    }

    public static void main(String[] args) {
        GameForTests.boot();
        MobEffect effect = new Own();
        MobEffectInstance food = HolderCompat.newEffect(effect, 100, 1);
        System.out.println("itself before " + (food.getEffect().value() == effect));
        ((MappedRegistry<?>) BuiltInRegistries.MOB_EFFECT).unfreeze();
        Holder<MobEffect> registered = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, ResourceLocation.fromNamespaceAndPath("late", "own"), effect);
        Map<Holder<MobEffect>, MobEffectInstance> active = new HashMap<>();
        MobEffectInstance eaten = new MobEffectInstance(food);
        active.put(eaten.getEffect(), eaten);
        System.out.println("active " + (active.get(registered) == eaten));
        System.out.println("saved " + ((CompoundTag) eaten.save()).getString("id"));
        System.out.println("registered " + (HolderCompat.holder(effect) == registered));
    }
}
