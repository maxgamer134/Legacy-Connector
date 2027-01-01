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
        if (out.contains("SpawnData", Tag.TAG_COMPOUND)) {
            CompoundTag data = out.getCompound("SpawnData");
            if (!data.contains("entity", Tag.TAG_COMPOUND)) out.put("SpawnData", wrap(data));
        }
        if (out.contains("SpawnPotentials", Tag.TAG_LIST)) {
            ListTag list = new ListTag();
            for (Tag t : out.getList("SpawnPotentials", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                if (entry.contains("Entity", Tag.TAG_COMPOUND)) {
                    CompoundTag modern = new CompoundTag();
                    modern.putInt("weight", Math.max(1, entry.getInt("Weight")));
                    modern.put("data", wrap(entry.getCompound("Entity")));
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
        if (out.contains("SpawnData", Tag.TAG_COMPOUND)) {
            CompoundTag data = out.getCompound("SpawnData");
            if (data.contains("entity", Tag.TAG_COMPOUND)) out.put("SpawnData", PlacedData1122.oldEntity(data.getCompound("entity")));
        }
        if (out.contains("SpawnPotentials", Tag.TAG_LIST)) {
            ListTag list = new ListTag();
            for (Tag t : out.getList("SpawnPotentials", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                if (entry.contains("data", Tag.TAG_COMPOUND)) {
                    CompoundTag legacy = new CompoundTag();
                    legacy.putInt("Weight", entry.getInt("weight"));
                    legacy.put("Entity", PlacedData1122.oldEntity(entry.getCompound("data").getCompound("entity")));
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
        // a mob saved by a mod of 1.8 to 1.10: "PigZombie", or a husk as a "Zombie"; asked of the data as they were saved
        String was = entity.getString("id");
        if (!was.isEmpty() && (net.minecraft.resources.ResourceLocation.tryParse(Registries1122.modernEntityId(was)) == null
                || org.kylebeep.legacyconnector.core.entity.SavedKind.id(entity, was) != null)) {
            String old = org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.presentId(entity);
            if (old != null) {
                entity = entity.copy();
                entity.putString("id", old);
            }
        }
        CompoundTag copy = PlacedData1122.entity(entity);
        if (copy == entity) copy = entity.copy();
        String id = copy.getString("id");
        if (id.isEmpty()) return copy;
        String now = Registries1122.modernEntityId(id);
        // the spawner reads the id at every spawn and throws at one that can be none; the old one made nothing
        if (net.minecraft.resources.ResourceLocation.tryParse(now) == null) copy.remove("id");
        else copy.putString("id", now);
        return copy;
    }

    private static CompoundTag wrap(CompoundTag entity) {
        CompoundTag data = new CompoundTag();
        data.put("entity", entity(entity));
        return data;
    }
}
