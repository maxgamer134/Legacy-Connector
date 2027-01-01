package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;

/**
 * A block view as a {@link World}, for block queries that took the World in 1.8.9 to 1.10.2 and any {@link IBlockAccess} in 1.12.2 (the collision
 * box, {@code isReplaceable}): chunk meshing and path finding ask with a view that has no level. Reads answer from that view, never from the
 * real level; the 1.7.10 shim's counterpart is {@code AccessWorld}.
 */
public final class AccessWorld1122 extends World implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
    private final IBlockAccess view;

    private AccessWorld1122(IBlockAccess view) {
        super((LevelAccessor) null);
        this.view = view;
    }

    /** The world itself when {@code access} is one (or null), else a World over the view. Objects, so that the loader needs no shim types here. */
    public static Object of(Object access) {
        return access == null || access instanceof World ? access : new AccessWorld1122((IBlockAccess) access);
    }

    @Override
    public IBlockState getBlockState(BlockPos pos) {
        return view.getBlockState(pos);
    }

    @Override
    public TileEntity getTileEntity(BlockPos pos) {
        return view.getTileEntity(pos);
    }

    @Override
    public boolean isAirBlock(BlockPos pos) {
        return view.isAirBlock(pos);
    }

    @Override
    public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean _default) {
        return view.isSideSolid(pos, side, _default);
    }

    @Override
    public boolean isBlockNormalCube(BlockPos pos, boolean _default) {
        BlockGetter getter = WorldBridge1122.viewGetter(view);
        if (getter == null) return _default;
        var p = pos.mcc$modern();
        return BlockBridge1122.normalCube(getter, p, getter.getBlockState(p));
    }

    @Override
    public boolean isBlockFullCube(BlockPos pos) {
        BlockGetter getter = WorldBridge1122.viewGetter(view);
        if (getter == null) return false;
        var p = pos.mcc$modern();
        return getter.getBlockState(p).isCollisionShapeFullBlock(getter, p);
    }

    /** The view only covers what is loaded; positions outside it read as air. */
    @Override
    public boolean isBlockLoaded(BlockPos pos, boolean allowEmpty) {
        return true;
    }

    @Override
    public boolean isAreaLoaded(int x1, int y1, int z1, int x2, int y2, int z2, boolean allowEmpty) {
        return true;
    }

    @Override
    public Biome getBiome(BlockPos pos) {
        return view.getBiome(pos);
    }

    @Override
    public Biome getBiomeForCoordsBody(BlockPos pos) {
        return view.getBiome(pos);
    }

    @Override
    public int getStrongPower(BlockPos pos, EnumFacing direction) {
        return view.getStrongPower(pos, direction);
    }

    @Override
    public WorldType getWorldType() {
        return view.getWorldType();
    }

    @Override
    public int getCombinedLight(BlockPos pos, int lightValue) {
        return view.getCombinedLight(pos, lightValue);
    }

    @Override
    public int getLightFor(EnumSkyBlock type, BlockPos pos) {
        if (!type.mcc$stored()) return type.defaultLightValue;
        int packed = view.getCombinedLight(pos, 0);
        return type == EnumSkyBlock.SKY ? packed >> 20 & 15 : packed >> 4 & 15;
    }

    @Override
    public int getLight(BlockPos pos) {
        int packed = view.getCombinedLight(pos, 0);
        return Math.max(packed >> 20 & 15, packed >> 4 & 15);
    }

    @Override
    public int getLightFromNeighbors(BlockPos pos) {
        return getLight(pos);
    }

    @Override
    public boolean canSeeSky(BlockPos pos) {
        return getLightFor(EnumSkyBlock.SKY, pos) == 15;
    }
}
