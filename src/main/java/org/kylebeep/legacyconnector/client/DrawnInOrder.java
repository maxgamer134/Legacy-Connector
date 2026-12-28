package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlas;

/**
 * The game's two blending item render types without their sorting. 1.12.2's RenderItem wrote a model's quads into one buffer and drew them in that
 * order; the modern types sort the quads by the distance of their middles first. A model that lays a see-through face closely over an opaque one (Forge's
 * dynamic bucket: the whole bucket, the fluid a hair in front, the cover) relies on its order: sorted, a strip of the fluid was drawn before the bucket
 * behind it, blended with the world and then kept the bucket out by its depth, so the world showed through the fluid.
 */
public final class DrawnInOrder extends RenderStateShard {
    private static final RenderType ITEM = RenderType.create("legacyconnector_item_in_order", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            blended(RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER).setOutputState(ITEM_ENTITY_TARGET).setWriteMaskState(COLOR_DEPTH_WRITE).createCompositeState(true));
    private static final RenderType CULL = RenderType.create("legacyconnector_item_cull_in_order", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            blended(RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER).createCompositeState(true));

    private DrawnInOrder() {
        super("legacyconnector_drawn_in_order", () -> {}, () -> {});
    }

    private static RenderType.CompositeState.CompositeStateBuilder blended(ShaderStateShard shader) {
        return RenderType.CompositeState.builder().setShaderState(shader).setTextureState(new TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY);
    }

    /** {@code type}, or its twin that keeps the order when it is one of the two sorted item types. */
    public static RenderType of(RenderType type) {
        if (type == Sheets.translucentItemSheet()) return ITEM;
        return type == Sheets.translucentCullBlockSheet() ? CULL : type;
    }

    /** What {@code drawn} is compared with to find out whether it is the game's see-through item sheet: itself when it is that sheet's twin. */
    public static RenderType itemSheet(RenderType drawn, RenderType sheet) {
        return drawn == ITEM ? drawn : sheet;
    }

    /** {@link #of(RenderType)} for each type (the same list when none is sorted). */
    public static List<RenderType> of(List<RenderType> types) {
        List<RenderType> out = null;
        for (int i = 0; i < types.size(); i++) {
            RenderType kept = of(types.get(i));
            if (kept == types.get(i)) continue;
            if (out == null) out = new ArrayList<>(types);
            out.set(i, kept);
        }
        return out == null ? types : out;
    }
}
