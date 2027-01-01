package legacyconnector.v1_7_10.net.minecraft.block;

/** The beacon block; its beam and levels are the tile entity's. */
public class BlockBeacon extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
    public BlockBeacon(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockBeacon(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabMisc);
        setHardness(3.0F);
    }

    public BlockBeacon() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.glass);
    }

    /** A renamed beacon hands its name to the tile entity. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one passed the call on
        if (stack != null && stack.hasDisplayName()
                && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon beacon) beacon.func_145999_a(stack.getDisplayName());
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$games() ? own : new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon();
    }

    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side,
            float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon tile) player.func_146104_a(tile);
        return true;
    }
}
