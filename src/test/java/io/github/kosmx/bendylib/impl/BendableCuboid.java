package io.github.kosmx.bendylib.impl;

/** Stand-in for the tests: the members of bendy-lib 4.0.0 that the bridge calls, by their real names and signatures. */
public class BendableCuboid {
    private final float axis, angle;

    public BendableCuboid(float axis, float angle) {
        this.axis = axis;
        this.angle = angle;
    }

    public float getBendAxis() {
        return axis;
    }

    public float getBend() {
        return angle;
    }
}
