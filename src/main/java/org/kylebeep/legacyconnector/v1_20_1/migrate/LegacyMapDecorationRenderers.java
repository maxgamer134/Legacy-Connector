package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.MapDecorationTextureManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.client.gui.map.RegisterMapDecorationRenderersEvent;
import org.joml.Matrix4f;

import java.util.Optional;

/**
 * Client side of {@link MapDecorations1201}: each type registered for a legacy subclass gets a NeoForge map decoration renderer that asks the
 * decoration's Forge {@code render(int)} (1.20.1 called it from the map renderer's loop: true means the mod drew it). When the mod answers false, the icon of
 * its legacy type is drawn as vanilla draws it.
 */
public final class LegacyMapDecorationRenderers {
    private LegacyMapDecorationRenderers() {}

    public static void register(RegisterMapDecorationRenderersEvent e) {
        for (var entry : MapDecorations1201.registered().entrySet()) {
            var type = BuiltInRegistries.MAP_DECORATION_TYPE.getValue(entry.getKey());
            if (type == null) continue;
            LegacyMapDecorationType legacyType = (LegacyMapDecorationType) entry.getValue()[1];
            e.register(type, (decoration, pose, buffers, data, textures, inFrame, light, index) -> render(decoration, legacyType, pose, buffers, textures, light, index));
        }
        // a type a mod added to the enum: its hook (render(int)) draws; without one the red X stands in (the constant has no icon in the 1.21.1 atlas)
        for (var entry : MapDecorations1201.extensions().entrySet()) {
            var type = BuiltInRegistries.MAP_DECORATION_TYPE.getValue(entry.getKey());
            if (type == null) continue;
            e.register(type, (decoration, pose, buffers, data, textures, inFrame, light, index) -> render(decoration, LegacyMapDecorationType.RED_X, pose, buffers, textures, light, index));
        }
    }

    private static boolean render(MapDecoration decoration, LegacyMapDecorationType legacyType, PoseStack pose, MultiBufferSource buffers,
                                  MapDecorationTextureManager textures, int light, int index) {
        try {
            if ((Object) decoration instanceof LegacyDecorationRender r && r.render(index)) return true;
        } catch (RuntimeException | LinkageError e) {
            // the mod's hook failed: its icon is drawn as a vanilla one
        }
        drawVanilla(new MapDecoration(legacyType.holder(), decoration.x(), decoration.y(), decoration.rot(), decoration.name()), pose, buffers, textures, light, index);
        return true;
    }

    /** MapRenderer.MapInstance.draw's icon and name of one decoration. */
    private static void drawVanilla(MapDecoration d, PoseStack pose, MultiBufferSource buffers, MapDecorationTextureManager textures, int light, int k) {
        pose.pushPose();
        pose.translate(d.x() / 2.0F + 64.0F, d.y() / 2.0F + 64.0F, -0.02F);
        pose.mulPose(Axis.ZP.rotationDegrees(d.rot() * 360 / 16.0F));
        pose.scale(4.0F, 4.0F, 3.0F);
        pose.translate(-0.125F, 0.125F, 0.0F);
        Matrix4f m = pose.last().pose();
        TextureAtlasSprite s = textures.get(d);
        VertexConsumer v = buffers.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.text(s.atlasLocation()));
        v.addVertex(m, -1.0F, 1.0F, k * -0.001F).setColor(-1).setUv(s.getU0(), s.getV0()).setLight(light);
        v.addVertex(m, 1.0F, 1.0F, k * -0.001F).setColor(-1).setUv(s.getU1(), s.getV0()).setLight(light);
        v.addVertex(m, 1.0F, -1.0F, k * -0.001F).setColor(-1).setUv(s.getU1(), s.getV1()).setLight(light);
        v.addVertex(m, -1.0F, -1.0F, k * -0.001F).setColor(-1).setUv(s.getU0(), s.getV1()).setLight(light);
        pose.popPose();
        Optional<Component> name = d.name();
        if (name.isPresent()) {
            Font font = Minecraft.getInstance().font;
            float w = font.width(name.get());
            float scale = Mth.clamp(25.0F / w, 0.0F, 6.0F / 9.0F);
            pose.pushPose();
            pose.translate(d.x() / 2.0F + 64.0F - w * scale / 2.0F, d.y() / 2.0F + 64.0F + 4.0F, -0.025F);
            pose.scale(scale, scale, 1.0F);
            pose.translate(0.0F, 0.0F, -0.1F);
            font.drawInBatch(name.get(), 0.0F, 0.0F, -1, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, Integer.MIN_VALUE, light);
            pose.popPose();
        }
    }
}
