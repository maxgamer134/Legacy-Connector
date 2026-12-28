package org.kylebeep.legacyconnector.v1_18_2.client.model;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.dispatch.ModelState;

/**
 * Forge 36 to 40's {@code net.minecraftforge.client.model.CompositeModelState} (removed in Forge 41): two model states applied one after the other,
 * the first one's rotation composed with the second's; UV lock when either asks for it unless given.
 */
public final class CompositeModelState1182 implements ModelState {
    private final ModelState first;
    private final ModelState second;
    private final boolean uvLock;

    public CompositeModelState1182(ModelState first, ModelState second) {
        this(first, second, first.isUvLocked() || second.isUvLocked());
    }

    public CompositeModelState1182(ModelState first, ModelState second, boolean uvLock) {
        this.first = first;
        this.second = second;
        this.uvLock = uvLock;
    }

    @Override
    public Transformation getRotation() {
        return first.getRotation().compose(second.getRotation());
    }

    @Override
    public boolean isUvLocked() {
        return uvLock;
    }
}
