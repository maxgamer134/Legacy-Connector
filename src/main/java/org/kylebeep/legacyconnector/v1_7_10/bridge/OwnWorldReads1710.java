package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;

/**
 * What 1.7.10's {@code World} answers from its blocks and chunks, for a world a mod made itself ({@link OwnWorlds1710}): light, heights, lines through the
 * blocks, the boxes an entity meets. Each asks the world's own methods, which the mod's class may answer. No light spreads there: a place has the light a mod
 * wrote, else open sky and no lamp; so under a roof the sky light stays 15 where 1.7.10 had less.
 */
public final class OwnWorldReads1710 {
    private OwnWorldReads1710() {}

    private static boolean pastTheEdge(int x, int z) {
        return x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000;
    }

    private static boolean there(World world, int x, int z) {
        return world.getChunkProvider().chunkExists(x >> 4, z >> 4);
    }

    private static Chunk chunk(World world, int x, int z) {
        return world.getChunkFromChunkCoords(x >> 4, z >> 4);
    }

    private static boolean noSky(World world) {
        var provider = World.mcc$get$provider(world);
        return provider != null && provider.hasNoSky;
    }

    /** {@code getSavedLightValue}: the chunk's, the kind's own where there is no chunk. */
    public static int saved(World world, EnumSkyBlock type, int x, int y, int z) {
        if (pastTheEdge(x, z) || !there(world, x, z)) return type.defaultLightValue;
        return chunk(world, x, z).getSavedLightValue(type, x & 15, Math.max(0, Math.min(255, y)), z & 15);
    }

    /** {@code getSkyBlockTypeBrightness}: a slab, stairs or farmland has the brightest light above and beside it. */
    public static int brightness(World world, EnumSkyBlock type, int x, int y, int z) {
        if (type == EnumSkyBlock.Sky && noSky(world)) return 0;
        if (y < 0) y = 0;
        if (y >= 256 || pastTheEdge(x, z) || !there(world, x, z)) return type.defaultLightValue;
        if (!world.getBlock(x, y, z).getUseNeighborBrightness()) return chunk(world, x, z).getSavedLightValue(type, x & 15, y, z & 15);
        int best = Math.max(world.getSavedLightValue(type, x, y + 1, z), world.getSavedLightValue(type, x + 1, y, z));
        best = Math.max(best, Math.max(world.getSavedLightValue(type, x - 1, y, z), world.getSavedLightValue(type, x, y, z + 1)));
        return Math.max(best, world.getSavedLightValue(type, x, y, z - 1));
    }

    /** {@code getBlockLightValue_do}. */
    public static int light(World world, int x, int y, int z, boolean useNeighbours) {
        if (pastTheEdge(x, z)) return 15;
        if (useNeighbours && world.getBlock(x, y, z).getUseNeighborBrightness()) {
            int best = Math.max(world.getBlockLightValue_do(x, y + 1, z, false), world.getBlockLightValue_do(x + 1, y, z, false));
            best = Math.max(best, Math.max(world.getBlockLightValue_do(x - 1, y, z, false), world.getBlockLightValue_do(x, y, z + 1, false)));
            return Math.max(best, world.getBlockLightValue_do(x, y, z - 1, false));
        }
        return y < 0 ? 0 : inChunk(world, x, y, z, World.mcc$get$skylightSubtracted(world));
    }

    /** {@code getFullBlockLightValue}. */
    public static int fullLight(World world, int x, int y, int z) {
        return y < 0 ? 0 : inChunk(world, x, y, z, 0);
    }

    private static int inChunk(World world, int x, int y, int z, int subtracted) {
        return chunk(world, x, z).getBlockLightValue(x & 15, Math.min(255, y), z & 15, subtracted);
    }

    public static float brightness(World world, int x, int y, int z) {
        return World.mcc$get$provider(world).lightBrightnessTable[world.getBlockLightValue(x, y, z)];
    }

    /** {@code getLightBrightnessForSkyBlocks}. */
    public static int packed(World world, int x, int y, int z, int min) {
        int sky = world.getSkyBlockTypeBrightness(EnumSkyBlock.Sky, x, y, z);
        int block = Math.max(min, world.getSkyBlockTypeBrightness(EnumSkyBlock.Block, x, y, z));
        return sky << 20 | block << 4;
    }

    public static void setLight(World world, EnumSkyBlock type, int x, int y, int z, int value) {
        if (pastTheEdge(x, z) || y < 0 || y >= 256 || !there(world, x, z)) return;
        chunk(world, x, z).setLightValue(type, x & 15, y, z & 15, value);
        world.mcc$tell(l -> l.markBlockForRenderUpdate(x, y, z));
    }

    /** {@code getHeightValue}. */
    public static int height(World world, int x, int z) {
        if (pastTheEdge(x, z)) return 64;
        return there(world, x, z) ? chunk(world, x, z).getHeightValue(x & 15, z & 15) : 0;
    }

    /** {@code getChunkHeightMapMinimum}. */
    public static int lowestHeight(World world, int x, int z) {
        if (pastTheEdge(x, z)) return 64;
        return there(world, x, z) ? Chunk.mcc$get$heightMapMinimum(chunk(world, x, z)) : 0;
    }

    public static boolean seesSky(World world, int x, int y, int z) {
        return chunk(world, x, z).canBlockSeeTheSky(x & 15, y, z & 15);
    }

    public static int rainHeight(World world, int x, int z) {
        return chunk(world, x, z).getPrecipitationHeight(x & 15, z & 15);
    }

    /** {@code getTopSolidOrLiquidBlock}: above the first block from the top that blocks movement and is no leaves or foliage, -1 without one. */
    public static int ground(World world, int x, int z) {
        Chunk chunk = chunk(world, x, z);
        for (int y = chunk.getTopFilledSegment() + 15; y > 0; y--) {
            Block block = chunk.getBlock(x & 15, y, z & 15);
            if (block == null) continue;
            var material = block.getMaterial();
            if (material.blocksMovement() && material != legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves && !block.isFoliage(world, x, y, z)) return y + 1;
        }
        return -1;
    }

    /** {@code func_147480_a}. */
    public static boolean breakBlock(World world, int x, int y, int z, boolean drop) {
        Block block = world.getBlock(x, y, z);
        if (block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) return false;
        int meta = world.getBlockMetadata(x, y, z);
        world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) + (meta << 12));
        if (drop) block.dropBlockAsItem(world, x, y, z, meta, 0);
        return world.setBlock(x, y, z, Blocks.air, 0, 3);
    }

    /** {@code func_147461_a}: the boxes of the blocks the box meets; past the edge of the world everything is stone. */
    public static List<AxisAlignedBB> boxes(World world, Entity entity, AxisAlignedBB box) {
        List<AxisAlignedBB> out = new ArrayList<>();
        int x2 = MathHelper.floor_double(box.maxX + 1.0D), y2 = MathHelper.floor_double(box.maxY + 1.0D), z2 = MathHelper.floor_double(box.maxZ + 1.0D);
        for (int x = MathHelper.floor_double(box.minX); x < x2; x++) {
            for (int z = MathHelper.floor_double(box.minZ); z < z2; z++) {
                if (!world.blockExists(x, 64, z)) continue;
                for (int y = MathHelper.floor_double(box.minY) - 1; y < y2; y++) {
                    Block block = pastTheEdge(x, z) ? Blocks.stone : world.getBlock(x, y, z);
                    block.addCollisionBoxesToList(world, x, y, z, box, out, entity);
                }
            }
        }
        return out;
    }

    /** {@code getClosestPlayer} among the players the world says it has. */
    public static EntityPlayer closestPlayer(World world, double x, double y, double z, double distance) {
        EntityPlayer best = null;
        double nearest = -1.0D;
        for (Object o : World.mcc$get$playerEntities(world)) {
            EntityPlayer player = (EntityPlayer) o;
            double away = player.getDistanceSq(x, y, z);
            if ((distance < 0.0D || away < distance * distance) && (nearest == -1.0D || away < nearest)) {
                nearest = away;
                best = player;
            }
        }
        return best;
    }

    /** The tile entities' part of {@code updateEntities}. One placed meanwhile has its first tick in the next round, as in 1.7.10. */
    public static void tickTiles(World world) {
        List<?> listed = World.mcc$get$loadedTileEntityList(world);
        for (Object o : listed.toArray()) {
            TileEntity tile = (TileEntity) o;
            if (!tile.isInvalid() && tile.hasWorldObj() && world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)) tile.updateEntity();
            if (!tile.isInvalid()) continue;
            listed.remove(tile);
            if (there(world, tile.xCoord, tile.zCoord)) chunk(world, tile.xCoord, tile.zCoord).removeInvalidTileEntity(tile.xCoord & 15, tile.yCoord, tile.zCoord & 15);
        }
    }

    /** {@code func_147447_a}: the line is walked cell by cell, and {@code start} moves along, as in 1.7.10. */
    public static MovingObjectPosition trace(World world, Vec3 start, Vec3 end, boolean stopOnLiquid, boolean ignoreNoBoundingBox, boolean returnLastUncollidable) {
        if (nan(start) || nan(end)) return null;
        int toX = MathHelper.floor_double(end.xCoord), toY = MathHelper.floor_double(end.yCoord), toZ = MathHelper.floor_double(end.zCoord);
        int x = MathHelper.floor_double(start.xCoord), y = MathHelper.floor_double(start.yCoord), z = MathHelper.floor_double(start.zCoord);
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if ((!ignoreNoBoundingBox || block.getCollisionBoundingBoxFromPool(world, x, y, z) != null) && block.canCollideCheck(meta, stopOnLiquid)) {
            var hit = block.collisionRayTrace(world, x, y, z, start, end);
            if (hit != null) return hit;
        }
        MovingObjectPosition last = null;
        for (int steps = 200; steps >= 0; steps--) {
            if (nan(start)) return null;
            if (x == toX && y == toY && z == toZ) return returnLastUncollidable ? last : null;
            // the face of this cell the line leaves through
            double faceX = toX > x ? x + 1.0D : x, faceY = toY > y ? y + 1.0D : y, faceZ = toZ > z ? z + 1.0D : z;
            double dx = end.xCoord - start.xCoord, dy = end.yCoord - start.yCoord, dz = end.zCoord - start.zCoord;
            double atX = toX == x ? 999.0D : (faceX - start.xCoord) / dx, atY = toY == y ? 999.0D : (faceY - start.yCoord) / dy,
                    atZ = toZ == z ? 999.0D : (faceZ - start.zCoord) / dz;
            int side;
            if (atX < atY && atX < atZ) {
                side = toX > x ? 4 : 5;
                start.xCoord = faceX;
                start.yCoord += dy * atX;
                start.zCoord += dz * atX;
            } else if (atY < atZ) {
                side = toY > y ? 0 : 1;
                start.xCoord += dx * atY;
                start.yCoord = faceY;
                start.zCoord += dz * atY;
            } else {
                side = toZ > z ? 2 : 3;
                start.xCoord += dx * atZ;
                start.yCoord += dy * atZ;
                start.zCoord = faceZ;
            }
            x = MathHelper.floor_double(start.xCoord) - (side == 5 ? 1 : 0);
            y = MathHelper.floor_double(start.yCoord) - (side == 1 ? 1 : 0);
            z = MathHelper.floor_double(start.zCoord) - (side == 3 ? 1 : 0);
            block = world.getBlock(x, y, z);
            meta = world.getBlockMetadata(x, y, z);
            if (ignoreNoBoundingBox && block.getCollisionBoundingBoxFromPool(world, x, y, z) == null) continue;
            if (block.canCollideCheck(meta, stopOnLiquid)) {
                var hit = block.collisionRayTrace(world, x, y, z, start, end);
                if (hit != null) return hit;
            } else {
                last = new MovingObjectPosition(x, y, z, side, start, false);
            }
        }
        return returnLastUncollidable ? last : null;
    }

    private static boolean nan(Vec3 at) {
        return Double.isNaN(at.xCoord) || Double.isNaN(at.yCoord) || Double.isNaN(at.zCoord);
    }

    /** The strong power of the block there, as the block itself answers it. */
    public static int strongPower(World world, int x, int y, int z, int side) {
        Block block = world.getBlock(x, y, z);
        // a block of the game answers through the world: from its state here, or it would ask back
        return block.mcc$vanilla != null ? signal(world, x, y, z, side, true) : block.isProvidingStrongPower(world, x, y, z, side);
    }

    /** What the block there passes on to its neighbour at the side: a full cube the strong power it gets, any other block its own. */
    public static int powerTo(World world, int x, int y, int z, int side) {
        Block block = world.getBlock(x, y, z);
        return block.shouldCheckWeakPower(world, x, y, z, side) ? world.getBlockPowerInput(x, y, z) : block.isProvidingWeakPower(world, x, y, z, side);
    }

    /** The strongest strong power the six blocks around give into the place. */
    public static int powerInto(World world, int x, int y, int z) {
        int power = 0;
        for (int side = 0; side < 6 && power < 15; side++)
            power = Math.max(power, world.isBlockProvidingPowerTo(x + Facing.offsetsXForSide[side], y + Facing.offsetsYForSide[side], z + Facing.offsetsZForSide[side], side));
        return power;
    }

    public static int strongestPower(World world, int x, int y, int z) {
        int power = 0;
        for (int side = 0; side < 6 && power < 15; side++)
            power = Math.max(power, world.getIndirectPowerLevelTo(x + Facing.offsetsXForSide[side], y + Facing.offsetsYForSide[side], z + Facing.offsetsZForSide[side], side));
        return Math.min(power, 15);
    }

    /** The signal of a block of the game, from the state its number and metadata stand for and the blocks around it. */
    public static int signal(World world, int x, int y, int z, int side, boolean strong) {
        var land = new States(world);
        var at = new net.minecraft.core.BlockPos(x, y, z);
        var state = land.getBlockState(at);
        var from = net.minecraft.core.Direction.from3DDataValue(side);
        return strong ? state.getDirectSignal(land, at, from) : state.getSignal(land, at, from);
    }

    /** The blocks of a mod's own world as the game's states. */
    private record States(World world) implements net.minecraft.world.level.BlockGetter {
        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) {
            return null;
        }

        @Override
        public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) {
            var state = BlockBridge.toModern(world.getBlock(pos.getX(), pos.getY(), pos.getZ()), world.getBlockMetadata(pos.getX(), pos.getY(), pos.getZ()));
            return state == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state;
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public int getMinBuildHeight() {
            return 0;
        }
    }
}
