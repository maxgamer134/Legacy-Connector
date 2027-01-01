package net.irisshaders.batchedentityrendering.impl;

/** Stands in for the interface of Iris's batching buffer source: the same name and methods. */
public interface Groupable {
    void startGroup();

    boolean maybeStartGroup();

    void endGroup();
}
