package dev.kosmx.playerAnim.core.data;

/** Stand-in for the tests: the members of playerAnimator 2.0.4 for 1.21.1 that the bridge calls, by their real names and signatures. */
public class KeyframeAnimation implements dev.kosmx.playerAnim.api.IPlayable {
    /** Whether every axis of a moved part is the animation's. */
    public boolean whole;
    public KeyframeAnimation copyOf;

    public AnimationBuilder mutableCopy() {
        AnimationBuilder b = new AnimationBuilder();
        b.from = this;
        return b;
    }

    public static class AnimationBuilder {
        private KeyframeAnimation from;
        private boolean whole;

        public AnimationBuilder fullyEnableParts() {
            whole = true;
            return this;
        }

        public KeyframeAnimation build() {
            KeyframeAnimation k = new KeyframeAnimation();
            k.copyOf = from;
            k.whole = whole;
            return k;
        }
    }
}
