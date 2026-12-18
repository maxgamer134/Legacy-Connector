package org.kylepitcock.legacyconnector.v1_20_1;

/**
 * A game bus event the layer posts to legacy mods while it assembles world data (a 1.18.2 {@code BiomeLoadingEvent} from the layer's biome modifier):
 * a translated mod's listener that throws is contained there, per listener and logged once per mod and event, so the other mods' listeners still run
 * and the server still starts. Load-phase events have their own containment ({@link LoadGuard1201}).
 */
public interface ContainedLegacyEvent {
}
