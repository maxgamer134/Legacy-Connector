package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * 1.7.10 {@code BlockLeavesBase}: leaves are never opaque cubes, so they render cut out and do not hide the faces of
 * their neighbours. {@code field_150121_P} is the fancy-graphics flag: the game switches it on for its own
 * two leaves ({@code RenderGlobal.loadRenderers}), a mod's keep what their constructor was given, and {@code BlockLeaves()} gives false.
 */
public class BlockLeavesBase extends legacyconnector.v1_7_10.net.minecraft.block.Block {
    protected boolean field_150121_P;

    public BlockLeavesBase(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.field_150121_P = true;
    }

    protected BlockLeavesBase(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    protected BlockLeavesBase(legacyconnector.v1_7_10.net.minecraft.block.material.Material p0, boolean p1) {
        this(p0);
        this.field_150121_P = p1;
    }

    /** Puts the flag, as the mod's own handler would. */
    public void mcc$tellGraphics(boolean fancy) {
        this.field_150121_P = fancy;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean shouldSideBeRendered(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (!field_150121_P && world.getBlock(x, y, z) == this) return false;
        return super.shouldSideBeRendered(world, x, y, z, side);
    }
}
