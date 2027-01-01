package legacyconnector.v1_12_2.net.minecraft.block.state;

import legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.material.MapColor;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.Mirror;
import legacyconnector.v1_12_2.net.minecraft.util.Rotation;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * The per-state block queries 1.12 split off {@link IBlockState} (the interface vanilla's states and mods' states implement). Mods call these
 * through this type (CraftTweaker), so it is an interface that {@link IBlockState} extends; the defaults live in IBlockState.
 */
public interface IBlockProperties {
    Material getMaterial();

    boolean isFullBlock();

    boolean canEntitySpawn(Entity entity);

    int getLightOpacity();

    int getLightOpacity(IBlockAccess world, BlockPos pos);

    int getLightValue();

    int getLightValue(IBlockAccess world, BlockPos pos);

    boolean useNeighborBrightness();

    boolean isFullCube();

    boolean isOpaqueCube();

    boolean isNormalCube();

    boolean isBlockNormalCube();

    boolean hasCustomBreakingProgress();

    boolean canProvidePower();

    boolean causesSuffocation();

    EnumPushReaction getPushReaction();

    float getBlockHardness(World world, BlockPos pos);

    float getPlayerRelativeBlockHardness(EntityPlayer player, World world, BlockPos pos);

    int getComparatorInputOverride(World world, BlockPos pos);

    int getWeakPower(IBlockAccess world, BlockPos pos, EnumFacing side);

    int getStrongPower(IBlockAccess world, BlockPos pos, EnumFacing side);

    boolean isSideSolid(IBlockAccess world, BlockPos pos, EnumFacing side);

    boolean doesSideBlockRendering(IBlockAccess world, BlockPos pos, EnumFacing facing);

    IBlockState getActualState(IBlockAccess world, BlockPos pos);

    void addCollisionBoxToList(World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> collidingBoxes, Entity entity, boolean actualState);

    RayTraceResult collisionRayTrace(World world, BlockPos pos, Vec3d start, Vec3d end);

    boolean doesSideBlockChestOpening(IBlockAccess world, BlockPos pos, EnumFacing side);

    float getAmbientOcclusionLightValue();

    BlockFaceShape getBlockFaceShape(IBlockAccess world, BlockPos pos, EnumFacing facing);

    AxisAlignedBB getBoundingBox(IBlockAccess world, BlockPos pos);

    AxisAlignedBB getCollisionBoundingBox(IBlockAccess world, BlockPos pos);

    MapColor getMapColor(IBlockAccess world, BlockPos pos);

    Vec3d getOffset(IBlockAccess world, BlockPos pos);

    int getPackedLightmapCoords(IBlockAccess world, BlockPos pos);

    EnumBlockRenderType getRenderType();

    AxisAlignedBB getSelectedBoundingBox(World world, BlockPos pos);

    boolean hasComparatorInputOverride();

    boolean isTopSolid();

    boolean isTranslucent();

    boolean shouldSideBeRendered(IBlockAccess world, BlockPos pos, EnumFacing facing);

    IBlockState withMirror(Mirror mirror);

    IBlockState withRotation(Rotation rotation);
}
