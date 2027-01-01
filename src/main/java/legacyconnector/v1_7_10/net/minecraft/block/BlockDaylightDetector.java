package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDaylightDetector;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10's daylight sensor for mods that extend it (an inverted sensor): six pixels high, a top and a side icon, and a tile entity that sets the metadata
 * to the signal it gives. The wrapper of the game's own sensor ({@code mcc$vanilla}) answers from the modern block, which works itself out.
 */
public class BlockDaylightDetector extends BlockContainer {
    /** The top icon, then the one of every other side. */
    private IIcon[] field_149958_a;

    public BlockDaylightDetector(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockDaylightDetector(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        field_149958_a = new IIcon[2];
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.375F, 1.0F);
        setCreativeTab(CreativeTabs.tabRedstone);
    }

    public BlockDaylightDetector() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.375F, 1.0F);
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return mcc$games() ? super.isProvidingWeakPower(world, x, y, z, side) : world.getBlockMetadata(x, y, z);
    }

    @Override
    public boolean canProvidePower() {
        return !mcc$games() || super.canProvidePower();
    }

    /** Sets the signal from the sky light and the sun's height; the tile entity asks once a second. The game's own sensor does this itself. */
    public void func_149957_e(World world, int x, int y, int z) {
        if (mcc$games() || World.mcc$get$provider(world).hasNoSky) return;
        int meta = world.getBlockMetadata(x, y, z);
        int light = world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) - World.mcc$get$skylightSubtracted(world);
        int signal = mcc$power(light, world.getCelestialAngleRadians(1.0F));
        if (meta != signal) world.setBlockMetadataWithNotify(x, y, z, signal, 3);
    }

    /** The signal for that much sky light and the sun at that angle, which is drawn a fifth of the way to noon. */
    static int mcc$power(int light, float sun) {
        sun += ((sun < (float) Math.PI ? 0.0F : (float) Math.PI * 2.0F) - sun) * 0.2F;
        return Math.max(0, Math.min(15, Math.round(light * MathHelper.cos(sun))));
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$games() ? own : new TileEntityDaylightDetector();
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return mcc$games() ? super.getIcon(side, meta) : field_149958_a[side == 1 ? 0 : 1];
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        if (field_149958_a == null) field_149958_a = new IIcon[2];
        field_149958_a[0] = register.registerIcon(getTextureName() + "_top");
        field_149958_a[1] = register.registerIcon(getTextureName() + "_side");
    }
}
