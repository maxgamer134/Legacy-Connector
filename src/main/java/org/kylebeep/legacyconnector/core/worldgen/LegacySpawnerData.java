package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Spawner data that vanilla's data fixer leaves in its pre-1.18 shape. 1.18 (data version 2831, {@code SpawnerDataFix}) wrapped a spawner's
 * {@code SpawnData} in {@code {entity: ...}} and turned each {@code SpawnPotentials} entry {@code {Entity, Weight}} into {@code {data: {entity}, weight}}.
 * The fix reads the spawned entity as a typed entity, which only knows vanilla's ids: a spawner of a mod's mob comes out of
 * {@code DataFixTypes.STRUCTURE} unchanged (the rest of the template is upgraded), and 1.21.1's spawner then rejects its data ("Invalid SpawnData") and
 * spawns nothing. Older mods' structure templates are full of such spawners (dungeons of their own mobs), so after the fixer this makes the same change
 * to every spawner it left in the old shape. A spawner already in the new shape, or a template made for 1.18 or later, is not touched.
 */
public final class LegacySpawnerData {
    /** The data version of 1.18's spawner data change (21w37a). */
    public static final int SPAWNER_DATA_VERSION = 2831;

    private LegacySpawnerData() {}

    /**
     * Completes the spawner data change in a structure template that the data fixer upgraded from {@code fromVersion}; changes the tag in place and
     * answers it.
     */
    public static CompoundTag completeTemplate(CompoundTag fixed, int fromVersion) {
        if (fixed == null || fromVersion >= SPAWNER_DATA_VERSION) return fixed;
        ListTag blocks = org.kylebeep.legacyconnector.core.OldNbt.list(fixed, "blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(block, "nbt", Tag.TAG_COMPOUND)) completeSpawner(block.getCompoundOrEmpty("nbt"));
        }
        ListTag entities = org.kylebeep.legacyconnector.core.OldNbt.list(fixed, "entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < entities.size(); i++) {
            CompoundTag entity = entities.getCompoundOrEmpty(i);
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(entity, "nbt", Tag.TAG_COMPOUND)) completeSpawner(entity.getCompoundOrEmpty("nbt"));   // spawner minecarts carry the same keys
        }
        return fixed;
    }

    /** A spawner's data as the game reads it: the tag itself, or a changed copy when a mod wrote it in the old shape (the mod's tag stays as it is). */
    public static CompoundTag present(CompoundTag spawner) {
        if (spawner == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(spawner, "SpawnData", Tag.TAG_COMPOUND) && !org.kylebeep.legacyconnector.core.OldNbt.contains(spawner, "SpawnPotentials", Tag.TAG_LIST)) return spawner;
        CompoundTag copy = spawner.copy();
        return completeSpawner(copy) ? copy : spawner;
    }

    /** One spawner's data (a block entity or a spawner minecart): the 1.18 shape, as {@code SpawnerDataFix} makes it. Answers whether it changed. */
    public static boolean completeSpawner(CompoundTag spawner) {
        boolean changed = false;
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(spawner, "SpawnData", Tag.TAG_COMPOUND)) {
            CompoundTag data = spawner.getCompoundOrEmpty("SpawnData");
            if (!data.contains("entity") && org.kylebeep.legacyconnector.core.OldNbt.contains(data, "id", Tag.TAG_STRING)) {
                CompoundTag wrapped = new CompoundTag();
                wrapped.put("entity", data);
                spawner.put("SpawnData", wrapped);
                changed = true;
            }
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(spawner, "SpawnPotentials", Tag.TAG_LIST)) {
            ListTag potentials = org.kylebeep.legacyconnector.core.OldNbt.list(spawner, "SpawnPotentials", Tag.TAG_COMPOUND);
            ListTag out = new ListTag();
            boolean old = false;
            for (int i = 0; i < potentials.size(); i++) {
                CompoundTag entry = potentials.getCompoundOrEmpty(i);
                if (entry.contains("data") || !org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "Entity", Tag.TAG_COMPOUND)) {
                    out.add(entry);
                    continue;
                }
                old = true;
                CompoundTag rest = entry.copy();
                int weight = org.kylebeep.legacyconnector.core.OldNbt.contains(rest, "Weight", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) ? rest.getIntOr("Weight", 0) : 1;
                CompoundTag entity = rest.getCompoundOrEmpty("Entity");
                rest.remove("Weight");
                rest.remove("Entity");
                rest.put("entity", entity);
                CompoundTag fixedEntry = new CompoundTag();
                fixedEntry.put("data", rest);
                fixedEntry.putInt("weight", weight);
                out.add(fixedEntry);
            }
            if (old) {
                spawner.put("SpawnPotentials", out);
                changed = true;
            }
        }
        return changed;
    }
}
