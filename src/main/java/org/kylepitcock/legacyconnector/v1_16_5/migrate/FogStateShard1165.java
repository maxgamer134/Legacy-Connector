package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.renderer.RenderStateShard;

/**
 * 1.16's {@code RenderStateShard.FogStateShard}: 1.17's shaders apply the fog and the builder has no fog slot. A render type built with one runs it around
 * its draws through its shader shard ({@link RenderTypes1165}): no fog moves the shader fog start out of reach, black fog turns the fog colour black, a
 * mod's own fog shard runs its setup and clear code.
 */
public class FogStateShard1165 extends RenderStateShard {
    public FogStateShard1165(String name, Runnable setup, Runnable clear) {
        super(name, setup, clear);
    }
}
