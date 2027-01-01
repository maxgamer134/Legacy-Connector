package legacyconnector.v1_7_10.net.minecraft.block;

/** 1.7.10 {@code BlockLeaves}: vanilla leaf icons and tints, and the fast/fancy graphics switch mods call. */
public class BlockLeaves extends legacyconnector.v1_7_10.net.minecraft.block.BlockLeavesBase implements legacyconnector.v1_7_10.net.minecraftforge.common.IShearable {
    public BlockLeaves(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        // The vanilla oak/spruce/birch/jungle leaves (BlockOldLeaf in 1.7.10) had their icons here after registerBlockIcons.
        mcc$vanillaIcons(new String[][] {LEAVES, {"leaves_oak_opaque", "leaves_spruce_opaque", "leaves_birch_opaque", "leaves_jungle_opaque"}});
    }

    /**
     * 1.7.10 {@code BlockLeaves.field_150129_M}: the leaf icons by graphics level (0 fancy, 1 fast), then leaf type, filled by
     * BlockOldLeaf/BlockNewLeaf's registerBlockIcons. Mods read vanilla's: ChromatiCraft's glowing leaves return
     * {@code Blocks.leaves.field_150129_M[opacity][0]} as their icon (an empty array threw, and the leaves were the
     * missing texture). Custom leaves fill their own in registerBlockIcons, as in 1.7.10.
     */
    protected legacyconnector.v1_7_10.net.minecraft.util.IIcon[][] field_150129_M = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[2][];

    /** Fills {@link #field_150129_M} of a vanilla leaves wrapper with the vanilla textures (vanilla never calls registerBlockIcons here). */
    protected final void mcc$vanillaIcons(String[][] names) {
        for (int i = 0; i < names.length && i < field_150129_M.length; i++) {
            field_150129_M[i] = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[names[i].length];
            for (int j = 0; j < names[i].length; j++) field_150129_M[i][j] = mcc$vanillaIcon(names[i][j]);
        }
    }

    /**
     * For the object in {@code Blocks.leaves}/{@code leaves2} after the icon stitch: a mod's stand-in for vanilla leaves registers
     * its own icon arrays and leaves this one empty, while other mods read {@code Blocks.leaves.field_150129_M} for vanilla's icons
     * (glowing leaves reading them threw, and their item drew nothing). Empty rows get the vanilla icons; filled ones are kept.
     */
    @Override
    public void mcc$fillMissingVanillaIcons() {
        setGraphicsLevel(true); // RenderGlobal.loadRenderers told whatever stood in Blocks.leaves and leaves2
        if (mcc$vanilla == null) return;
        boolean newLeaves = mcc$vanilla.legacyName().endsWith("leaves2");
        String[][] names = newLeaves
                ? new String[][] {{"leaves_acacia", "leaves_big_oak"}, {"leaves_acacia_opaque", "leaves_big_oak_opaque"}}
                : new String[][] {LEAVES, {"leaves_oak_opaque", "leaves_spruce_opaque", "leaves_birch_opaque", "leaves_jungle_opaque"}};
        if (field_150129_M == null || field_150129_M.length < 2) field_150129_M = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[2][];
        for (int i = 0; i < names.length; i++) {
            if (field_150129_M[i] != null && field_150129_M[i].length >= names[i].length && field_150129_M[i][0] != null) continue;
            field_150129_M[i] = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[names[i].length];
            for (int j = 0; j < names[i].length; j++) field_150129_M[i][j] = mcc$vanillaIcon(names[i][j]);
        }
    }

    protected BlockLeaves(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setTickRandomly(true); // 1.7.10's constructor: leaves tick at random so they can decay
        BlockLeaves outer = mcc$IN_THE_MAKING.get();
        mcc$IN_THE_MAKING.set(this);
        try {
            mcc$madeFull = isOpaqueCube();
        } finally {
            if (outer == null) mcc$IN_THE_MAKING.remove();
            else mcc$IN_THE_MAKING.set(outer);
        }
    }

    /**
     * The leaves this thread is asking whether they are opaque, for the value above. It is set for that one question only: during it all leaves answer opaque on
     * this thread, also the game's own when a mod's leaves pass the question on to them, as in 1.7.10 before the graphics setting was known. It ends with the
     * question, also when that throws, so before this constructor returns: the rest of a mod's constructor, and every other thread, gets the graphics setting.
     */
    private static final ThreadLocal<BlockLeaves> mcc$IN_THE_MAKING = new ThreadLocal<>();
    private boolean mcc$madeFull;

    /**
     * 1.7.10 asked {@code isOpaqueCube} once while the block was made and kept the answer as "full block". The fancy flag is not set yet at that moment, so a
     * mod's leaves are full, unless they answer {@code isOpaqueCube} themselves: no tree grows its leaves over them.
     */
    @Override
    public boolean canBeReplacedByLeaves(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return !mcc$madeFull && super.canBeReplacedByLeaves(world, x, y, z);
    }

    /** As 1.7.10's constructor: leaves are decorations, break at 0.2, dim light by one and sound like grass. */
    public BlockLeaves() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
        setHardness(0.2F);
        setLightOpacity(1);
        setStepSound(soundTypeGrass);
    }

    /** Icon set in use: 0 fancy (cut out), 1 fast (opaque). */
    protected int field_150127_b;

    /** Whether {@link #setGraphicsLevel} asked for fast graphics. */
    private boolean mcc$fast;

    /**
     * Opaque with fast graphics, as in 1.7.10. There a mod's leaves that neither override this nor are told the level were opaque too, and one saw the sky
     * through their holes; here they are not.
     */
    @Override
    public boolean isOpaqueCube() {
        return mcc$fast || mcc$IN_THE_MAKING.get() != null;
    }

    @Override
    public void mcc$tellGraphics(boolean fancy) {
        setGraphicsLevel(fancy); // a mod's override may keep its own flag
    }

    public void setGraphicsLevel(boolean fancy) {
        this.mcc$fast = !fancy;
        this.field_150121_P = fancy;
        this.field_150127_b = fancy ? 0 : 1;
    }

    private static final String[] LEAVES = {"leaves_oak", "leaves_spruce", "leaves_birch", "leaves_jungle"};

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$vanilla == null) return super.getIcon(side, meta);
        return mcc$vanillaIcon(LEAVES[meta & 3]);
    }

    /** The versions whose one leaves class was coloured by kind; 1.7 moved that to {@link BlockOldLeaf}. */
    private static final java.util.Set<String> mcc$ONE_CLASS = java.util.Set.of("1.6.4", "1.5.2", "1.4.7", "1.3.2", "1.2.5", "1.1", "1.0");
    private Boolean mcc$byKind;

    /** Whether kinds 1 and 2 are spruce and birch: of the game's first leaves, and of the leaves of a mod from before 1.7. A 1.7.10 mod's own leaves have no such kinds. */
    private boolean mcc$byKind() {
        Boolean known = mcc$byKind;
        if (known == null) mcc$byKind = known = this instanceof BlockOldLeaf || mcc$ONE_CLASS.contains(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(getClass()));
        return known;
    }

    /** The temperate foliage colour, whatever the block's own colours are (read from the 1.7.10 class). */
    @Override
    public int getBlockColor() {
        return legacyconnector.v1_7_10.net.minecraft.world.ColorizerFoliage.getFoliageColor(0.5, 1.0);
    }

    @Override
    public int getRenderColor(int meta) {
        int kind = mcc$byKind() ? meta & 3 : 0;
        return kind == 1 ? 6396257 : kind == 2 ? 8431445 : 4764952;
    }

    @Override
    public int colorMultiplier(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        int meta = mcc$byKind() ? world.getBlockMetadata(x, y, z) & 3 : 0;
        if (meta == 1) return 6396257;
        if (meta == 2) return 8431445;
        return world.mcc$blockTint(x, y, z, 1);
    }

    /**
     * 1.2.x's working array of the decay search (32 x 32 x 32 entries, made on first use): a mod's own leaves class that copies the decay code reads and fills it. The shim's own
     * decay does not need it.
     */
    public int[] adjacentTreeBlocks;

    /** The wood names of the leaf types, by metadata bits 0-1 (subclasses list theirs). */
    public String[] func_150125_e() {
        return new String[] {"oak", "spruce", "birch", "jungle"};
    }

    @Override
    public int damageDropped(int meta) {
        return meta & 3;
    }

    /** Forge: leaves can always be sheared. */
    @Override
    public boolean isShearable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y,
            int z) {
        return true;
    }

    /** Forge: shearing gives the leaf block itself (its type without the decay bits). */
    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item,
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int fortune) {
        java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> ret = new java.util.ArrayList<>();
        ret.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(this, 1, world.getBlockMetadata(x, y, z) & 3));
        return ret;
    }

    // ---- decay (1.7.10 BlockLeaves): metadata bit 8 = check for a log, bit 4 = never decays (player placed). Vanilla leaves decay natively.

    private int[] field_150128_a;

    @Override
    public boolean isLeaves(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return true;
    }

    /** Forge: marks the leaf to check for a log on its next random tick. */
    @Override
    public void beginLeavesDecay(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) return;
        world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) | 8, 4);
    }

    /** A leaf that decays drops what it would drop when broken, then goes. */
    protected void removeLeaves(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
        world.setBlockToAir(x, y, z);
    }

    /** Forge: the sapling, and what {@code func_150124_c} spawns (one time in 200, more often with fortune). */
    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> getDrops(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            int metadata, int fortune) {
        if (mcc$vanilla != null || world == null) return super.getDrops(world, x, y, z, metadata, fortune);
        java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> drops;
        if (legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass())) {
            drops = super.getDrops(world, x, y, z, metadata, fortune);
        } else {
            drops = new java.util.ArrayList<>();
            int sapling = func_150123_b(metadata);
            if (fortune > 0) sapling = Math.max(10, sapling - (2 << fortune));
            if (world.rand.nextInt(sapling) == 0) {
                var item = getItemDropped(metadata, world.rand, fortune);
                if (item != null) drops.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, damageDropped(metadata)));
            }
        }
        int chance = fortune > 0 ? Math.max(40, 200 - (10 << fortune)) : 200;
        if (captureDrops.get()) {
            func_150124_c(world, x, y, z, metadata, chance); // a caller collects already: it gets them
            return drops;
        }
        captureDrops(true);
        try {
            func_150124_c(world, x, y, z, metadata, chance);
        } finally {
            drops.addAll(captureDrops(false));
        }
        return drops;
    }

    /** A sapling comes from one leaf in this many. */
    protected int func_150123_b(int meta) {
        return 20;
    }

    @Override
    public int quantityDropped(java.util.Random random) {
        return random.nextInt(20) == 0 ? 1 : 0;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$vanilla != null ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling);
    }

    /** An explosion does not thin the drops of leaves. */
    @Override
    public void dropBlockAsItemWithChance(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta, float chance, int fortune) {
        super.dropBlockAsItemWithChance(world, x, y, z, meta, 1.0F, fortune);
    }

    /** With Silk Touch: the leaf type without the decay bits. */
    @Override
    protected legacyconnector.v1_7_10.net.minecraft.item.ItemStack createStackedBlock(int meta) {
        return mcc$vanilla != null ? super.createStackedBlock(meta) : new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(this), 1, meta & 3);
    }

    /** Hook for extra drops of a leaf that is broken or decays (the oak's apples): nothing by default. */
    protected void func_150124_c(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta, int chance) {
    }

    /** Breaking a leaf tells the leaves around it to check again. */
    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        if (mcc$vanilla != null) return;
        int range = 2;
        if (!world.checkChunksExist(x - range, y - range, z - range, x + range, y + range, z + range)) return;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                for (int k = -1; k <= 1; k++) {
                    legacyconnector.v1_7_10.net.minecraft.block.Block b = world.getBlock(x + i, y + j, z + k);
                    if (b != null && b.isLeaves(world, x + i, y + j, z + k)) b.beginLeavesDecay(world, x + i, y + j, z + k);
                }
            }
        }
    }

    /** The decay check: a block that sustains leaves (a log) within four leaves keeps the leaf, else it drops and goes. */
    @Override
    public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random rand) {
        if (mcc$vanilla != null) {
            super.updateTick(world, x, y, z, rand);
            return;
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.LEAVES.listed() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.leavesTicked(this, world, x, y, z, rand)) return;
        if (world.isRemote) return;
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0 || (meta & 4) != 0) return;
        final int r = 4, reach = r + 1, size = 32, area = size * size, half = size / 2;
        if (field_150128_a == null) field_150128_a = new int[size * size * size];
        int[] near = field_150128_a;
        if (!world.checkChunksExist(x - reach, y - reach, z - reach, x + reach, y + reach, z + reach)) return;
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                for (int k = -r; k <= r; k++) {
                    legacyconnector.v1_7_10.net.minecraft.block.Block b = world.getBlock(x + i, y + j, z + k);
                    int at = (i + half) * area + (j + half) * size + k + half;
                    if (b == null || !b.canSustainLeaves(world, x + i, y + j, z + k)) near[at] = b != null && b.isLeaves(world, x + i, y + j, z + k) ? -2 : -1;
                    else near[at] = 0;
                }
            }
        }
        for (int step = 1; step <= 4; step++) {
            for (int i = -r; i <= r; i++) {
                for (int j = -r; j <= r; j++) {
                    for (int k = -r; k <= r; k++) {
                        if (near[(i + half) * area + (j + half) * size + k + half] != step - 1) continue;
                        if (near[(i + half - 1) * area + (j + half) * size + k + half] == -2) near[(i + half - 1) * area + (j + half) * size + k + half] = step;
                        if (near[(i + half + 1) * area + (j + half) * size + k + half] == -2) near[(i + half + 1) * area + (j + half) * size + k + half] = step;
                        if (near[(i + half) * area + (j + half - 1) * size + k + half] == -2) near[(i + half) * area + (j + half - 1) * size + k + half] = step;
                        if (near[(i + half) * area + (j + half + 1) * size + k + half] == -2) near[(i + half) * area + (j + half + 1) * size + k + half] = step;
                        if (near[(i + half) * area + (j + half) * size + k + half - 1] == -2) near[(i + half) * area + (j + half) * size + k + half - 1] = step;
                        if (near[(i + half) * area + (j + half) * size + k + half + 1] == -2) near[(i + half) * area + (j + half) * size + k + half + 1] = step;
                    }
                }
            }
        }
        if (near[half * area + half * size + half] >= 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & -9, 4);
        } else {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    /** Rain drips through leaves with open space below. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$vanilla != null) {
            super.randomDisplayTick(world, x, y, z, random); // the game's own block shows its own
            return;
        }
        if (world.canLightningStrikeAt(x, y + 1, z) && !legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)
                && random.nextInt(15) == 1) {
            world.spawnParticle("dripWater", x + random.nextFloat(), y - 0.05D, z + random.nextFloat(), 0.0D, 0.0D, 0.0D);
        }
    }
}
