package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;

/** Forge 1.12.2: the movement of one joint, by time. */
public interface IJointClip {
    TRSRTransformation apply(float time);
}
