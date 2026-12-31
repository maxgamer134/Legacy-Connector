package org.kylebeep.legacyconnector.v1_20_1.migrate;

/** 1.20.1's {@code PressurePlateBlock.Sensitivity}; 1.21.1 reads it from the block set ({@link Plates1201}). */
public enum LegacySensitivity {
    EVERYTHING,
    MOBS
}
