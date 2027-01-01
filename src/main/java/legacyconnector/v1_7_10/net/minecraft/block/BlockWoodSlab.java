package legacyconnector.v1_7_10.net.minecraft.block;

/** The wooden slab (half or double) of the six wood types; mods build slabs of their own woods on it. */
public class BlockWoodSlab extends BlockSlab {
    public BlockWoodSlab(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public BlockWoodSlab(boolean doubleSlab) {
        super(doubleSlab, legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock);
    }

    /** A mod's wooden slab that names no item of its own drops the game's. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$vanilla != null ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.wooden_slab);
    }

    @Override
    protected legacyconnector.v1_7_10.net.minecraft.item.ItemStack createStackedBlock(int meta) {
        return mcc$vanilla != null ? super.createStackedBlock(meta) : new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.wooden_slab), 2, meta & 7);
    }

    /** The woods by metadata. */
    public static final String[] field_150005_b = {"oak", "spruce", "birch", "jungle", "acacia", "big_oak"};

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        return mcc$vanilla != null || blockIndexInTexture >= 0 || mcc$ownIcon() != null ? super.getIcon(side, meta) : legacyconnector.v1_7_10.net.minecraft.init.Blocks.planks.getIcon(side, meta & 7);
    }

    /** The woods of the mod's time: four up to 1.6.4. */
    private int mcc$woods() {
        return mcc$before17() ? 4 : field_150005_b.length;
    }

    @Override
    public String getFullSlabName(int meta) {
        return getUnlocalizedName() + "." + field_150005_b[meta < 0 || meta >= mcc$woods() ? 0 : meta];
    }

    @Override
    public void getSubBlocks(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        if (mcc$vanilla != null) super.getSubBlocks(item, tab, list);
        else for (int meta = 0, n = mcc$woods(); meta < n; ++meta) list.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta));
    }
}
