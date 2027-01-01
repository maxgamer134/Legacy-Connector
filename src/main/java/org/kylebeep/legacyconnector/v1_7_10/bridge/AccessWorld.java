package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block view as a {@link World}, for block queries that took the World up to 1.6.4 and any {@link IBlockAccess} in 1.7.10
 * ({@code getLightOpacity}, {@code isBlockReplaceable}, {@code isBlockSolidOnSide}, {@code getPlantID}...). The modern game asks them from the light
 * engine, chunk meshing and path finding, which have no level to hand out: every read of a block answers from the view it was asked with, so the
 * legacy code never touches the real level from those threads. The loader's bridge methods convert the argument here ({@code BridgeMethods}).
 * There is no level behind it: a call that needs one (a block write, an entity) fails as it did, and the caller's fallback answers.
 */
public final class AccessWorld extends World implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
    private final IBlockAccess view;

    private AccessWorld(IBlockAccess view) {
        super((LevelAccessor) null);
        this.view = BlockAccessView.behind(view);
    }

    /** The world itself when {@code access} is one (or null), else a World over the view. Objects, so that the loader needs no shim types here. */
    public static Object of(Object access) {
        return access == null || access instanceof World ? access : new AccessWorld((IBlockAccess) access);
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        return view.getBlock(x, y, z);
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        return view.getBlockMetadata(x, y, z);
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return view.getTileEntity(x, y, z);
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        return view.isAirBlock(x, y, z);
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
        return view.isSideSolid(x, y, z, side, defaultValue);
    }

    @Override
    public boolean isBlockNormalCubeDefault(int x, int y, int z, boolean def) {
        return view instanceof BlockAccessView v ? v.normalCube(x, y, z) : def;
    }

    @Override
    public boolean isBlockFullCube(int x, int y, int z) {
        return view instanceof BlockAccessView v && v.fullCube(x, y, z);
    }

    /** The view only covers what is loaded; positions outside it read as air. */
    @Override
    public boolean blockExists(int x, int y, int z) {
        return true;
    }

    @Override
    public boolean checkChunksExist(int x1, int y1, int z1, int x2, int y2, int z2) {
        return true;
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return view.getBiomeGenForCoords(x, z);
    }

    @Override
    public BiomeGenBase getBiomeGenForCoordsBody(int x, int z) {
        return view.getBiomeGenForCoords(x, z);
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int min) {
        return view.getLightBrightnessForSkyBlocks(x, y, z, min);
    }

    @Override
    public int getSavedLightValue(EnumSkyBlock type, int x, int y, int z) {
        int packed = view.getLightBrightnessForSkyBlocks(x, y, z, 0);
        return type == EnumSkyBlock.Sky ? packed >> 20 & 15 : packed >> 4 & 15;
    }

    @Override
    public int getBlockLightValue(int x, int y, int z) {
        return getFullBlockLightValue(x, y, z);
    }

    /** The view's light has the places beside a slab in it already. */
    @Override
    public int getBlockLightValue_do(int x, int y, int z, boolean useNeighbours) {
        return getFullBlockLightValue(x, y, z);
    }

    @Override
    public int getSkyBlockTypeBrightness(EnumSkyBlock type, int x, int y, int z) {
        return getSavedLightValue(type, x, y, z);
    }

    /** Above the topmost block of the view that takes light away, 0 without one. */
    @Override
    public int getHeightValue(int x, int z) {
        return above(x, z, 0, (block, y) -> block.getLightOpacity() != 0);
    }

    @Override
    public int getTopSolidOrLiquidBlock(int x, int z) {
        return above(x, z, -1, (block, y) -> block.getMaterial().blocksMovement()
                && block.getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves && !block.isFoliage(this, x, y, z));
    }

    @Override
    public int getPrecipitationHeight(int x, int z) {
        return above(x, z, -1, (block, y) -> block.getMaterial().blocksMovement() || block.getMaterial().isLiquid());
    }

    private interface Stops {
        boolean at(Block block, int y);
    }

    private int above(int x, int z, int none, Stops stops) {
        for (int y = mcc$buildTop() - 1; y >= mcc$buildBottom(); y--) {
            if (!view.isAirBlock(x, y, z) && stops.at(view.getBlock(x, y, z), y)) return y + 1;
        }
        return none;
    }

    @Override
    public int getFullBlockLightValue(int x, int y, int z) {
        int packed = view.getLightBrightnessForSkyBlocks(x, y, z, 0);
        return Math.max(packed >> 20 & 15, packed >> 4 & 15);
    }

    @Override
    public boolean canBlockSeeTheSky(int x, int y, int z) {
        return getSavedLightValue(EnumSkyBlock.Sky, x, y, z) == 15;
    }

    @Override
    public int getHeight() {
        return view.getHeight();
    }

    @Override
    public int mcc$buildBottom() {
        return view instanceof BlockAccessView v ? v.buildBottom() : 0;
    }

    @Override
    public int mcc$buildTop() {
        return view instanceof BlockAccessView v ? v.buildTop() : view.getHeight();
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return view.extendedLevelsInChunkCache();
    }

    @Override
    public BlockState mcc$modernState(int x, int y, int z) {
        return view.mcc$modernState(x, y, z);
    }

    @Override
    public BlockGetter mcc$blockGetter() {
        return view.mcc$blockGetter();
    }

    @Override
    public int mcc$weakSignal(int x, int y, int z, int side) {
        return view.mcc$weakSignal(x, y, z, side);
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
        return view.isBlockProvidingPowerTo(x, y, z, side);
    }

    @Override
    public int mcc$blockTint(int x, int y, int z, int kind) {
        return view.mcc$blockTint(x, y, z, kind);
    }
}
