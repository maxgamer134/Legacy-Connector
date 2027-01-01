package legacyconnector.v1_7_10.net.minecraft.block;

import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesPlants;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenBigTree;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenCanopyTree;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenForest;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMegaJungle;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMegaPineTree;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenSavannaTree;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTaiga2;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTrees;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/**
 * The 1.7.10 class {@code net.minecraft.block.BlockSapling}. Metadata bits 0-2 are the wood type (oak, spruce, birch, jungle,
 * acacia, dark oak), bit 3 the growth mark. The vanilla sapling grows through the modern block; a mod sapling that does not
 * override {@link #growTree} grows the modern vanilla tree of its wood type.
 */
public class BlockSapling extends legacyconnector.v1_7_10.net.minecraft.block.BlockBush implements legacyconnector.v1_7_10.net.minecraft.block.IGrowable {
    public static final String[] field_149882_a = {"oak", "spruce", "birch", "jungle", "acacia", "roofed_oak"};

    public BlockSapling(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockSapling() {
        super();
        float f = 0.4F;
        setBlockBounds(0.5F - f, 0.0F, 0.5F - f, 0.5F + f, f * 2.0F, 0.5F + f);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
    }

    /** One set for every sapling, as in 1.7.10: a subclass that registers none shows the icons registered last. */
    private static final legacyconnector.v1_7_10.net.minecraft.util.IIcon[] mcc$icons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[field_149882_a.length];

    /** Up to 1.6.4 each sapling block had a set of its own, of four. */
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon[] mcc$fourIcons;

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$vanilla != null || blockIndexInTexture >= 0) return super.getIcon(side, meta);
        if (mcc$before17()) return mcc$fourIcons != null ? mcc$fourIcons[meta & 3] : mcc$vanillaIcon("sapling_" + field_149882_a[meta & 3]);
        int type = Math.max(0, Math.min(meta & 7, 5));
        return mcc$icons[type] != null ? mcc$icons[type] : mcc$vanillaIcon("sapling_" + field_149882_a[type]);
    }

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerBlockIcons(register);
            return;
        }
        if (mcc$before17()) {
            var four = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[4];
            for (int i = 0; i < four.length; i++) four[i] = register.registerIcon(getTextureName() + "_" + field_149882_a[i]);
            mcc$fourIcons = four;
            return;
        }
        for (int i = 0; i < mcc$icons.length; i++) mcc$icons[i] = register.registerIcon(getTextureName() + "_" + field_149882_a[i]);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (mcc$vanilla != null) {
            super.updateTick(world, x, y, z, random);
            return;
        }
        if (world.isRemote) return;
        super.updateTick(world, x, y, z, random);
        if (world.getBlock(x, y, z) != this) return;
        // a coremod's growth places (CoremodSitesPlants), where the patched 1.7.10 tick had them: ALLOW passes the light check and the chance
        int asked = CoremodSitesPlants.ask(CoremodSitesPlants.Plant.SAPLING, this, world, x, y, z, random);
        if (asked == CoremodSitesPlants.ALLOW || asked == CoremodSitesPlants.DEFAULT && world.getBlockLightValue(x, y + 1, z) >= 9 && random.nextInt(7) == 0) {
            int meta = world.getBlockMetadata(x, y, z);
            markOrGrowMarked(world, x, y, z, random);
            CoremodSitesPlants.grew(CoremodSitesPlants.Plant.SAPLING, this, world, x, y, z, meta);
        }
    }

    /** {@code func_149879_c}: the first call marks the sapling (meta bit 3), the next one grows it. */
    public void markOrGrowMarked(World world, int x, int y, int z, Random random) {
        if (mcc$vanilla != null && VanillaOps.live(world) != null) {
            // the modern sapling keeps the mark as its stage property
            var level = VanillaOps.server(world);
            var pos = VanillaOps.pos(x, y, z);
            if (level != null && level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.SaplingBlock s) {
                s.advanceTree(level, pos, level.getBlockState(pos), VanillaOps.random(random, level));
            }
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0) world.setBlockMetadataWithNotify(x, y, z, meta | 8, 4);
        else growTree(world, x, y, z, random);
    }

    /** {@code func_149878_d}: replaces the sapling with a tree of its wood type (2x2 saplings grow the large spruce, jungle or dark oak). */
    public void growTree(World world, int x, int y, int z, Random random) {
        if (!legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen.saplingGrowTree(world, random, x, y, z)) return;
        if (VanillaOps.live(world) == null) {
            mcc$growInRegion(world, x, y, z, random);
            return;
        }
        var level = VanillaOps.server(world);
        if (level == null) return;
        var pos = VanillaOps.pos(x, y, z);
        var state = level.getBlockState(pos);
        var rand = VanillaOps.random(random, level);
        if (state.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock s) {
            if (state.hasProperty(net.minecraft.world.level.block.SaplingBlock.STAGE)) {
                state = state.setValue(net.minecraft.world.level.block.SaplingBlock.STAGE, 1);
            }
            s.advanceTree(level, pos, state, rand);
            return;
        }
        net.minecraft.world.level.block.grower.TreeGrower grower = switch (world.getBlockMetadata(x, y, z) & 7) {
            case 1 -> net.minecraft.world.level.block.grower.TreeGrower.SPRUCE;
            case 2 -> net.minecraft.world.level.block.grower.TreeGrower.BIRCH;
            case 3 -> net.minecraft.world.level.block.grower.TreeGrower.JUNGLE;
            case 4 -> net.minecraft.world.level.block.grower.TreeGrower.ACACIA;
            case 5 -> net.minecraft.world.level.block.grower.TreeGrower.DARK_OAK;
            default -> net.minecraft.world.level.block.grower.TreeGrower.OAK;
        };
        grower.growTree(level, level.getChunkSource().getGenerator(), pos, state, rand);
    }

    /** 1.7.10's growth with the tree generators, for a chunk being generated: the modern growers take a level only. */
    private void mcc$growInRegion(World world, int x, int y, int z, Random random) {
        int type = world.getBlockMetadata(x, y, z) & 7;
        WorldGenerator tree = random.nextInt(10) == 0 ? new WorldGenBigTree(true) : new WorldGenTrees(true);
        int[] corner = type == 1 || type == 3 || type == 5 ? mcc$square(world, x, y, z, type) : null;
        switch (type) {
            case 1 -> tree = corner != null ? new WorldGenMegaPineTree(false, random.nextBoolean()) : new WorldGenTaiga2(true);
            case 2 -> tree = new WorldGenForest(true, false);
            case 3 -> tree = corner != null ? new WorldGenMegaJungle(true, 10, 20, 3, 3) : new WorldGenTrees(true, 4 + random.nextInt(7), 3, 3, false);
            case 4 -> tree = new WorldGenSavannaTree(true);
            case 5 -> {
                if (corner == null) return; // a dark oak needs four
                tree = new WorldGenCanopyTree(true);
            }
            default -> { }
        }
        int cx = corner != null ? corner[0] : x, cz = corner != null ? corner[1] : z, side = corner != null ? 2 : 1;
        mcc$fill(world, cx, y, cz, side, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0);
        if (!tree.generate(world, random, cx, y, cz)) mcc$fill(world, cx, y, cz, side, this, type);
    }

    private static void mcc$fill(World world, int x, int y, int z, int side, Block block, int meta) {
        for (int dz = 0; dz < side; dz++) for (int dx = 0; dx < side; dx++) world.setBlock(x + dx, y, z + dz, block, meta, 4);
    }

    /** The corner (lowest x and z) of four saplings of the type with this one among them, or null. */
    private int[] mcc$square(World world, int x, int y, int z, int type) {
        for (int cx = x; cx >= x - 1; cx--) {
            for (int cz = z; cz >= z - 1; cz--) {
                if (func_149880_a(world, cx, y, cz, type) && func_149880_a(world, cx + 1, y, cz, type) && func_149880_a(world, cx, y, cz + 1, type)
                        && func_149880_a(world, cx + 1, y, cz + 1, type)) return new int[] {cx, cz};
            }
        }
        return null;
    }

    /** {@code func_149880_a}: whether the block at the position is this sapling with the given wood type. */
    public boolean func_149880_a(World world, int x, int y, int z, int type) {
        return world.getBlock(x, y, z) == this && (world.getBlockMetadata(x, y, z) & 7) == type;
    }

    @Override
    public int damageDropped(int meta) {
        return mcc$before17() ? meta & 3 : Math.max(0, Math.min(meta & 7, 5));
    }

    @Override
    public boolean canFertilize(World world, int x, int y, int z, boolean isClient) {
        return true;
    }

    @Override
    public boolean shouldFertilize(World world, Random random, int x, int y, int z) {
        return world.rand.nextFloat() < 0.45D;
    }

    @Override
    public void fertilize(World world, Random random, int x, int y, int z) {
        markOrGrowMarked(world, x, y, z, random);
    }

    @Override
    public void getSubBlocks(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        if (mcc$vanilla != null) super.getSubBlocks(item, tab, list);
        else for (int meta = 0, n = mcc$before17() ? 4 : 6; meta < n; ++meta) list.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta));
    }
}
