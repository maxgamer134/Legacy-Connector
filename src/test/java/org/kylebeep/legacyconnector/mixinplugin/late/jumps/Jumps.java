package org.kylebeep.legacyconnector.mixinplugin.late.jumps;

import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HeadPlaces1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** Runs in a JVM of its own on the game's classes with the layer's mixins; prints how fast each goes up. */
public final class Jumps {
    private Jumps() {}

    /** The 1.12.2 view of a mob after the coremod: the getter of its base class answers 1. */
    public static class Changed extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        Changed() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public float getJumpUpwardsMotion() {
            return 1.0F;
        }
    }

    public static class AMob extends Pig {
        boolean seen;

        AMob() {
            super(null, null);
        }

        float asked() {
            return getJumpPower();
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 0.42F;
        }

        @Override
        protected float getBlockJumpFactor() {
            return 1;
        }

        @Override
        public boolean hasEffect(Holder<MobEffect> effect) {
            return false;
        }

        @Override
        public boolean isSprinting() {
            return false;
        }

        @Override
        public boolean canBeSeenByAnyone() {
            return seen;
        }

        @Override
        public double getVisibilityPercent(Entity looking) {
            return 1;
        }
    }

    public static class ASlime extends Slime {
        ASlime() {
            super(null, null);
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 0.42F;
        }

        @Override
        protected float getBlockJumpFactor() {
            return 1;
        }

        @Override
        public boolean hasEffect(Holder<MobEffect> effect) {
            return false;
        }
    }

    public static class AMagmaCube extends MagmaCube {
        AMagmaCube() {
            super(null, null);
        }

        @Override
        public int getSize() {
            return 2;
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 0.42F;
        }

        @Override
        protected float getBlockJumpFactor() {
            return 1;
        }

        @Override
        public boolean hasEffect(Holder<MobEffect> effect) {
            return false;
        }
    }

    public static class AHorse extends Horse {
        AHorse() {
            super(null, null);
        }

        void ridden() {
            executeRidersJump(0.5F, Vec3.ZERO);
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 0.42F;
        }

        @Override
        protected float getBlockJumpFactor() {
            return 1;
        }

        @Override
        public boolean hasEffect(Holder<MobEffect> effect) {
            return false;
        }
    }

    public static class Someone extends Player {
        Someone() {
            super(null, BlockPos.ZERO, 0, null);
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 0.42F;
        }

        @Override
        protected float getBlockJumpFactor() {
            return 1;
        }

        @Override
        public boolean hasEffect(Holder<MobEffect> effect) {
            return false;
        }

        @Override
        public boolean isSprinting() {
            return false;
        }

        @Override
        public void awardStat(net.minecraft.resources.ResourceLocation stat, int by) {}

        @Override
        public void causeFoodExhaustion(float by) {}

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    /** The 1.7.10 view of a sleeper. */
    public static class Sleeper extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer {
        Sleeper() {
            super(null, null);
        }
    }

    public static class Hooks {
        static int asked;

        public static boolean yes() {
            asked++;
            return true;
        }
    }

    private static void look(String name, String op, TargetingConditions how, AMob mob, AMob target) throws Exception {
        Hooks.asked = 0;
        HookedPlace.with("1.12.2", CoremodSites1122.TARGET_HIDDEN, Hooks.class, "yes", "()Z", op,
                () -> System.out.println("HIT target " + name + "=" + how.test(mob, target) + " asked " + Hooks.asked));
    }

    /** Whether a sleeper goes on sleeping when the hook ends the method with this answer. */
    @SuppressWarnings("unchecked")
    private static void bed(String name, String op, boolean client, BedSleepingProblem problem) throws Exception {
        var level = Allocated.of(net.minecraft.server.level.ServerLevel.class);
        Allocated.set(level, net.minecraft.world.level.Level.class, "isClientSide", client);
        Someone player = made(Someone.class, 0);
        Allocated.set(player, Entity.class, "level", level);
        var views = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((java.util.Map<Object, Object>) views.get(null)).put(player, Allocated.of(Sleeper.class));
        var event = new CanContinueSleepingEvent(player, problem);
        HookedPlace.with("1.7.10", CoremodSites.IN_BED, Hooks.class, "yes", "()Z", op, () -> HeadPlaces1710.askBed(event));
        System.out.println("HIT bed " + name + "=" + event.mayContinueSleeping());
    }

    private static <T extends LivingEntity> T made(Class<T> type, double x) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        Allocated.set(mob, Entity.class, "deltaMovement", Vec3.ZERO);
        Allocated.set(mob, Entity.class, "position", new Vec3(x, 0, 0));
        var view = Allocated.of(Changed.class);
        Allocated.set(view, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", mob);
        var remember = EntityBridge1122.class.getDeclaredMethod("remember", Entity.class, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        remember.setAccessible(true);
        remember.invoke(null, mob, view);
        return mob;
    }

    private static void up(String name, LivingEntity mob) {
        System.out.println("HIT " + name + "=" + String.format(Locale.ROOT, "%.2f", mob.getDeltaMovement().y));
    }

    @SuppressWarnings("unchecked")
    public static void run() throws Exception {
        GameForTests.entities();
        NeoForge.EVENT_BUS.start();
        var changed = CoremodGetters1122.Getter.class.getDeclaredField("changed");
        changed.setAccessible(true);
        ((Set<String>) changed.get(CoremodGetters1122.JUMP)).add(Changed.class.getName());
        Allocated.set(CoremodGetters1122.JUMP, CoremodGetters1122.Getter.class, "any", true);

        AMob mob = made(AMob.class, 0);
        mob.jumpFromGround();
        up("mob", mob);
        System.out.println("HIT asked=" + String.format(Locale.ROOT, "%.2f", mob.asked())); // by another than the jump
        Someone player = made(Someone.class, 0);
        player.jumpFromGround();
        up("player", player);
        ASlime slime = made(ASlime.class, 0);
        slime.jumpFromGround();
        up("slime", slime);
        AMagmaCube magma = made(AMagmaCube.class, 0);
        magma.jumpFromGround();
        up("magma", magma);
        AHorse horse = made(AHorse.class, 0);
        horse.ridden();
        up("horse", horse);

        TargetingConditions looks = TargetingConditions.forCombat().range(10);
        AMob near = made(AMob.class, 3), far = made(AMob.class, 20);
        look("goes on", "answers:false:1", looks, mob, near);
        look("hidden", "answers:true:0", looks, mob, near);
        look("near", "answers:true:1", looks, mob, near);
        look("far", "answers:true:1", looks, mob, far);
        // the task's own condition comes first
        look("wanted", "answers:true:1", looks.copy().selector(x -> x == near), mob, near);
        look("unwanted", "answers:true:1", looks.copy().selector(x -> x != near), mob, near);
        // an animal that looks for food attacks nobody: the game answers, here no and then yes
        TargetingConditions follows = TargetingConditions.forNonCombat().range(10).ignoreLineOfSight();
        look("followed unseen", "answers:true:1", follows, mob, near);
        near.seen = true;
        look("followed", "answers:true:1", follows, mob, near);
        look("followed for no food", "answers:true:1", follows.copy().selector(x -> false), mob, near);

        bed("gone, server", "answers:true:1", false, BedSleepingProblem.NOT_POSSIBLE_HERE);
        bed("gone, client", "answers:true:1", true, BedSleepingProblem.NOT_POSSIBLE_HERE);
        bed("there, server", "answers:true:0", false, null);
        bed("there, client", "answers:true:0", true, null);
    }
}
