package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;

/**
 * Generated shell of the 1.7.10 class {@code net.minecraft.block.BlockBush}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour. Vanilla-specific logic is not ported yet.
 * Regenerate with tools/gen_vanilla_shims.py; replace with a hand-written class to add behaviour.
 */
public class BlockBush extends legacyconnector.v1_7_10.net.minecraft.block.Block implements legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable {
    public BlockBush(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockBush(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
    }

    protected BlockBush() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.plants);
    }

    {
        // Vanilla's plant defaults (1.7.10 BlockBush constructor): ticks to check its support, a small cross-shaped box.
        if (!mcc$later()) {
            setTickRandomly(true);
            float f = 0.2F;
            setBlockBounds(0.5F - f, 0.0F, 0.5F - f, 0.5F + f, f * 3.0F, 0.5F + f);
        }
    }

    /** A plant of the game that 1.7.10 never had: where it stands, how it grows and its boxes are as its block says. */
    private boolean mcc$later() {
        return mcc$vanilla != null && mcc$vanilla.legacyId() < 0;
    }

    /** 1.6.4's name of the support test (by block id); mods override it. The default is the 1.7.10 test. */
    protected boolean canThisPlantGrowOnThisBlockID(int id) {
        return canPlaceBlockOn(legacyconnector.v1_6_4.net.minecraft.util.Ids.blockOrAir(id));
    }

    /** The blocks this plant may stand on. */
    protected boolean canPlaceBlockOn(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        return block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt
                || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.farmland;
    }

    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$later()) return super.canPlaceBlockAt(world, x, y, z);
        // 1.7.10 asks canBlockStay, which a plant may answer itself; for 1.6.4 and older mods the soil alone is asked, not the light
        // (the game's own plants too: the modern block would add its own soils' tag and a crop's light)
        return mcc$spotFree(world, x, y, z) && (NEEDS_LIGHT.get(getClass()) ? soilHolds(world, x, y, z) : canBlockStay(world, x, y, z));
    }

    /**
     * Whether the block below holds this plant. Forge asked the soil ({@code soil.canSustainPlant(world, x, y - 1, z, UP, this)}), so a mod's soil
     * block can carry any crop. The soil's default answer asks the plant's own list first ({@link #canPlaceBlockOn}), then its plant type.
     */
    private boolean soilHolds(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        legacyconnector.v1_7_10.net.minecraft.block.Block soil = world.getBlock(x, y - 1, z);
        if (soil == null) return canPlaceBlockOn(null);
        return soil.canSustainPlant(world, x, y - 1, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP, this);
    }

    /** Plants of 1.6.4 and older mods (their BlockFlower needed light); computed per class. */
    private static final ClassValue<Boolean> NEEDS_LIGHT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> cls) {
            return legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(cls);
        }
    };

    /** 1.7.10 (Forge) tests the soil only; 1.6.4's BlockFlower also wanted light 8 or open sky (#326: 1.7.10 plants dropped in the dark). */
    @Override
    public boolean canBlockStay(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$later()) return super.canBlockStay(world, x, y, z);
        if (NEEDS_LIGHT.get(getClass()) && world.getFullBlockLightValue(x, y, z) < 8 && !world.canBlockSeeTheSky(x, y, z)) return false;
        return soilHolds(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.block.Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        super.onNeighborBlockChange(world, x, y, z, neighbor);
        checkAndDropBlock(world, x, y, z);
    }

    @Override
    public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$later()) super.updateTick(world, x, y, z, random);
        else checkAndDropBlock(world, x, y, z);
    }

    /** The 1.4.7 name of {@link #checkAndDropBlock}. */
    protected void checkFlowerChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        checkAndDropBlock(world, x, y, z);
    }

    protected void checkAndDropBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (!canBlockStay(world, x, y, z) && !mcc$standsToday(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
        }
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world, int x,
            int y, int z) {
        return mcc$later() ? super.getCollisionBoundingBoxFromPool(world, x, y, z) : null;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType getPlantType(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y,
            int z) {
        if (mcc$later()) return EnumPlantType.valueOf(org.kylebeep.legacyconnector.core.LaterBlocks.plantType((net.minecraft.world.level.block.Block) mcc$vanilla.modern()));
        // Forge asked which of the game's plants this is; every other plant, a mod's as well, is one of the plains
        if (this == Blocks.wheat || this == Blocks.carrots || this == Blocks.potatoes || this == Blocks.melon_stem || this == Blocks.pumpkin_stem) {
            return EnumPlantType.Crop;
        }
        if (this == Blocks.deadbush) return EnumPlantType.Desert;
        if (this == Blocks.waterlily) return EnumPlantType.Water;
        if (this == Blocks.red_mushroom || this == Blocks.brown_mushroom) return EnumPlantType.Cave;
        return this == Blocks.nether_wart ? EnumPlantType.Nether : EnumPlantType.Plains;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.block.Block getPlant(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return this;
    }

    @Override
    public int getPlantMetadata(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return world.getBlockMetadata(x, y, z);
    }
}
