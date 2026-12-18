package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.renderer.RenderStateShard;

/**
 * 1.16's {@code RenderStateShard.AlphaStateShard} (the alpha test cut-off): 1.17 moved the alpha test into the shaders, so the shard itself does nothing;
 * a render type built with it picks a shader that discards below a matching threshold ({@link RenderTypes1165}).
 */
public class AlphaStateShard1165 extends RenderStateShard {
    final float cutoff;

    public AlphaStateShard1165(float cutoff) {
        super("alpha", () -> {}, () -> {});
        this.cutoff = cutoff;
    }
}
