package org.kylebeep.legacyconnector.v1_15_2.world;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimension1152;
import org.kylebeep.legacyconnector.v1_16_5.client.ICloudRenderHandler1165;
import org.kylebeep.legacyconnector.v1_16_5.client.ISkyRenderHandler1165;
import org.kylebeep.legacyconnector.v1_16_5.client.Sky1165;

/** Client side of a 1.15 dimension's own sky and cloud drawing: its handlers are set on the level's effects, where Forge 36's handlers are ({@link Sky1165}). */
public final class RenderHandlers1152 {
    private RenderHandlers1152() {}

    /** Sets what {@code dimension} draws itself on {@code effects}; a null handler leaves the game's drawing. */
    static void apply(LegacyDimension1152 dimension, DimensionSpecialEffects effects) {
        LegacyRenderHandler1152 sky = dimension.getSkyRenderer();
        Sky1165.setSkyRenderHandler(effects, sky == null ? null : (ISkyRenderHandler1165 & Sky1165.Older) (ticks, partialTicks, pose, level, minecraft) -> {
            if (sky instanceof LegacySkyHandler1152 posed) posed.render(ticks, partialTicks, pose, level, minecraft);
            else if (LegacyCallers.writtenFor(sky.getClass()).startsWith("1.15")) sky.render(ticks, partialTicks, level, minecraft);
            else turned(pose, () -> sky.render(ticks, partialTicks, level, minecraft));
        });
        LegacyRenderHandler1152 clouds = dimension.getCloudRenderer();
        Sky1165.setCloudRenderHandler(effects, clouds == null ? null
                : (ICloudRenderHandler1165 & Sky1165.Older) (ticks, partialTicks, pose, level, minecraft, x, y, z) -> clouds.render(ticks, partialTicks, level, minecraft));
    }

    /**
     * Draws with the camera's rotation in the game's own matrix, where 1.14's {@code GameRenderer} had set it up before the sky. 1.15 handed it over
     * ({@link LegacySkyHandler1152}) and 1.21.1 puts it there only after the sky: without it the sky would stand still while the player looks around.
     */
    static void turned(PoseStack pose, Runnable draw) {
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().mul(pose.last().pose());
        RenderSystem.applyModelViewMatrix();
        try {
            draw.run();
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /**
     * A mod set a handler on the dimension of a level the client is in. While the level is made its effects are still the game's own, which other levels
     * share: the handler is set once the dimension's effects are ({@link DimensionEffects1152#of}). The Overworld, the Nether and the End keep the
     * game's effects: a handler a mod gave one of them is set there and draws in that level only.
     */
    public static void changed(LegacyDimension1152 dimension) {
        if (!(dimension.getWorld() instanceof net.minecraft.client.multiplayer.ClientLevel level)) return;
        DimensionSpecialEffects effects = level.effects();
        if (DimensionEffects1152.isOf(effects, dimension)) {
            apply(dimension, effects);
        } else if (!(effects instanceof DimensionEffects1152) && LegacyDimension1152.ofMod(level) == null) {
            apply(dimension, effects);
            Sky1165.onlyIn(Sky1165.getSkyRenderHandler(effects), level);
            Sky1165.onlyIn(Sky1165.getCloudRenderHandler(effects), level);
        }
    }
}
