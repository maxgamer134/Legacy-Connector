package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import legacyconnector.v1_20_1.net.minecraftforge.common.PlantType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Level1165;

/** Position, level and data members of 1.14 and 1.15 that 1.16 removed (forward/1.15.2/mc-calls.tsv, batch 21); both sides. */
public final class LevelMembers1152 {
    private LevelMembers1152() {}

    /** {@code BlockPos.deserialize(dynamic)}: missing or broken numbers read as zero. */
    public static BlockPos blockPos(Dynamic<?> dynamic) {
        int[] xyz = dynamic.asIntStreamOpt().result().map(s -> s.limit(3).toArray()).orElse(new int[0]);
        return new BlockPos(xyz.length > 0 ? xyz[0] : 0, xyz.length > 1 ? xyz[1] : 0, xyz.length > 2 ? xyz[2] : 0);
    }

    /** {@code pos.serialize(ops)}: a list of three numbers, the form its codec writes now. */
    public static Object serialize(BlockPos pos, DynamicOps<?> ops) {
        return BlockPos.CODEC.encodeStart(ops, pos).getOrThrow();
    }

    /** {@code GlobalPos.of(dynamic)}. */
    public static GlobalPos globalPos(Dynamic<?> dynamic) {
        return GlobalPos.CODEC.parse(dynamic).result().orElseThrow(() -> new IllegalArgumentException("Could not parse GlobalPos"));
    }

    /** {@code globalPos.serialize(ops)}: the dimension's name and the position, the form its codec writes now. */
    public static Object serialize(GlobalPos pos, DynamicOps<?> ops) {
        return GlobalPos.CODEC.encodeStart(ops, pos).getOrThrow();
    }

    /** {@code blockEntity.distanceToSqr(x, y, z)}: from the middle of its block. */
    public static double distanceToSqr(BlockEntity entity, double x, double y, double z) {
        return entity.getBlockPos().distToCenterSqr(x, y, z);
    }

    /** {@code level.getCollisions(entity, box, except)}: 1.16 took a filter instead of the entities to leave out. A region being generated has no entities. */
    public static Stream<VoxelShape> collisions(CollisionGetter level, Entity entity, AABB box, Set<Entity> except) {
        if (level instanceof Level l) return Level1165.collisions(l, entity, box, e -> !except.contains(e));
        return StreamSupport.stream(level.getCollisions(entity, box).spliterator(), false);
    }

    /** {@code level.getNearestPlayerIgnoreY(x, z, radius)}: a negative radius has no limit; spectators do not count. */
    public static Player nearestPlayerIgnoreY(EntityGetter level, double x, double z, double radius) {
        Player nearest = null;
        double best = -1;
        for (Player player : level.players()) {
            if (!EntitySelector.NO_SPECTATORS.test(player)) continue;
            double distance = player.distanceToSqr(x, player.getY(), z);
            if ((radius < 0 || distance < radius * radius) && (best < 0 || distance < best)) {
                best = distance;
                nearest = player;
            }
        }
        return nearest;
    }

    public static int clearWeatherTime(LevelData data) {
        return data instanceof ServerLevelData server ? server.getClearWeatherTime() : 0;
    }

    /** {@code tag.removeUUID(key)}: 1.15 wrote two longs, the game writes one list of numbers since 1.16. */
    public static void removeUuid(CompoundTag tag, String key) {
        if (org.kylebeep.legacyconnector.core.OldNbt.hasUuid(tag, key)) tag.remove(key);   // another value under the key itself is not the id
        tag.remove(key + "Most");
        tag.remove(key + "Least");
    }

    /** {@code plantType.name()} of the enum it was: {@code Plains}, {@code Crop}; a mod's own type has the name it was made with. */
    public static String plantName(PlantType type) {
        String name = type.getName();
        for (PlantType own : Misc1152.plantTypes()) if (own == type) return Character.toUpperCase(name.charAt(0)) + name.substring(1);
        return name;
    }
}
