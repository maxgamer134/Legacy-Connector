package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo;

/** The 1.7.10 stone slab, for a mod's slab built on it: eight kinds by metadata; the game's own is the modern block. */
public class BlockStoneSlab extends BlockSlab {
    public BlockStoneSlab(VanillaInfo info) {
        super(info);
    }

    public static final String[] field_150006_b = {"stone", "sand", "wood", "cobble", "brick", "smoothStoneBrick", "netherBrick", "quartz"};
    private IIcon field_150007_M;

    public BlockStoneSlab(boolean doubleSlab) {
        super(doubleSlab, Material.rock);
        setCreativeTab(CreativeTabs.tabBlock);
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        if (mcc$vanilla != null) return super.getIcon(side, meta);
        int kind = meta & 7;
        if (isFullBlock && (meta & 8) != 0) side = 1; // the seamless double slab
        return switch (kind) {
            case 1 -> Blocks.sandstone.getIcon(side, 0);
            case 2 -> Blocks.planks.getIcon(side, 0);
            case 3 -> Blocks.cobblestone.getIcon(side, 0);
            case 4 -> Blocks.brick_block.getIcon(side, 0);
            case 5 -> Blocks.stonebrick.getIcon(side, 0);
            case 6 -> Blocks.nether_brick.getIcon(1, 0);
            case 7 -> Blocks.quartz_block.getIcon(side, 0);
            // a 1.4.7 mod's registers no icons: its class drew the game's own tiles
            default -> blockIcon == null ? mcc$vanillaIcon(side == 0 || side == 1 ? "stone_slab_top" : "stone_slab_side") : side == 0 || side == 1 ? blockIcon : field_150007_M;
        };
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerBlockIcons(register);
            return;
        }
        blockIcon = register.registerIcon("stone_slab_top");
        field_150007_M = register.registerIcon("stone_slab_side");
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return mcc$vanilla != null ? super.getItemDropped(meta, random, fortune) : Item.getItemFromBlock(Blocks.stone_slab);
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(Blocks.stone_slab), 2, meta & 7);
    }

    /** The name with the kind behind it ({@code tile.stoneSlab.brick}). */
    @Override
    public String getFullSlabName(int meta) {
        if (meta < 0 || meta >= field_150006_b.length) meta = 0;
        return super.getUnlocalizedName() + "." + field_150006_b[meta];
    }

    /** Every kind but the old wooden one; the double slab lists nothing. */
    @Override
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        if (item == Item.getItemFromBlock(Blocks.double_stone_slab)) return;
        for (int kind = 0; kind <= 7; ++kind) {
            if (kind != 2) list.add(new ItemStack(item, 1, kind));
        }
    }
}
