package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * Generated shell of the 1.7.10 class {@code net.minecraft.block.BlockSand}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour. Vanilla-specific logic is not ported yet.
 * Regenerate with tools/gen_vanilla_shims.py; replace with a hand-written class to add behaviour.
 */
public class BlockSand extends legacyconnector.v1_7_10.net.minecraft.block.BlockFalling {
    public BlockSand(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockSand(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    public BlockSand() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.sand);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock);
    }

    @Override
    public int damageDropped(int meta) {
        return mcc$before17() ? super.damageDropped(meta) : meta; // up to 1.6.4 there was one sand: none of the methods below
    }

    // ------------------------------------------------------------------ what a mod's sand inherits
    /** Sand and red sand, one pair for every sand. */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon sandIcon, redSandIcon;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null || mcc$before17()) {
            super.registerBlockIcons(register);
            return;
        }
        sandIcon = register.registerIcon("sand");
        redSandIcon = register.registerIcon("red_sand");
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$vanilla != null || blockIndexInTexture >= 0 || mcc$before17() || mcc$ownIcon() != null) return super.getIcon(side, meta);
        legacyconnector.v1_7_10.net.minecraft.util.IIcon icon = meta == 1 ? redSandIcon : sandIcon;
        return icon != null ? icon : mcc$vanillaIcon(meta == 1 ? "red_sand" : "sand");
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.block.material.MapColor getMapColor(int meta) {
        return mcc$vanilla != null || mcc$before17() ? super.getMapColor(meta) : meta == 1 ? legacyconnector.v1_7_10.net.minecraft.block.material.MapColor.dirtColor : legacyconnector.v1_7_10.net.minecraft.block.material.MapColor.sandColor;
    }

    @Override
    public void getSubBlocks(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        if (mcc$vanilla != null || mcc$before17()) super.getSubBlocks(item, tab, list);
        else for (int meta = 0; meta < 2; ++meta) list.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta));
    }
}
