package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Monster spawner data in the two formats: 1.12 held the entity itself in {@code SpawnData} and {@code {Entity, Weight}} entries in
 * {@code SpawnPotentials}; the modern spawner wants {@code SpawnData.entity} and {@code {data: {entity}, weight}} entries. Either format is
 * accepted by both conversions. The entity's own data (items, name, attributes, effects) changes its form with it.
 */
public final class SpawnerNbt1122 {
    private SpawnerNbt1122() {}

    public static CompoundTag toModern(CompoundTag spawner) {
        CompoundTag out = spawner.copy();
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "SpawnData", Tag.TAG_COMPOUND)) {
            CompoundTag data = out.getCompoundOrEmpty("SpawnData");
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(data, "entity", Tag.TAG_COMPOUND)) out.put("SpawnData", wrap(data));
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "SpawnPotentials", Tag.TAG_LIST)) {
            ListTag list = new ListTag();
            for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(out, "SpawnPotentials", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                if (org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "Entity", Tag.TAG_COMPOUND)) {
                    CompoundTag modern = new CompoundTag();
                    modern.putInt("weight", Math.max(1, entry.getIntOr("Weight", 0)));
                    modern.put("data", wrap(entry.getCompoundOrEmpty("Entity")));
                    list.add(modern);
                } else {
                    list.add(entry);
                }
            }
            out.put("SpawnPotentials", list);
        }
        return out;
    }

    public static CompoundTag toLegacy(CompoundTag spawner) {
        CompoundTag out = spawner.copy();
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "SpawnData", Tag.TAG_COMPOUND)) {
            CompoundTag data = out.getCompoundOrEmpty("SpawnData");
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(data, "entity", Tag.TAG_COMPOUND)) out.put("SpawnData", PlacedData1122.oldEntity(data.getCompoundOrEmpty("entity")));
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "SpawnPotentials", Tag.TAG_LIST)) {
            ListTag list = new ListTag();
            for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(out, "SpawnPotentials", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                if (org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "data", Tag.TAG_COMPOUND)) {
                    CompoundTag legacy = new CompoundTag();
                    legacy.putInt("Weight", entry.getIntOr("weight", 0));
                    legacy.put("Entity", PlacedData1122.oldEntity(entry.getCompoundOrEmpty("data").getCompoundOrEmpty("entity")));
                    list.add(legacy);
                } else {
                    list.add(entry);
                }
            }
            out.put("SpawnPotentials", list);
        }
        return out;
    }

    /** A 1.12 spawner entity compound as the modern spawner has it, under the entity's modern id. */
    public static CompoundTag entity(CompoundTag entity) {
        CompoundTag copy = PlacedData1122.entity(entity);
        if (copy == entity) copy = entity.copy();
        String id = copy.getStringOr("id", "");
        if (!id.isEmpty()) copy.putString("id", Registries1122.modernEntityId(id));
        return copy;
    }

    private static CompoundTag wrap(CompoundTag entity) {
        CompoundTag data = new CompoundTag();
        data.put("entity", entity(entity));
        return data;
    }
}
