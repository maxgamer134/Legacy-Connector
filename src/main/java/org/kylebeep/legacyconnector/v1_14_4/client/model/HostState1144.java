package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.mojang.math.Transformation;
import java.util.Optional;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import org.kylebeep.legacyconnector.v1_16_5.client.model.PartTransforms1165;

/** A Minecraft model state that answers from a Forge 28 one ({@code ISprite} with Forge's {@code getState()}). */
public interface HostState1144 extends ModelState, PartTransforms1165 {
    IModelState1144 getState();

    @Override
    default Transformation getRotation() {
        return States1144.toModern(States1144.apply(getState(), Optional.empty()).orElse(null));
    }

    @Override
    default Transformation getPartTransformation(Object part) {
        return States1144.toModern(States1144.applyPart(getState(), part).orElse(null));
    }
}
