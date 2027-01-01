package legacyconnector.v1_12_2.net.minecraft.world;

import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;

/**
 * Places an entity arriving in a world: at the nearest nether portal, or at a new one. Mods' subclasses place it their own way.
 */
public class Teleporter implements legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter {
    protected final WorldServer world;
    protected final Random random;
    /** Portals found recently, by packed chunk-column position (mods' teleporters cache their own portals here). */
    protected final it.unimi.dsi.fastutil.longs.Long2ObjectMap<PortalPosition> destinationCoordinateCache = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>(4096);

    public Teleporter(WorldServer worldIn) {
        this.world = worldIn;
        // made inside WorldServer's constructor: asking the provider here would make a mod's one for a world nobody can look up yet
        this.random = new Random(worldIn.mcc$levelSeed());
    }

    public void placeInPortal(Entity entityIn, float rotationYaw) {
        if (world != null && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel end && end.dimension() == net.minecraft.world.level.Level.END) {
            // no portal search in the End: its platform is built under who has just arrived at the entrance
            var place = world.getSpawnCoordinate();
            if (place != null && entityIn != null && entityIn.mcc$modern() != null) {
                org.kylebeep.legacyconnector.core.LegacyTravel.onEndPlatform(end, entityIn.mcc$modern(), place.mcc$modern());
            }
            return;
        }
        if (!placeInExistingPortal(entityIn, rotationYaw)) {
            makePortal(entityIn);
            placeInExistingPortal(entityIn, rotationYaw);
        }
    }

    private net.minecraft.server.level.ServerLevel mcc$level() {
        return world != null && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel level ? level : null;
    }

    private static long mcc$key(Entity entity) {
        return ChunkPos.asLong(net.minecraft.util.Mth.floor(Entity.mcc$get$posX(entity)), net.minecraft.util.Mth.floor(Entity.mcc$get$posZ(entity)));
    }

    private void mcc$remember(long key, net.minecraft.core.BlockPos portal) {
        destinationCoordinateCache.put(key, new PortalPosition(BlockPos.mcc$of(portal), world.getTotalWorldTime()));
    }

    /**
     * Puts the entity into the nearest nether portal within 128 blocks, at the part of it where it entered the other one, its motion and view turned with
     * the portal; false when there is none.
     */
    public boolean placeInExistingPortal(Entity entityIn, float rotationYaw) {
        var level = mcc$level();
        if (level == null || entityIn == null) return false;
        long key = mcc$key(entityIn);
        BlockPos portal;
        if (destinationCoordinateCache.containsKey(key)) {
            PortalPosition known = destinationCoordinateCache.get(key);
            known.lastUpdateTime = world.getTotalWorldTime();
            portal = known;
        } else {
            var from = new BlockPos(entityIn).mcc$modern();
            var found = org.kylebeep.legacyconnector.core.LegacyPortals.nearest(level, from, p -> p.distSqr(from));
            if (found == null) return false;
            mcc$remember(key, found);
            portal = BlockPos.mcc$of(found);
        }
        double x = portal.getX() + 0.5D, z = portal.getZ() + 0.5D;
        var pattern = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PORTAL.createPatternHelper(world, portal);
        EnumFacing out = pattern.getForwards();
        // an entity that a mod sent without a portal has entered none (the old game failed on that): through the middle, straight on, its feet on the ground
        EnumFacing in = entityIn.getTeleportDirection() == null ? out.getOpposite() : entityIn.getTeleportDirection();
        var entered = entityIn.getLastPortalVec() == null ? new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(0.5D, 1.0D, 0.0D) : entityIn.getLastPortalVec();
        boolean alongZ = out.getAxis() == EnumFacing.Axis.X;
        double side = alongZ ? pattern.getFrontTopLeft().getZ() : pattern.getFrontTopLeft().getX();
        double y = pattern.getFrontTopLeft().getY() + 1 - entered.y * pattern.getHeight();
        if (out.rotateY().getAxisDirection() == EnumFacing.AxisDirection.NEGATIVE) ++side;
        side += (1.0D - entered.x) * pattern.getWidth() * out.rotateY().getAxisDirection().getOffset();
        if (alongZ) z = side;
        else x = side;
        float xx = 0.0F, zz = 0.0F, xz = 0.0F, zx = 0.0F;
        if (out.getOpposite() == in) {
            xx = 1.0F;
            zz = 1.0F;
        } else if (out.getOpposite() == in.getOpposite()) {
            xx = -1.0F;
            zz = -1.0F;
        } else if (out.getOpposite() == in.rotateY()) {
            xz = 1.0F;
            zx = -1.0F;
        } else {
            xz = -1.0F;
            zx = 1.0F;
        }
        double mx = Entity.mcc$get$motionX(entityIn), mz = Entity.mcc$get$motionZ(entityIn);
        Entity.mcc$set$motionX(entityIn, mx * xx + mz * zx);
        Entity.mcc$set$motionZ(entityIn, mx * xz + mz * zz);
        float yaw = rotationYaw - in.getOpposite().getHorizontalIndex() * 90 + out.getHorizontalIndex() * 90;
        Entity.mcc$set$rotationYaw(entityIn, yaw);
        float pitch = Entity.mcc$get$rotationPitch(entityIn);
        if (entityIn instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.mcc$get$connection(player).setPlayerLocation(x, y, z, yaw, pitch);
        } else {
            entityIn.setLocationAndAngles(x, y, z, yaw, pitch);
        }
        return true;
    }

    /** Builds a nether portal within 16 blocks of the entity, one side or the other by chance. */
    public boolean makePortal(Entity entityIn) {
        var level = mcc$level();
        if (level == null || entityIn == null) return false;
        var from = new BlockPos(entityIn).mcc$modern();
        var made = org.kylebeep.legacyconnector.core.LegacyPortals.build(level, from,
                random.nextInt(4) % 2 == 0 ? net.minecraft.core.Direction.Axis.Z : net.minecraft.core.Direction.Axis.X, p -> p.distSqr(from));
        if (made != null) mcc$remember(mcc$key(entityIn), made);
        return true;
    }

    /** Every 100 ticks forgets cached portals not used in the last 300 ticks. */
    public void removeStalePortalLocations(long worldTime) {
        if (worldTime % 100L != 0L) return;
        long oldest = worldTime - 300L;
        destinationCoordinateCache.values().removeIf(p -> p == null || p.lastUpdateTime < oldest);
    }

    /** A cached portal position and when it was last used. */
    public class PortalPosition extends legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos {
        public long lastUpdateTime;

        public PortalPosition(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, long lastUpdate) {
            super(pos.getX(), pos.getY(), pos.getZ());
            this.lastUpdateTime = lastUpdate;
        }
    }

    /**
     * Loads the chunk a traveller stands in once a teleporter has placed it: all 1.12.2 loaded itself ({@code preparePlayer} for a player, {@code spawnEntity}
     * for another entity). Before the teleporter ran it loaded nothing, the teleporter's own reads did ({@link #mcc$place}).
     */
    public static void mcc$loadDestination(net.minecraft.world.level.Level level, double x, double z) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl) || !sl.getServer().isSameThread()) return;
        try {
            sl.getChunk(net.minecraft.util.Mth.floor(x) >> 4, net.minecraft.util.Mth.floor(z) >> 4);
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").debug("Could not load the destination chunk of a teleport", e);
        }
    }

    /**
     * Lets a teleporter place an arrived traveller: what it reads around the arrival is loaded, as far as 1.12's portal search looked (128 blocks), and only
     * that. A 5x5 load ahead of it made the player wait for land the teleporter never looked at, or looked at after moving the arrival elsewhere.
     */
    public static void mcc$place(legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter, World world, Entity entity, float yaw) {
        org.kylebeep.legacyconnector.core.worldgen.LegacySearches.action(org.kylebeep.legacyconnector.core.worldgen.LegacySearches.Action.ARRIVAL,
                () -> teleporter.placeEntity(world, entity, yaw));
        var placed = entity == null ? null : entity.mcc$modern();
        if (placed != null) mcc$loadDestination(placed.level(), placed.getX(), placed.getZ());
    }

    /** Forge's ITeleporter hook: a portal is built for a player only, anything else goes to one that is there. */
    @Override
    public void placeEntity(World world, Entity entity, float yaw) {
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP) placeInPortal(entity, yaw);
        else placeInExistingPortal(entity, yaw);
    }

    @Override
    public boolean isVanilla() {
        return getClass() == Teleporter.class;
    }
}
