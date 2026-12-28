package org.kylebeep.legacyconnector.v1_13_2.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import org.kylebeep.legacyconnector.v1_13_2.migrate.EffectIcon1132;

/**
 * Draws a 1.13.2 mod effect's icon as {@code InventoryEffectRenderer} and {@code GuiIngame} did: with the inventory texture bound the effect is asked whether it
 * has an icon and which (mods bind their own texture in either method), then the cell is drawn from what is bound, 198 pixels down, 18 by 18.
 */
public final class EffectIcons1132 {
    private static final Identifier INVENTORY = Identifier.withDefaultNamespace("textures/gui/container/inventory.png");

    private EffectIcons1132() {}

    public static void draw(MobEffect effect, GuiGraphicsExtractor graphics, int x, int y, float alpha) {
        var textures = Minecraft.getInstance().getTextureManager();
        int inventory = textures.getTexture(INVENTORY).getId();
        RenderSystem.setShaderTexture(0, INVENTORY);
        if (!EffectIcon1132.hasIcon(effect)) return;
        int cell = EffectIcon1132.index(effect);
        int bound = RenderSystem.getShaderTexture(0);
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        RenderSystem.enableBlend();
        try {
            if (bound == inventory) {
                // the cells of the vanilla texture are sprites now
                MobEffect vanilla = EffectIcon1132.vanillaAt(cell);
                if (vanilla != null) {
                    graphics.blit(x, y, 0, 18, 18, Minecraft.getInstance().getMobEffectTextures().get(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(vanilla)));
                }
                return;
            }
            float u = cell % 12 * 18 / 256.0F;
            float v = (198 + cell / 12 * 18) / 256.0F;
            cell(graphics, bound, x, y, u, v);
        } finally {
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
    }

    /** The cell of a texture known by its GL name only (a mod binds textures the texture manager does not name). */
    private static void cell(GuiGraphicsExtractor graphics, int texture, int x, int y, float u, float v) {
        float size = 18 / 256.0F;
        graphics.flush();
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
        var pose = graphics.pose().last().pose();
        var buffer = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(pose, x, y, 0).setUv(u, v);
        buffer.addVertex(pose, x, y + 18, 0).setUv(u, v + size);
        buffer.addVertex(pose, x + 18, y + 18, 0).setUv(u + size, v + size);
        buffer.addVertex(pose, x + 18, y, 0).setUv(u + size, v);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
}
