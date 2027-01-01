package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Mekanism 10.4's {@code Coord4D} (1.20.1): a block's place and its dimension. 10.7 uses the game's {@link GlobalPos}. */
public class Coord4D {
    private final int x;
    private final int y;
    private final int z;
    public final ResourceKey<Level> dimension;
    private final int cachedHashCode;

    public Coord4D(Entity entity) {
        this(entity.blockPosition(), entity.level());
    }

    public Coord4D(double x, double y, double z, ResourceKey<Level> dimension) {
        this.x = Mth.floor(x);
        this.y = Mth.floor(y);
        this.z = Mth.floor(z);
        this.dimension = dimension;
        int code = 31 + this.x;
        code = 31 * code + this.y;
        code = 31 * code + this.z;
        this.cachedHashCode = 31 * code + this.dimension.hashCode();
    }

    public Coord4D(Vec3i pos, Level level) {
        this(pos, level.dimension());
    }

    public Coord4D(Vec3i pos, ResourceKey<Level> dimension) {
        this(pos.getX(), pos.getY(), pos.getZ(), dimension);
    }

    public Coord4D(BlockEntity blockEntity) {
        this(blockEntity.getBlockPos(), Objects.requireNonNull(blockEntity.getLevel(), "Block entity has no level."));
    }

    public static Coord4D read(CompoundTag tag) {
        return new Coord4D(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"), key(ResourceLocation.parse(tag.getString("dimension"))));
    }

    public static Coord4D read(FriendlyByteBuf buffer) {
        return new Coord4D(buffer.readBlockPos(), key(buffer.readResourceLocation()));
    }

    private static ResourceKey<Level> key(ResourceLocation dimension) {
        return ResourceKey.create(Registries.DIMENSION, dimension);
    }

    static Coord4D of(GlobalPos pos) {
        return new Coord4D(pos.pos(), pos.dimension());
    }

    GlobalPos global() {
        return GlobalPos.of(dimension, getPos());
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public BlockPos getPos() {
        return new BlockPos(x, y, z);
    }

    public CompoundTag write(CompoundTag tag) {
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        tag.putString("dimension", dimension.location().toString());
        return tag;
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeBlockPos(getPos());
        buffer.writeResourceLocation(dimension.location());
    }

    public Coord4D translate(int x, int y, int z) {
        return new Coord4D(this.x + x, this.y + y, this.z + z, dimension);
    }

    public Coord4D offset(Direction side) {
        return offset(side, 1);
    }

    public Coord4D offset(Direction side, int amount) {
        if (side == null || amount == 0) return this;
        return new Coord4D(x + side.getStepX() * amount, y + side.getStepY() * amount, z + side.getStepZ() * amount, dimension);
    }

    public double distanceTo(Coord4D other) {
        return Math.sqrt(distanceToSquared(other));
    }

    public double distanceToSquared(Coord4D other) {
        int subX = x - other.x;
        int subY = y - other.y;
        int subZ = z - other.z;
        return subX * subX + subY * subY + subZ * subZ;
    }

    @Override
    public String toString() {
        return "[Coord4D: " + x + ", " + y + ", " + z + ", dim=" + dimension.location() + "]";
    }

    @Override
    public boolean equals(Object obj) {
        return obj == this || obj instanceof Coord4D other && other.x == x && other.y == y && other.z == z && other.dimension == dimension;
    }

    @Override
    public int hashCode() {
        return cachedHashCode;
    }
}
