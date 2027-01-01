package net.irisshaders.batchedentityrendering.impl;

/** Stand-in for the interface Iris gives the game's render types. */
public interface BlendingStateHolder {
    TransparencyType getTransparencyType();

    void setTransparencyType(TransparencyType transparencyType);
}
