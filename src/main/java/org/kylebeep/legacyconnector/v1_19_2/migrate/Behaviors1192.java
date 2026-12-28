package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.function.Predicate;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.behavior.StopAttackingIfTargetInvalid;
import net.minecraft.world.entity.ai.behavior.SetEntityLookTarget;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.RandomStroll;
import net.minecraft.world.entity.ai.behavior.StayCloseToTarget;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import java.util.function.Function;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.GoToTargetLocation;
import net.minecraft.world.entity.ai.behavior.LocateHidingPlace;
import net.minecraft.world.entity.ai.behavior.MoveToSkySeeingSpot;
import net.minecraft.world.entity.ai.behavior.PoiCompetitorScan;
import net.minecraft.world.entity.ai.behavior.VillageBoundRandomStroll;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.raid.Raid;

/**
 * Forward stage C, round 10 (entity-ai): brain behaviors that were classes up to 1.19.2 and became factories in 1.19.3, where the factory needs
 * more than the constructor's arguments ({@code forward/1.19.2/mc-calls.tsv}, block {@code r10-entity-ai}). The raid ones are 1.19.2's subclasses
 * with their start condition, built as 1.21.1's villager raid package builds them.
 */
public final class Behaviors1192 {
    private Behaviors1192() {
    }

    /** {@code new PoiCompetitorScan(profession)}: 1.19.3 reads the villager's own profession (the one a villager's package was built with). */
    public static BehaviorControl<Villager> poiCompetitorScan(VillagerProfession profession) {
        return PoiCompetitorScan.create();
    }

    /** {@code new GoOutsideToCelebrate(speed)}: walk to a spot under the open sky once the raid at the villager is won. */
    public static BehaviorControl<LivingEntity> goOutsideToCelebrate(float speed) {
        return BehaviorBuilder.sequence(BehaviorBuilder.triggerIf(Behaviors1192::raidWon), MoveToSkySeeingSpot.create(speed));
    }

    /** {@code new VictoryStroll(speed)}: stroll around the village once the raid is won. */
    public static BehaviorControl<PathfinderMob> victoryStroll(float speed) {
        return BehaviorBuilder.sequence(BehaviorBuilder.triggerIf(Behaviors1192::raidWon), VillageBoundRandomStroll.create(speed));
    }

    /** {@code new LocateHidingPlaceDuringRaid(radius, speed)}: find a hiding place (within one block) while a raid is going on. */
    public static BehaviorControl<LivingEntity> locateHidingPlaceDuringRaid(int radius, float speed) {
        return BehaviorBuilder.sequence(BehaviorBuilder.triggerIf(Behaviors1192::raidActive), LocateHidingPlace.create(radius, speed, 1));
    }

    /** {@code new GoToCelebrateLocation(closeEnough, speed)}: walk to the remembered celebrate location (piglins). */
    public static <E extends Mob> BehaviorControl<E> goToCelebrateLocation(int closeEnough, float speed) {
        return GoToTargetLocation.create(MemoryModuleType.CELEBRATE_LOCATION, closeEnough, speed);
    }

    static boolean raidWon(ServerLevel level, LivingEntity entity) {
        Raid raid = level.getRaidAt(entity.blockPosition());
        return raid != null && raid.isVictory();
    }

    static boolean raidActive(ServerLevel level, LivingEntity entity) {
        Raid raid = level.getRaidAt(entity.blockPosition());
        return raid != null && raid.isActive() && !raid.isVictory() && !raid.isLoss();
    }

    /** {@code new StayCloseToTarget(target, closeEnough, tooFar, speed)}: 1.21.1's factory also asks whether to follow at all; 1.19.2 always did. */
    public static BehaviorControl<LivingEntity> stayCloseToTarget(Function<LivingEntity, Optional<PositionTracker>> target, int closeEnough, int tooFar,
            float speed) {
        return StayCloseToTarget.create(target, entity -> true, closeEnough, tooFar, speed);
    }

    /** {@code new RandomStroll(speed, horizontal, vertical, mayStrollFromWater)}: the factory with those distances has no water flag. */
    public static BehaviorControl<PathfinderMob> randomStroll(float speed, int horizontal, int vertical, boolean mayStrollFromWater) {
        BehaviorControl<PathfinderMob> stroll = RandomStroll.stroll(speed, horizontal, vertical);
        return mayStrollFromWater ? stroll : outOfWater(stroll);
    }

    /** {@code new FlyingRandomStroll(speed, mayStrollFromWater)}. */
    public static BehaviorControl<PathfinderMob> flyingRandomStroll(float speed, boolean mayStrollFromWater) {
        BehaviorControl<PathfinderMob> stroll = RandomStroll.fly(speed);
        return mayStrollFromWater ? stroll : outOfWater(stroll);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BehaviorControl<PathfinderMob> outOfWater(BehaviorControl<PathfinderMob> task) {
        return (BehaviorControl) BrainTasks1192.runIf(entity -> !entity.isInWaterOrBubble(), (BehaviorControl) task);
    }

    /** {@code new SetEntityLookTarget(tag, maxDistance)}: look at an entity of the tagged types. */
    public static OneShot<LivingEntity> lookAtTagged(TagKey<EntityType<?>> tag, float maxDistance) {
        return SetEntityLookTarget.create(entity -> entity.getType().is(tag), maxDistance);
    }

    /** {@code new StopAttackingIfTargetInvalid(onErased)} of 1.17.1 and 1.18.2, told the mob alone. */
    public static BehaviorControl<Mob> stopAttackingIfInvalid(Consumer<Mob> onErased) {
        return StopAttackingIfTargetInvalid.create((mob, target) -> onErased.accept(mob));
    }

    /** {@code new StopAttackingIfTargetInvalid(stopWhen, onErased)} of 1.17.1 and 1.18.2; these versions gave up on unreachable targets. */
    public static BehaviorControl<Mob> stopAttackingIfInvalid(Predicate<LivingEntity> stopWhen, Consumer<Mob> onErased) {
        return StopAttackingIfTargetInvalid.create(stopWhen, (mob, target) -> onErased.accept(mob), true);
    }

    /** The same of 1.19.2, told the mob and the target. */
    public static BehaviorControl<Mob> stopAttackingIfInvalid(Predicate<LivingEntity> stopWhen, BiConsumer<Mob, LivingEntity> onErased) {
        return StopAttackingIfTargetInvalid.create(stopWhen, onErased, true);
    }
}
