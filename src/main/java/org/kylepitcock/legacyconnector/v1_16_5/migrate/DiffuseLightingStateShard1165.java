package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.renderer.RenderStateShard;

/**
 * 1.16's {@code RenderStateShard.DiffuseLightingStateShard}: 1.17's shaders light by themselves, so the shard does nothing; a render type built without
 * the lightmap picks a shader with or without the directional light by it ({@link RenderTypes1165}).
 */
public class DiffuseLightingStateShard1165 extends RenderStateShard {
    final boolean enabled;

    public DiffuseLightingStateShard1165(boolean enabled) {
        super("diffuse_lighting", () -> {}, () -> {});
        this.enabled = enabled;
    }
}
