package legacyconnector.v1_7_10.net.minecraft.block;

/** The enchanting table block; custom tables subclass it (their tile entity and GUI are the mod's own). */
public class BlockEnchantmentTable extends BlockContainer {
    public BlockEnchantmentTable(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockEnchantmentTable(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    public BlockEnchantmentTable() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.75F, 1.0F);
        setLightOpacity(0);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
    }

    /** Letters fly in from the bookshelves two blocks away, unless something stands between. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$games()) {
            super.randomDisplayTick(world, x, y, z, random); // the game's own block shows its own
            return;
        }
        for (int sx = x - 2; sx <= x + 2; ++sx) {
            for (int sz = z - 2; sz <= z + 2; ++sz) {
                if (sx > x - 2 && sx < x + 2 && sz == z - 1) sz = z + 2;
                if (random.nextInt(16) != 0) continue;
                for (int sy = y; sy <= y + 1; ++sy) {
                    if (world.getBlock(sx, sy, sz) != legacyconnector.v1_7_10.net.minecraft.init.Blocks.bookshelf) continue;
                    if (!world.isAirBlock((sx - x) / 2 + x, sy, (sz - z) / 2 + z)) break;
                    world.spawnParticle("enchantmenttable", x + 0.5D, y + 2.0D, z + 0.5D, sx - x + random.nextFloat() - 0.5D, sy - y - random.nextFloat() - 1.0F,
                            sz - z + random.nextFloat() - 0.5D);
                }
            }
        }
    }

    /** {@code field_149950_a} and {@code field_149949_b}. */
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$top, mcc$bottom;

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$games() ? own : new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable();
    }

    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side,
            float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable tile) {
            player.displayGUIEnchantment(x, y, z, tile.func_145921_b() ? tile.func_145919_a() : null);
        }
        return true;
    }

    /** A renamed table hands its name to the tile entity. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (!mcc$games() && stack != null && stack.hasDisplayName()
                && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable tile) tile.func_145920_a(stack.getDisplayName());
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$games() || blockIndexInTexture >= 0 || mcc$top == null) return super.getIcon(side, meta);
        return side == 0 ? mcc$bottom : side == 1 ? mcc$top : blockIcon;
    }

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$games()) {
            super.registerBlockIcons(register);
            return;
        }
        blockIcon = register.registerIcon(getTextureName() + "_side");
        mcc$top = register.registerIcon(getTextureName() + "_top");
        mcc$bottom = register.registerIcon(getTextureName() + "_bottom");
    }
}
