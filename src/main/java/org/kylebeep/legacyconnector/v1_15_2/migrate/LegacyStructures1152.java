package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;

/**
 * The 1.14/1.15 structures registered as features ({@link LegacyStructureEntry1152}). Every registration of a mod asks here, also one made while the game's
 * own blocks are being created (a mixin in {@code Blocks}); the entry is a {@code Feature}, whose class needs those blocks, so this class is not one and
 * the entry's is only started for a structure.
 */
public final class LegacyStructures1152 {
    private static final Map<StructureFeature1171<?>, LegacyStructureEntry1152> ENTRIES = Collections.synchronizedMap(new WeakHashMap<>());

    private LegacyStructures1152() {}

    /** What {@code registry} holds for {@code value}: this entry for a structure registered as a feature, else the value itself. */
    public static Object entry(ResourceKey<?> registry, Object value) {
        if (!(value instanceof StructureFeature1171<?> s) || !Registries.FEATURE.equals(registry)) return value;
        return ENTRIES.computeIfAbsent(s, LegacyStructureEntry1152::new);
    }

    /** The structure of an entry, any other value as it is. */
    public static Object unwrap(Object value) {
        return value instanceof LegacyStructureEntry1152 e ? e.structure : value;
    }

    /** After the mods' registry events: the structures registered as features become structure types of the same id. */
    public static void registerStructures() {
        if (ENTRIES.isEmpty()) return;
        for (var e : java.util.List.copyOf(BuiltInRegistries.FEATURE.entrySet())) {
            if (!(e.getValue() instanceof LegacyStructureEntry1152 entry) || BuiltInRegistries.STRUCTURE_TYPE.getKey(entry.structure) != null) continue;
            org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(BuiltInRegistries.STRUCTURE_TYPE, e.getKey().identifier(), entry.structure);
        }
    }
}
