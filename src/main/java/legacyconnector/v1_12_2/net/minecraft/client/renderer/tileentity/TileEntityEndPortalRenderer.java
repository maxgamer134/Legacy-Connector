package legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity;

import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndPortal;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.core.client.PortalFaces;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2's end portal renderer: the star field on the faces the tile entity shows. The game draws its own portals; this draws a mod's
 * block that keeps the game's tile entity (or one that extends it) and binds no renderer.
 */
public class TileEntityEndPortalRenderer extends TileEntitySpecialRenderer<TileEntityEndPortal> {
    @Override
    public void render(TileEntityEndPortal te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        PortalFaces.draw(RenderContext.pose(), RenderContext.buffers(), mcc$type(), x, y, z, getOffset(), side -> te.shouldRenderFace(EnumFacing.byIndex(side.get3DDataValue())));
    }

    RenderType mcc$type() {
        return net.minecraft.client.renderer.rendertype.RenderTypes.endPortal();
    }

    /** The passes 1.12.2 drew by the squared distance; the game's shader draws all of them. */
    protected int getPasses(double distance) {
        if (distance > 36864.0D) return 1;
        if (distance > 25600.0D) return 3;
        if (distance > 16384.0D) return 5;
        if (distance > 9216.0D) return 7;
        if (distance > 4096.0D) return 9;
        if (distance > 1024.0D) return 11;
        if (distance > 576.0D) return 13;
        return distance > 256.0D ? 14 : 15;
    }

    /** The height of the upper face. */
    protected float getOffset() {
        return 0.75F;
    }
}
