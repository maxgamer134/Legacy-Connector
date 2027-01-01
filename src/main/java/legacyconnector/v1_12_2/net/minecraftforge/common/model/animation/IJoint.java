package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelPart;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;

/** Forge 1.12.2: a joint of a model, the part a model state is asked about when the model is baked. */
public interface IJoint extends IModelPart {
    TRSRTransformation getInvBindPose();

    Optional<? extends IJoint> getParent();
}
