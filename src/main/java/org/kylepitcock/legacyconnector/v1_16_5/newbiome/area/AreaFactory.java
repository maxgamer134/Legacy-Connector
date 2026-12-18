package org.kylepitcock.legacyconnector.v1_16_5.newbiome.area;

/** 1.16's {@code AreaFactory}: makes the area of one layer stack. */
@FunctionalInterface
public interface AreaFactory<A extends Area> {
    A make();
}
