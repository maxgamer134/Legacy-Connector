package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * {@code levelData.getDimensionData(type)} and {@code setDimensionData(type, tag)} of 1.14 and 1.15: a tag for each dimension, kept in level.dat. A mod
 * keeps the tag it got and writes into it at any time, so the tags are live and compared with what was saved last. 1.21.1's level.dat has no place for
 * them; they are a saved data of the overworld. The game's own entry, the dragon fight of the end, is read from the world data.
 */
public final class DimensionData1152 extends SavedData {
    private static final String NAME = "legacyconnector_dimension_data";

    private final CompoundTag tags;
    private CompoundTag saved;

    DimensionData1152(CompoundTag tags) {
        this.tags = tags;
        this.saved = tags.copy();
    }

    CompoundTag get(String dimension) {
        if (tags.get(dimension) instanceof CompoundTag tag) return tag;
        CompoundTag tag = new CompoundTag();
        tags.put(dimension, tag);
        return tag;
    }

    void set(String dimension, CompoundTag tag) {
        tags.put(dimension, tag);
    }

    @Override
    public boolean isDirty() {
        return super.isDirty() || !tags.equals(saved);
    }

    @Override
    public CompoundTag save(CompoundTag into, HolderLookup.Provider registries) {
        saved = tags.copy();
        return into.merge(saved);
    }

    /** The world's tags, or null on a client and before the overworld is there (1.15's client had none either). */
    private static DimensionData1152 of(LevelData data) {
        MinecraftServer server = data instanceof ServerLevelData ? ServerLifecycleHooks.getCurrentServer() : null;
        ServerLevel overworld = server == null ? null : server.overworld();
        if (overworld == null) return null;
        return org.kylebeep.legacyconnector.core.SavedDataFiles.open(overworld.getDataStorage(),
                new SavedData.Factory<>(() -> new DimensionData1152(new CompoundTag()), (tag, registries) -> new DimensionData1152(tag), null), NAME);
    }

    public static CompoundTag dimensionData(LevelData data, LegacyDimensionType1152 type) {
        DimensionData1152 all = of(data);
        CompoundTag tag = all == null ? new CompoundTag() : all.get(type.key().location().toString());
        if (type == LegacyDimensionType1152.THE_END && data instanceof ServerLevelData) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) tag.put("DragonFight", org.kylebeep.legacyconnector.v1_16_5.migrate.LevelStorage1165.endDragonFightData(server.getWorldData()));
        }
        return tag;
    }

    public static void setDimensionData(LevelData data, LegacyDimensionType1152 type, CompoundTag tag) {
        DimensionData1152 all = of(data);
        if (all != null) all.set(type.key().location().toString(), tag);
    }
}
