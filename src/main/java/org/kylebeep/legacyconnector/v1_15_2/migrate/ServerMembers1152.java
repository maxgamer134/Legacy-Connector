package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.gamerules.GameRules;
import org.kylebeep.legacyconnector.core.ServerSpawnSwitches;

/** Forward stage A0 (1.15.2): members of the server and of its settings that 1.16 dropped or gave another shape. */
public final class ServerMembers1152 {
    private ServerMembers1152() {}

    /** 1.15's {@code server.setAnimals(allowed)}: whether animals may live in the server's levels ({@code isSpawningAnimals} since). */
    public static void setAnimals(MinecraftServer server, boolean allowed) {
        ServerSpawnSwitches.setAnimals(server, allowed);
    }

    /** 1.15's {@code server.setNpcsEnabled(allowed)}: whether villagers may live in the server's levels. */
    public static void setNpcsEnabled(MinecraftServer server, boolean allowed) {
        ServerSpawnSwitches.setNpcs(server, allowed);
    }

    /** 1.15's {@code server.getDefaultDifficulty()}: the world's difficulty (1.16 reads it from the world data). */
    public static Difficulty getDefaultDifficulty(MinecraftServer server) {
        return server.getWorldData().getDifficulty();
    }

    /** 1.15's {@code rules.loadFromTag(tag)}: the rules the tag names take its values, the others keep theirs. */
    public static void loadFromTag(GameRules rules, CompoundTag tag) {
        CompoundTag all = rules.createTag();
        all.merge(tag);
        rules.assignFrom(new GameRules(new com.mojang.serialization.Dynamic<>(NbtOps.INSTANCE, all)), null);
    }

    /** Forge 1.15's {@code GameData.getStructureFeatures()}: the registry {@code Registry.STRUCTURE_FEATURE} reads as. */
    public static Registry<?> structureFeatures() {
        return BuiltInRegistries.STRUCTURE_TYPE;
    }
}
