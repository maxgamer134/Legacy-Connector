package org.kylebeep.legacyconnector.v1_12_2.entity;

/** The game's private entity fields behind the 1.12.2 fields the shim's accessors offer ({@link ModernField1122}). */
public final class VanillaFields1122 {
    private VanillaFields1122() {}

    public static final ModernField1122 AGEABLE_FORCED_AGE = new ModernField1122(net.minecraft.world.entity.AgeableMob.class, "forcedAge");
    public static final ModernField1122 ITEM_FRAME_DROP_CHANCE = new ModernField1122(net.minecraft.world.entity.decoration.ItemFrame.class, "dropChance");
    public static final ModernField1122 ENTITY_FIRST_TICK = new ModernField1122(net.minecraft.world.entity.Entity.class, "firstTick");
    public static final ModernField1122 LIVING_USE_LEFT = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "useItemRemaining");
    public static final ModernField1122 LIVING_LAND_MOVEMENT = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "speed");
    public static final ModernField1122 LIVING_ABSORPTION = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "absorptionAmount");
    public static final ModernField1122 LIVING_LAST_ATTACK_TIME = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "lastHurtMobTimestamp");
    public static final ModernField1122 LIVING_LAST_DAMAGE_STAMP = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "lastDamageStamp");
    public static final ModernField1122 LIVING_RUN = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "run");
    public static final ModernField1122 LIVING_RUN_O = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "oRun");
    public static final ModernField1122 LIVING_ROT_OFFS = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "rotOffs");
    public static final ModernField1122 LIVING_ROT_A = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "rotA");
    public static final ModernField1122 LIVING_TIME_OFFS = new ModernField1122(net.minecraft.world.entity.LivingEntity.class, "timeOffs");
    public static final ModernField1122 PIG_STEERING_BOOST_TIME = new ModernField1122(net.minecraft.world.entity.ItemBasedSteering.class, "boostTime");
    public static final ModernField1122 PIG_STEERING = new ModernField1122(net.minecraft.world.entity.animal.Pig.class, "steering");
    public static final ModernField1122 PIG_STEERING_BOOSTING = new ModernField1122(net.minecraft.world.entity.ItemBasedSteering.class, "boosting");
    public static final ModernField1122 IRON_GOLEM_ATTACK_TIMER = new ModernField1122(net.minecraft.world.entity.animal.IronGolem.class, "attackAnimationTick");
    public static final ModernField1122 IRON_GOLEM_HOLD_ROSE_TICK = new ModernField1122(net.minecraft.world.entity.animal.IronGolem.class, "offerFlowerTick");
    public static final ModernField1122 PARROT_NEXT_FLAP = new ModernField1122(net.minecraft.world.entity.animal.Parrot.class, "nextFlap");
    public static final ModernField1122 CHICKEN_NEXT_FLAP = new ModernField1122(net.minecraft.world.entity.animal.Chicken.class, "nextFlap");
    public static final ModernField1122 PLAYER_LAST_LEVEL_UP = new ModernField1122(net.minecraft.world.entity.player.Player.class, "lastLevelUpTime");
    public static final ModernField1122 PLAYER_MP_HEALTH_SCORE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastRecordedHealthAndAbsorption");
    public static final ModernField1122 PLAYER_MP_FOOD_SCORE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastRecordedFoodLevel");
    public static final ModernField1122 PLAYER_MP_AIR_SCORE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastRecordedAirLevel");
    public static final ModernField1122 PLAYER_MP_ARMOR_SCORE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastRecordedArmor");
    public static final ModernField1122 PLAYER_MP_LEVEL_SCORE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastRecordedLevel");
    public static final ModernField1122 PLAYER_MP_EXPERIENCE_SCORE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastRecordedExperience");
    public static final ModernField1122 PLAYER_MP_RESPAWN_INVULNERABILITY = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "spawnInvulnerableTime");
    public static final ModernField1122 PLAYER_MP_LEVITATING_SINCE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "levitationStartTime");
    public static final ModernField1122 PLAYER_MP_LAST_ACTIVE = new ModernField1122(net.minecraft.server.level.ServerPlayer.class, "lastActionTime");
    public static final ModernField1122 GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION = new ModernField1122(net.minecraft.world.entity.monster.Guardian.class, "clientSideTailAnimation");
    public static final ModernField1122 GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION_O = new ModernField1122(net.minecraft.world.entity.monster.Guardian.class, "clientSideTailAnimationO");
    public static final ModernField1122 GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION_SPEED = new ModernField1122(net.minecraft.world.entity.monster.Guardian.class, "clientSideTailAnimationSpeed");
    public static final ModernField1122 GUARDIAN_CLIENT_SIDE_SPIKES_ANIMATION = new ModernField1122(net.minecraft.world.entity.monster.Guardian.class, "clientSideSpikesAnimation");
    public static final ModernField1122 GUARDIAN_CLIENT_SIDE_SPIKES_ANIMATION_O = new ModernField1122(net.minecraft.world.entity.monster.Guardian.class, "clientSideSpikesAnimationO");
    public static final ModernField1122 GUARDIAN_CLIENT_SIDE_ATTACK_TIME = new ModernField1122(net.minecraft.world.entity.monster.Guardian.class, "clientSideAttackTime");
    public static final ModernField1122 BLAZE_HEIGHT_OFFSET = new ModernField1122(net.minecraft.world.entity.monster.Blaze.class, "allowedHeightOffset");
    public static final ModernField1122 BLAZE_HEIGHT_OFFSET_UPDATE_TIME = new ModernField1122(net.minecraft.world.entity.monster.Blaze.class, "nextHeightOffsetChangeTick");
    public static final ModernField1122 ENDERMAN_LAST_CREEPY_SOUND = new ModernField1122(net.minecraft.world.entity.monster.EnderMan.class, "lastStareSound");
    public static final ModernField1122 ENDERMAN_TARGET_CHANGE_TIME = new ModernField1122(net.minecraft.world.entity.monster.EnderMan.class, "targetChangeTime");
    public static final ModernField1122 POLAR_BEAR_CLIENT_SIDE_STAND_ANIMATION_0 = new ModernField1122(net.minecraft.world.entity.animal.PolarBear.class, "clientSideStandAnimationO");
    public static final ModernField1122 POLAR_BEAR_CLIENT_SIDE_STAND_ANIMATION = new ModernField1122(net.minecraft.world.entity.animal.PolarBear.class, "clientSideStandAnimation");
    public static final ModernField1122 POLAR_BEAR_WARNING_SOUND_TICKS = new ModernField1122(net.minecraft.world.entity.animal.PolarBear.class, "warningSoundTicks");
    public static final ModernField1122 SHULKER_PREV_PEEK_AMOUNT = new ModernField1122(net.minecraft.world.entity.monster.Shulker.class, "currentPeekAmountO");
    public static final ModernField1122 SHULKER_CLIENT_OLD_ATTACH_POSITION = new ModernField1122(net.minecraft.world.entity.monster.Shulker.class, "clientOldAttachPosition");
    public static final ModernField1122 SHULKER_PEEK_AMOUNT = new ModernField1122(net.minecraft.world.entity.monster.Shulker.class, "currentPeekAmount");
    public static final ModernField1122 SHULKER_CLIENT_SIDE_TELEPORT_INTERPOLATION = new ModernField1122(net.minecraft.world.entity.monster.Shulker.class, "clientSideTeleportInterpolation");
    public static final ModernField1122 WITCH_POTION_USE_TIMER = new ModernField1122(net.minecraft.world.entity.monster.Witch.class, "usingTime");
    public static final ModernField1122 ILLUSION_ILLAGER_GHOST_TIME = new ModernField1122(net.minecraft.world.entity.monster.Illusioner.class, "clientSideIllusionTicks");
    public static final ModernField1122 PIG_ZOMBIE_RANDOM_SOUND_DELAY = new ModernField1122(net.minecraft.world.entity.monster.ZombifiedPiglin.class, "playFirstAngerSoundIn");
    public static final ModernField1122 DRAGON_GROWL_TIME = new ModernField1122(net.minecraft.world.entity.boss.enderdragon.EnderDragon.class, "growlTime");
    public static final ModernField1122 DRAGON_RING_BUFFER_INDEX = new ModernField1122(net.minecraft.world.entity.boss.enderdragon.EnderDragon.class, "posPointer");
    public static final ModernField1122 DRAGON_SITTING_DAMAGE_RECEIVED = new ModernField1122(net.minecraft.world.entity.boss.enderdragon.EnderDragon.class, "sittingDamageReceived");
    public static final ModernField1122 WITHER_BLOCK_BREAK_COUNTER = new ModernField1122(net.minecraft.world.entity.boss.wither.WitherBoss.class, "destroyBlocksTick");
    public static final ModernField1122 ARMOR_STAND_DISABLED_SLOTS = new ModernField1122(net.minecraft.world.entity.decoration.ArmorStand.class, "disabledSlots");
    public static final ModernField1122 ARMOR_STAND_PUNCH_COOLDOWN = new ModernField1122(net.minecraft.world.entity.decoration.ArmorStand.class, "lastHit");
    public static final ModernField1122 HORSE_EATING_COUNTER = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "eatingCounter");
    public static final ModernField1122 HORSE_OPEN_MOUTH_COUNTER = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "mouthCounter");
    public static final ModernField1122 HORSE_JUMP_REARING_COUNTER = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "standCounter");
    public static final ModernField1122 HORSE_SPRINT_COUNTER = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "sprintCounter");
    public static final ModernField1122 HORSE_HEAD_LEAN = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "eatAnim");
    public static final ModernField1122 HORSE_PREV_HEAD_LEAN = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "eatAnimO");
    public static final ModernField1122 HORSE_REARING_AMOUNT = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "standAnim");
    public static final ModernField1122 HORSE_PREV_REARING_AMOUNT = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "standAnimO");
    public static final ModernField1122 HORSE_MOUTH_OPENNESS = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "mouthAnim");
    public static final ModernField1122 HORSE_PREV_MOUTH_OPENNESS = new ModernField1122(net.minecraft.world.entity.animal.horse.AbstractHorse.class, "mouthAnimO");
    public static final ModernField1122 RABBIT_JUMP_DURATION = new ModernField1122(net.minecraft.world.entity.animal.Rabbit.class, "jumpDuration");
    public static final ModernField1122 RABBIT_CURRENT_MOVE_TYPE_DURATION = new ModernField1122(net.minecraft.world.entity.animal.Rabbit.class, "jumpDelayTicks");
    public static final ModernField1122 RABBIT_CARROT_TICKS = new ModernField1122(net.minecraft.world.entity.animal.Rabbit.class, "moreCarrotTicks");
    public static final ModernField1122 SKELETON_HORSE_SKELETON_TRAP_TIME = new ModernField1122(net.minecraft.world.entity.animal.horse.SkeletonHorse.class, "trapTime");
    public static final ModernField1122 SQUID_RANDOM_MOTION_SPEED = new ModernField1122(net.minecraft.world.entity.animal.Squid.class, "speed");
    public static final ModernField1122 SQUID_ROTATION_VELOCITY = new ModernField1122(net.minecraft.world.entity.animal.Squid.class, "tentacleSpeed");
    public static final ModernField1122 SQUID_ROTATE_SPEED = new ModernField1122(net.minecraft.world.entity.animal.Squid.class, "rotateSpeed");

    private static net.minecraft.network.syncher.EntityDataAccessor<Integer> pigBoostTotal;

    /** How long the boost of a pig lasts: a synced value of the entity, so the clients of the players around hear of it. */
    public static void setPigBoostTotal(net.minecraft.world.entity.animal.Pig pig, int ticks) {
        if (pigBoostTotal == null) {
            pigBoostTotal = net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(net.minecraft.world.entity.animal.Pig.class, null, "DATA_BOOST_TIME");
        }
        pig.getEntityData().set(pigBoostTotal, ticks);
    }
}
