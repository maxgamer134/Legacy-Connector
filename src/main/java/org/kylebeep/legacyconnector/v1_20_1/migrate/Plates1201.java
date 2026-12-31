package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.state.properties.BlockSetType;

/**
 * Up to 1.20.1 a pressure plate was told what presses it ({@code Sensitivity.EVERYTHING} or {@code MOBS}) beside its block set; 1.21.1 reads it from the
 * set. A plate whose own word differs from its set's gets a copy of the set that says what the mod said; name and sounds stay.
 */
public final class Plates1201 {
    private Plates1201() {}

    private static final Map<BlockSetType, BlockSetType> TURNED = new ConcurrentHashMap<>();

    public static BlockSetType setOf(LegacySensitivity sensitivity, BlockSetType set) {
        if (sensitivity == null || set == null) return set;
        var wanted = sensitivity == LegacySensitivity.MOBS ? BlockSetType.PressurePlateSensitivity.MOBS : BlockSetType.PressurePlateSensitivity.EVERYTHING;
        if (set.pressurePlateSensitivity() == wanted) return set;
        // there are two sensitivities, so a set has one copy
        return TURNED.computeIfAbsent(set, s -> new BlockSetType(s.name(), s.canOpenByHand(), s.canOpenByWindCharge(), s.canButtonBeActivatedByArrows(), wanted,
                s.soundType(), s.doorClose(), s.doorOpen(), s.trapdoorClose(), s.trapdoorOpen(), s.pressurePlateClickOff(), s.pressurePlateClickOn(),
                s.buttonClickOff(), s.buttonClickOn()));
    }
}
