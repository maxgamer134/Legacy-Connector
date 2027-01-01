package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.world.World;

/** The plain rail: can curve; a redstone change next to a T-junction flips its curve. */
public class BlockRail extends BlockRailBase {
    public BlockRail(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockRail() {
        super(false);
    }

    /** Up to 1.4.7 this class was the base of every rail: the flag says that it cannot curve (1.5 moved it to {@link BlockRailBase}). */
    protected BlockRail(boolean powered) {
        super(powered);
    }

    @Override
    protected void onRedstoneSignal(World world, int x, int y, int z, int meta, int shape, Block neighbor) {
        if (neighbor.canProvidePower() && new Rail(world, x, y, z).countAdjacentRails() == 3) refreshTrackShape(world, x, y, z, false);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        if (mcc$ownIcon() == null && mcc$vanilla != null) return mcc$vanillaIcon(meta >= 6 ? "rail_normal_turned" : "rail_normal");
        // 1.4.7: the tile given to the constructor; the turned one of a rail that curves is a row above it
        var sheet = mcc$sheetTile(!isPowered && meta >= 6 ? -16 : 0);
        return sheet != null ? sheet : blockIcon;
    }
}
