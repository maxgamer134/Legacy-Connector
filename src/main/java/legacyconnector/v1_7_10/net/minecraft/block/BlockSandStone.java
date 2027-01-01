package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** Sandstone (1.7.10 {@code BlockSandStone}): metadata 0 plain, 1 chiseled, 2 smooth; one top and one bottom texture for all three. */
public class BlockSandStone extends Block {
    /** What the kinds are called, and what their textures are. */
    public static final String[] field_150157_a = {"default", "chiseled", "smooth"};
    private static final String[] field_150156_b = {"normal", "carved", "smooth"};
    private IIcon[] field_150158_M;
    private IIcon field_150159_N;
    private IIcon field_150160_O;

    public BlockSandStone(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public BlockSandStone() {
        super(Material.rock);
        setCreativeTab(CreativeTabs.tabBlock);
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        if (field_150158_M == null || mcc$vanilla != null) return super.getIcon(side, meta); // a vanilla wrapper keeps the vanilla rule; the fields filled for it (VanillaIconFields) are only for mods that read them
        if (side == 1 || side == 0 && (meta == 1 || meta == 2)) return field_150159_N;
        if (side == 0) return field_150160_O;
        if (meta < 0 || meta >= field_150158_M.length) meta = 0;
        return field_150158_M[meta];
    }

    @Override
    public int damageDropped(int meta) {
        return meta;
    }

    @Override
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item, 1, 0));
        list.add(new ItemStack(item, 1, 1));
        list.add(new ItemStack(item, 1, 2));
    }

    @Override
    public void mcc$fillMissingVanillaIcons() {
        field_150158_M = mcc$fillIcons(field_150158_M, "sandstone_normal", "sandstone_carved", "sandstone_smooth");
        if (field_150159_N == null) field_150159_N = mcc$vanillaIcon("sandstone_top");
        if (field_150160_O == null) field_150160_O = mcc$vanillaIcon("sandstone_bottom");
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        field_150158_M = new IIcon[field_150156_b.length];
        for (int i = 0; i < field_150158_M.length; i++) field_150158_M[i] = register.registerIcon(getTextureName() + "_" + field_150156_b[i]);
        field_150159_N = register.registerIcon(getTextureName() + "_top");
        field_150160_O = register.registerIcon(getTextureName() + "_bottom");
    }
}
