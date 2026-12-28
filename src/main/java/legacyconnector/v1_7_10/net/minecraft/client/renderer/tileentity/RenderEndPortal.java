package legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity;

import java.nio.FloatBuffer;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEndPortal;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Direction;
import org.kylebeep.legacyconnector.core.client.PortalFaces;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10's end portal renderer: the star field on one face, seen from above, three quarters up the block. The game draws its own portals; this draws those
 * of mods, whose portal blocks mostly keep the game's tile entity.
 */
public class RenderEndPortal extends TileEntitySpecialRenderer {
    private static final ResourceLocation field_147529_c = new ResourceLocation("textures/environment/end_sky.png");
    private static final ResourceLocation field_147526_d = new ResourceLocation("textures/entity/end_portal.png");
    private static final Random field_147527_e = new Random(31100L);
    FloatBuffer field_147528_b = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();

    public void renderTileEntityAt(TileEntityEndPortal portal, double x, double y, double z, float partialTicks) {
        PortalFaces.draw(RenderContext.pose(), RenderContext.buffers(), net.minecraft.client.renderer.rendertype.RenderTypes.endPortal(), x, y, z, 0.75F, side -> side == Direction.UP);
    }

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
        renderTileEntityAt((TileEntityEndPortal) te, x, y, z, partialTicks);
    }
}
