package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;

/** Forge 1.12.2's plain joint clips. */
public final class JointClips {
    public enum IdentityJointClip implements IJointClip {
        INSTANCE;

        @Override
        public TRSRTransformation apply(float time) {
            return TRSRTransformation.identity();
        }
    }

    public static class NodeJointClip implements IJointClip {
        private final IJoint child;
        private final IClip clip;

        public NodeJointClip(IJoint joint, IClip clip) {
            this.child = joint;
            this.clip = clip;
        }

        @Override
        public TRSRTransformation apply(float time) {
            return clip.apply(child).apply(time);
        }
    }
}
