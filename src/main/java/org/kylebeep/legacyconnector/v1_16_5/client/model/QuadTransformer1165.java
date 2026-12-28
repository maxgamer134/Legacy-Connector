package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.mojang.math.Transformation;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.QuadTransformers;

/** Forge 36's {@code QuadTransformer} (NeoForge: {@link QuadTransformers#applying}): quads moved by a transformation, positions and normals. */
public class QuadTransformer1165 {
    private final IQuadTransformer transformer;

    public QuadTransformer1165(Transformation transform) {
        this.transformer = QuadTransformers.applying(transform);
    }

    public BakedQuad processOne(BakedQuad input) {
        return transformer.process(input);
    }

    public BakedQuad processOneInPlace(BakedQuad input) {
        transformer.processInPlace(input);
        return input;
    }

    public List<BakedQuad> processMany(List<BakedQuad> inputs) {
        return transformer.process(inputs);
    }

    public void processManyInPlace(List<BakedQuad> inputs) {
        transformer.processInPlace(inputs);
    }
}
