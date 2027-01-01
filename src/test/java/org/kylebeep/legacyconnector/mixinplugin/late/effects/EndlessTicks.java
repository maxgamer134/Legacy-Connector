package org.kylebeep.legacyconnector.mixinplugin.late.effects;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EndlessEffects;

/** Effects that the game itself ticks, with the mixins of {@code HurtRun} in it; prints the numbers their potions were asked with. */
public final class EndlessTicks {
    private EndlessTicks() {}

    private static final int ENDLESS = MobEffectInstance.INFINITE_DURATION;
    private static final List<Integer> asked = new ArrayList<>();

    private static boolean ask(int duration) {
        asked.add(duration);
        return false;
    }

    public static class Mob extends LivingEntity {
        Mob() {
            super(null, null);
        }

        @Override
        public Iterable<ItemStack> getArmorSlots() {
            return List.of();
        }

        @Override
        public ItemStack getItemBySlot(EquipmentSlot slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

        @Override
        public HumanoidArm getMainArm() {
            return HumanoidArm.RIGHT;
        }
    }

    public static class Of1710 extends legacyconnector.v1_7_10.net.minecraft.potion.Potion {
        Of1710() {
            super(30, false, 0);
        }

        @Override
        public boolean isReady(int duration, int amplifier) {
            return ask(duration);
        }
    }

    public static class Of1122 extends legacyconnector.v1_12_2.net.minecraft.potion.Potion {
        Of1122() {
            super(false, 0);
        }

        @Override
        public boolean isReady(int duration, int amplifier) {
            return ask(duration);
        }
    }

    public static class OfTheGame extends MobEffect {
        OfTheGame() {
            super(MobEffectCategory.BENEFICIAL, 0);
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return ask(duration);
        }
    }

    private static MobEffect host(String name, Object potion) throws ReflectiveOperationException {
        var made = Class.forName(name).getDeclaredConstructor(potion.getClass().getSuperclass());
        made.setAccessible(true);
        return (MobEffect) made.newInstance(potion);
    }

    private static MobEffectInstance three(LivingEntity mob, Holder<MobEffect> effect, int ticks) {
        var on = new MobEffectInstance(effect, ticks);
        for (int i = 0; i < 3; i++) on.tick(mob, () -> {});
        return on;
    }

    private static void asked(String name, LivingEntity mob, MobEffect effect) {
        asked.clear();
        var on = three(mob, Holder.direct(effect), ENDLESS);
        System.out.println("HIT " + name + "=" + asked + " then " + EndlessEffects.toOld(on) + ", to the game " + on.getDuration());
        asked.clear();
        three(mob, Holder.direct(effect), 5);
        System.out.println("HIT " + name + " of 5 ticks=" + asked);
    }

    public static void run() throws Exception {
        GameForTests.boot();
        LivingEntity mob = Allocated.of(Mob.class);
        mob.tickCount = 7777;
        asked("1.7.10", mob, host("org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge$LegacyMobEffect", new Of1710()));
        asked("1.12.2", mob, host("org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122$LegacyEffect", new Of1122()));
        asked("game", mob, new OfTheGame());
        var haste = three(mob, MobEffects.DIG_SPEED, ENDLESS);
        System.out.println("HIT view 1.7.10=" + legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(haste).getDuration());
        System.out.println("HIT view 1.12.2=" + legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(haste).getDuration());
    }
}
