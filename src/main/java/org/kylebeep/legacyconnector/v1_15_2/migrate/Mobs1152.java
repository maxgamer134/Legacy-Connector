package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;

/**
 * Entities of Minecraft 1.15.2 on 1.21.1 ({@code forward/1.15.2/mc-calls.tsv}). 1.15 built an entity's attribute map while the entity was constructed:
 * {@code LivingEntity}'s constructor called the overridable {@code registerAttributes()}, where a mod registered its attributes
 * ({@code getAttributes().registerAttribute(ATTACK_DAMAGE)}) and set base values. 1.16 moved the attributes into a per-type supplier made before any
 * entity exists; an attribute the supplier lacks has no instance.
 */
public final class Mobs1152 {
    private Mobs1152() {}

    /**
     * {@code attributeMap.registerAttribute(attribute)}: 1.21.1 maps hold exactly the attributes of the type's supplier; one it lacks is added to this map.
     */
    public static AttributeInstance registerAttribute(AttributeMap map, Attribute attribute) {
        return OwnAttributes1152.register(map, attribute);
    }

    private static final java.util.Set<Object> REGISTERED = java.util.Collections.newSetFromMap(java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>()));

    /**
     * True the first time it is asked for an entity: the loader ({@code Attributes1152Pass}) calls a 1.15 entity's {@code registerAttributes()} at the end
     * of its constructors when this answers true, so the innermost constructor runs it once, as 1.15's {@code LivingEntity} constructor did.
     */
    public static boolean attributesOnce(Object entity) {
        return REGISTERED.add(entity);
    }

    /** {@code super.registerAttributes()}: the game class's attributes come from the type's supplier now; nothing to register. */
    public static void registerAttributes(Object entity) {}

    /** The level a 1.15 {@code IWorld} parameter stands for, as 1.16's {@code finalizeSpawn} takes it (every server level and region is one). */
    public static net.minecraft.world.level.ServerLevelAccessor serverAccessor(net.minecraft.world.level.LevelAccessor level) {
        return (net.minecraft.world.level.ServerLevelAccessor) level;
    }

    /** The server level of an entity, for calls that gained one in 1.16 (null on a client). */
    public static net.minecraft.server.level.ServerLevel serverLevel(net.minecraft.world.entity.Entity entity) {
        return entity.level() instanceof net.minecraft.server.level.ServerLevel s ? s : null;
    }

    /** 1.15's {@code entity.killed(victim)} on another entity. */
    public static void killed(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.LivingEntity victim) {
        net.minecraft.server.level.ServerLevel level = serverLevel(entity);
        if (level != null) entity.killedEntity(level, victim);
    }

    /** {@code super.killed(victim)}: 1.15's own did nothing for a mob. */
    public static void killedSuper(Object entity, net.minecraft.world.entity.LivingEntity victim) {}

    /** Bridge result: a 1.15 {@code getCollideBox()} (the box others collide with, null for none) as 1.16's {@code canBeCollidedWith()}. */
    public static boolean hasBox(net.minecraft.world.phys.AABB box) {
        return box != null;
    }

    /** 1.15's {@code throwable.getOwner()} answered a living entity (1.16: any entity). */
    public static net.minecraft.world.entity.LivingEntity livingOwner(net.minecraft.world.entity.projectile.Projectile projectile) {
        return projectile.getOwner() instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
    }

    public static void setOwner(net.minecraft.world.entity.projectile.Projectile projectile, net.minecraft.world.entity.LivingEntity owner) {
        Misc1152.writeOwner(projectile, owner);
    }

    // ------------------------------------------------------------------ the position a client last got from the server: three packed longs in 1.15

    public static long packedX(net.minecraft.world.entity.Entity entity) {
        return Math.round(entity.getPositionCodec().decode(0L, 0L, 0L).x * 4096.0);
    }

    public static long packedY(net.minecraft.world.entity.Entity entity) {
        return Math.round(entity.getPositionCodec().decode(0L, 0L, 0L).y * 4096.0);
    }

    public static long packedZ(net.minecraft.world.entity.Entity entity) {
        return Math.round(entity.getPositionCodec().decode(0L, 0L, 0L).z * 4096.0);
    }

    /** 1.15's {@code tamable.sitGoal} field: the goal a mod's {@code registerGoals} stored there and its other code reads back (1.16 dropped the field). */
    private static final java.util.concurrent.ConcurrentMap<Object, LegacySitGoal1152> SIT_GOALS = new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();

    public static LegacySitGoal1152 sitGoal(net.minecraft.world.entity.TamableAnimal mob) {
        return SIT_GOALS.get(mob);
    }

    public static void setSitGoal(net.minecraft.world.entity.TamableAnimal mob, LegacySitGoal1152 goal) {
        if (goal == null) SIT_GOALS.remove(mob);
        else SIT_GOALS.put(mob, goal);
    }

    /** Forge 31's {@code EntityClassification.create(name, key, max, friendly, persistent)}: 1.16 added the despawn distance, 128 for every 1.15 one. */
    public static net.minecraft.world.entity.MobCategory createMobCategory(String name, String key, int max, boolean friendly, boolean persistent) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.createMobCategory(name, key, max, friendly, persistent, 128);
    }

    public static boolean checkMonsterSpawnRules(net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.monster.Monster> type,
            net.minecraft.world.level.LevelAccessor level, net.minecraft.world.entity.EntitySpawnReason reason, net.minecraft.core.BlockPos pos, java.util.Random random) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.MonsterLight1171.checkMonsterSpawnRules(type, serverAccessor(level), reason, pos, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }

    public static boolean isDarkEnoughToSpawn(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, java.util.Random random) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.MonsterLight1171.isDarkEnoughToSpawn(serverAccessor(level), pos, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }

    public static <T extends net.minecraft.world.entity.Entity> boolean checkSpawnRules(net.minecraft.world.entity.EntityType<T> type,
            net.minecraft.world.level.LevelAccessor level, net.minecraft.world.entity.EntitySpawnReason reason, net.minecraft.core.BlockPos pos, java.util.Random random) {
        return net.minecraft.world.entity.SpawnPlacements.checkSpawnRules(type, serverAccessor(level), reason, pos, source(random));
    }

    private static net.minecraft.util.RandomSource source(java.util.Random random) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random);
    }

    /** 1.15's {@code entity.collision}: a collision on any axis in the last move. */
    public static boolean collision(net.minecraft.world.entity.Entity entity) {
        return entity.horizontalCollision || entity.verticalCollision;
    }

    /** 1.15's {@code entity.isUnderLiquid(tag, checkChunk)}: the eyes are in that fluid. */
    public static boolean isUnderLiquid(net.minecraft.world.entity.Entity entity,
            org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171<net.minecraft.world.level.material.Fluid> tag, boolean checkChunk) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.isEyeInFluid(entity, tag);
    }

    /** 1.15's {@code path.currentPos()}: the corner of the node the mob walks to. */
    public static net.minecraft.world.phys.Vec3 currentPos(net.minecraft.world.level.pathfinder.Path path) {
        return net.minecraft.world.phys.Vec3.atLowerCornerOf(path.getNextNodePos());
    }

    /** 1.15's {@code inventory.hurtArmor(damage)}: a quarter of the damage, at least one, to each worn armor piece. */
    public static void hurtArmor(net.minecraft.world.entity.player.Inventory inventory, float damage) {
        if (damage <= 0) return;
        int wear = Math.max(1, (int) (damage / 4));
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.getType() != net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            net.minecraft.world.item.ItemStack stack = inventory.player.getItemBySlot(slot);
            if (stack.getItem() instanceof net.minecraft.world.item.ArmorItem) stack.hurtAndBreak(wear, inventory.player, slot);
        }
    }

    /** 1.15's {@code Player.checkBedValidRespawnPosition(level, pos, forced)}: where a player stands up beside the bed, or on a forced spawn point. */
    public static java.util.Optional<net.minecraft.world.phys.Vec3> bedRespawnPosition(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos,
                                                                                         boolean forced) {
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
            return net.minecraft.world.level.block.BedBlock.findStandUpPosition(net.minecraft.world.entity.EntityType.PLAYER, level, pos,
                    state.getValue(net.minecraft.world.level.block.BedBlock.FACING), 0.0F);
        }
        if (!forced) return java.util.Optional.empty();
        boolean free = state.getBlock().isPossibleToRespawnInThis(state)
                && level.getBlockState(pos.above()).getBlock().isPossibleToRespawnInThis(level.getBlockState(pos.above()));
        return free ? java.util.Optional.of(new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5)) : java.util.Optional.empty();
    }

    /** 1.15's test for a free block to spawn in asked for no entity type; the type only decides which blocks hurt it (a zombie: the common ones). */
    public static boolean isValidEmptySpawnBlock(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.material.FluidState fluid) {
        return net.minecraft.world.level.NaturalSpawner.isValidEmptySpawnBlock(level, pos, state, fluid, net.minecraft.world.entity.EntityType.ZOMBIE);
    }

    /** 1.15's {@code generator.getMobsAt(category, pos)}: the generator knew its level then; here the level that runs this generator is looked up. */
    public static java.util.List<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> getMobsAt(net.minecraft.world.level.chunk.ChunkGenerator generator,
            net.minecraft.world.entity.MobCategory category, net.minecraft.core.BlockPos pos) {
        if (generator instanceof org.kylebeep.legacyconnector.v1_15_2.world.LegacyChunkGenerator1152 own) return own.getMobsAt(category, pos);
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                if (level.getChunkSource().getGenerator() == generator) {
                    return generator.getMobsAt(level.getBiome(pos), level.structureManager(), category, pos).unwrap();
                }
            }
        }
        return java.util.List.of();
    }

    /** An entity class that overrides 1.15's {@code getCollideAgainstBox(other)}: the box of {@code other} this entity cannot move through, or null. */
    public interface CollideAgainst {
        net.minecraft.world.phys.AABB getCollideAgainstBox(net.minecraft.world.entity.Entity other);
    }

    /**
     * 1.16's {@code canCollideWith(other)} of such a class. 1.15 stopped a moving entity at the box the other showed to everyone and at the box the moving
     * entity saw in the other; 1.21.1 asks this one method, so both count.
     */
    public static boolean canCollideWith(Object self, net.minecraft.world.entity.Entity other) {
        if (((net.minecraft.world.entity.Entity) self).isPassengerOfSameVehicle(other)) return false;
        return other.canBeCollidedWith() || ((CollideAgainst) self).getCollideAgainstBox(other) != null;
    }

    /** {@code entity.getCollideAgainstBox(other)}: the entity's own answer, else Minecraft's. */
    public static net.minecraft.world.phys.AABB collideAgainstBox(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Entity other) {
        return entity instanceof CollideAgainst own ? own.getCollideAgainstBox(other) : superCollideAgainstBox(entity, other);
    }

    /** {@code super.getCollideAgainstBox(other)}: boats and minecarts stop at what can be pushed, no other entity did. */
    public static net.minecraft.world.phys.AABB superCollideAgainstBox(Object self, net.minecraft.world.entity.Entity other) {
        boolean vehicle = self instanceof net.minecraft.world.entity.vehicle.boat.Boat || self instanceof net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
        return vehicle && other.isPushable() ? other.getBoundingBox() : null;
    }

    public static void setPackedX(net.minecraft.world.entity.Entity entity, long packed) {
        net.minecraft.world.phys.Vec3 last = entity.getPositionCodec().decode(0L, 0L, 0L);
        entity.syncPacketPositionCodec(packed / 4096.0, last.y, last.z);
    }

    public static void setPackedY(net.minecraft.world.entity.Entity entity, long packed) {
        net.minecraft.world.phys.Vec3 last = entity.getPositionCodec().decode(0L, 0L, 0L);
        entity.syncPacketPositionCodec(last.x, packed / 4096.0, last.z);
    }

    public static void setPackedZ(net.minecraft.world.entity.Entity entity, long packed) {
        net.minecraft.world.phys.Vec3 last = entity.getPositionCodec().decode(0L, 0L, 0L);
        entity.syncPacketPositionCodec(last.x, last.y, packed / 4096.0);
    }
}
