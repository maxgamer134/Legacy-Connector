package legacyconnector.v1_12_2.net.minecraft.world.chunk;

/** 1.12.2 placeholder chunk for unloaded positions: air everywhere, nothing stored. */
public class EmptyChunk extends Chunk {
    public EmptyChunk(legacyconnector.v1_12_2.net.minecraft.world.World worldIn, int x, int z) {
        super(worldIn, x, z);
    }

    /** 1.12's constructor left both unset. */
    @Override
    public boolean isTerrainPopulated() {
        return false;
    }

    @Override
    public boolean isLightPopulated() {
        return false;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState setBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return null;
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public boolean isEmptyBetween(int startY, int endY) {
        return true;
    }

    @Override
    public int getHeightValue(int x, int z) {
        return 0;
    }

    @Override
    public void generateHeightMap() {
    }

    @Override
    public void generateSkylightMap() {
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getBlockState(int x, int y, int z) {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
    }

    @Override
    public int getBlockLightOpacity(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return 255;
    }

    @Override
    public int getLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock type, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return type.defaultLightValue;
    }

    @Override
    public void setLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock type, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int value) {
    }

    @Override
    public int getLightSubtracted(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int amount) {
        return 0;
    }

    @Override
    public void addEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
    }

    @Override
    public void removeEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
    }

    @Override
    public void removeEntityAtIndex(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, int index) {
    }

    @Override
    public boolean canSeeSky(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return false;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity getTileEntity(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumCreateEntityType type) {
        return null;
    }

    @Override
    public void addTileEntity(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te) {
    }

    @Override
    public void addTileEntity(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te) {
    }

    @Override
    public void removeTileEntity(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
    }

    @Override
    public void onLoad() {
    }

    @Override
    public void onUnload() {
    }

    @Override
    public void markDirty() {
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void getEntitiesWithinAABBForEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity except, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box, java.util.List list, com.google.common.base.Predicate filter) {
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void getEntitiesOfTypeWithinAABB(Class type, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box, java.util.List list, com.google.common.base.Predicate filter) {
    }

    @Override
    public boolean needsSaving(boolean all) {
        return false;
    }
}
