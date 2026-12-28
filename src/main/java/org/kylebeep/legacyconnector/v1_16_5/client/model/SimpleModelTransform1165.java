package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableMap;
import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.dispatch.ModelState;

/**
 * Forge 36's {@code SimpleModelTransform} (Forge 37 renamed it {@code SimpleModelState}, Forge 41 dropped its part map): a root transformation and one
 * transformation per part. NeoForge's {@code SimpleModelState} has no part map, so this stays a class of its own.
 */
public final class SimpleModelTransform1165 implements ModelState, PartTransforms1165 {
    public static final SimpleModelTransform1165 IDENTITY = new SimpleModelTransform1165(Transformation.identity());

    private final ImmutableMap<?, Transformation> map;
    private final Transformation base;

    public SimpleModelTransform1165(ImmutableMap<?, Transformation> map) {
        this(map, Transformation.identity());
    }

    public SimpleModelTransform1165(Transformation base) {
        this(ImmutableMap.of(), base);
    }

    public SimpleModelTransform1165(ImmutableMap<?, Transformation> map, Transformation base) {
        this.map = map;
        this.base = base;
    }

    @Override
    public Transformation getRotation() {
        return base;
    }

    @Override
    public Transformation getPartTransformation(Object part) {
        Transformation t = map.get(part);
        return t != null ? t : Transformation.identity();
    }
}
