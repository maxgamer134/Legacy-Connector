package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;

/**
 * 1.16's {@code ColorableListModel} (MCP {@code AbstractTropicalFishModel}): a list model whose parts are drawn tinted by the color the renderer sets
 * before drawing ({@code setColor(r, g, b)}: the tropical fish's body and pattern colors). 1.17 replaced it with hierarchical colorable models; mods
 * still extend it with their own parts (built with 1.16's {@code ModelRenderer}, see {@code Parts1165}).
 */
public abstract class ColorableListModel1165<E extends Entity> extends ListModel<E> {
    private float r = 1.0F;
    private float g = 1.0F;
    private float b = 1.0F;

    protected ColorableListModel1165() {
        super();
    }

    /** 1.16's {@code setColor(r, g, b)}. */
    public void setColor(float red, float green, float blue) {
        this.r = red;
        this.g = green;
        this.b = blue;
    }

    /** 1.16's {@code Model.accept(ModelRenderer)}: a new part registered itself with its model; 1.21.1 keeps nothing per model. */
    public void accept(ModelPart part) {
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color) {
        super.renderToBuffer(pose, consumer, light, overlay, ARGB.ARGB32.multiply(color, ARGB.ARGB32.colorFromFloat(1.0F, r, g, b)));
    }
}
