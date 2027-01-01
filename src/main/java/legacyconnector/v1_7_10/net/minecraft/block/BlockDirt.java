package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Dirt: metadata 0 dirt, 1 coarse dirt (drops as dirt), 2 podzol. */
public class BlockDirt extends Block {
    public static final String[] field_150009_a = {"default", "default", "podzol"};

    public BlockDirt(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockDirt() {
        super(Material.ground);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock);
    }

    @Override
    public int damageDropped(int meta) {
        return 0; // 1.7.10: coarse dirt and podzol drop plain dirt
    }

    @Override
    public void getSubBlocks(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, List list) {
        if (mcc$before17()) { // podzol came with 1.7
            super.getSubBlocks(item, tab, list);
            return;
        }
        list.add(new ItemStack(this, 1, 0));
        list.add(new ItemStack(this, 1, 2));
    }

    /** {@code func_149643_k}: the pick-block damage (coarse dirt picks as plain dirt). */
    @Override
    public int getDamageValue(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$before17()) return super.getDamageValue(world, x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        return meta == 1 ? 0 : meta;
    }

    // ------------------------------------------------------------------ what a mod's dirt inherits

    /** Podzol's top and side. */
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon field_150008_b, field_150010_M;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        super.registerBlockIcons(register);
        if (mcc$vanilla != null || mcc$before17()) return; // without podzol's icons both getIcon answer the block's own
        field_150008_b = register.registerIcon(getTextureName() + "_podzol_top");
        field_150010_M = register.registerIcon(getTextureName() + "_podzol_side");
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$vanilla != null || blockIndexInTexture >= 0 || meta != 2 || side == 0 || field_150008_b == null) return super.getIcon(side, meta);
        return side == 1 ? field_150008_b : field_150010_M;
    }

    /** Podzol under snow has the side of snowed grass, and under dirt or grass that of plain dirt. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla != null || blockIndexInTexture >= 0 || field_150008_b == null) return super.getIcon(world, x, y, z, side);
        if (world.getBlockMetadata(x, y, z) == 2) {
            if (side == 1) return field_150008_b;
            if (side != 0) {
                Block above = world.getBlock(x, y + 1, z);
                if (above.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.snow || above.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.craftedSnow) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass.getIcon(world, x, y, z, side);
                if (above != legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt && above != legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass) return field_150010_M;
            }
        }
        return blockIcon;
    }

    /** Coarse dirt taken with Silk Touch is plain dirt. */
    @Override
    protected legacyconnector.v1_7_10.net.minecraft.item.ItemStack createStackedBlock(int meta) {
        return super.createStackedBlock(mcc$vanilla == null && meta == 1 && !mcc$before17() ? 0 : meta);
    }
}
