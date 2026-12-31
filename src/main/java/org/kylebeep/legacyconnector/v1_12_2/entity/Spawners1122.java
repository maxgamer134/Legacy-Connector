package org.kylebeep.legacyconnector.v1_12_2.entity;

import com.mojang.datafixers.util.Either;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** The 1.12.2 spawner logic behind a spawner of today, for the spawn events: the very object the mod gets from the tile entity or the minecart. */
public final class Spawners1122 {
    private Spawners1122() {}

    /** Null only for null. A mod's own logic answers itself; a spawner that names no owner gets a logic of its settings without a place. */
    public static MobSpawnerBaseLogic logic(BaseSpawner spawner) {
        if (spawner == null) return null;
        if (spawner instanceof MobSpawnerBaseLogic.Own own) return own.logic();
        MobSpawnerBaseLogic known = ofOwner(spawner.getOwner());
        return known != null ? known : new Ownerless(spawner);
    }

    /** The logic of the block entity or entity that spawns; null for none, and for one that is no spawner of 1.12.2 (a trial spawner). */
    public static MobSpawnerBaseLogic ofOwner(Either<BlockEntity, Entity> owner) {
        return owner == null ? null : owner.map(Spawners1122::ofTile, Spawners1122::ofEntity);
    }

    private static MobSpawnerBaseLogic ofTile(BlockEntity tile) {
        var world = tile.getLevel() == null ? null : WorldBridge1122.wrap(tile.getLevel());
        return TileViews1122.view(world, tile) instanceof TileEntityMobSpawner view ? view.getSpawnerBaseLogic() : null;
    }

    private static MobSpawnerBaseLogic ofEntity(Entity entity) {
        return EntityBridge1122.wrap(entity) instanceof EntityMinecartMobSpawner cart ? cart.mcc$logic() : null;
    }

    private static final class Ownerless extends MobSpawnerBaseLogic {
        Ownerless(BaseSpawner spawner) {
            super(spawner);
        }

        @Override
        public void broadcastEvent(int id) {}

        @Override
        public World getSpawnerWorld() {
            return null;
        }

        @Override
        public BlockPos getSpawnerPosition() {
            return null;
        }
    }
}
