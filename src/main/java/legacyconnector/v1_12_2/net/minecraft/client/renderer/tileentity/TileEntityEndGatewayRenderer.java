package legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity;

import net.minecraft.client.renderer.rendertype.RenderType;

/** 1.12.2's end gateway renderer: the star field on the whole block. The beam of a gateway that is new or was just used is not drawn. */
public class TileEntityEndGatewayRenderer extends TileEntityEndPortalRenderer {
    @Override
    RenderType mcc$type() {
        return net.minecraft.client.renderer.rendertype.RenderTypes.endGateway();
    }

    @Override
    protected int getPasses(double distance) {
        return super.getPasses(distance) + 1;
    }

    @Override
    protected float getOffset() {
        return 1.0F;
    }
}
