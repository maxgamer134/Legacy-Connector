package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import net.minecraft.resources.ResourceLocation;

/** The places of {@code WorldType.worldTypes}, which the old create-world screen counted through, and the world presets that stand for them. */
final class OldWorldTypes1710 {
    private OldWorldTypes1710() {}

    /** The preset of the type at this place, or null when there is none. */
    static ResourceLocation presetAt(int index) {
        WorldType type = index >= 0 && index < WorldType.worldTypes.length ? WorldType.worldTypes[index] : null;
        if (type == null) return null;
        if (type == WorldType.DEFAULT) return ResourceLocation.withDefaultNamespace("normal");
        if (type == WorldType.FLAT) return ResourceLocation.withDefaultNamespace("flat");
        if (type == WorldType.LARGE_BIOMES) return ResourceLocation.withDefaultNamespace("large_biomes");
        if (type == WorldType.AMPLIFIED) return ResourceLocation.withDefaultNamespace("amplified");
        return type.mcc$owner == null ? null : type.mcc$presetId();
    }

    /** The place of the type this preset stands for, or -1. */
    static int indexOf(ResourceLocation preset) {
        for (int i = 0; i < WorldType.worldTypes.length; i++) if (preset.equals(presetAt(i))) return i;
        return -1;
    }

    /** The place the type button went to from this one: the next type that can be created, from the start again after the last. */
    static int after(int index) {
        int length = WorldType.worldTypes.length;
        for (int step = 1; step <= length; step++) {
            int next = Math.floorMod(index + step, length);
            WorldType type = WorldType.worldTypes[next];
            if (type != null && type.getCanBeCreated()) return next;
        }
        return index;
    }
}
