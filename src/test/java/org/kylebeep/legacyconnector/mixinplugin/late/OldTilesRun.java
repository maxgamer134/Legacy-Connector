package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OldTileBlocks;

/** Two states of translated 1.16.5 blocks, one with and one without a block entity, in the game's own chunk; prints what the chunk does. */
public final class OldTilesRun {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    private OldTilesRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        run("by state", OldTileBlocks.whenLit());
        run("provider", OldTileBlocks.provider());
        System.exit(0);
    }

    private static void run(String name, Block block) throws Exception {
        BlockState dark = block.defaultBlockState(), lit = dark.setValue(BlockStateProperties.LIT, true);
        System.out.println(name + " has lit " + lit.hasBlockEntity() + " dark " + dark.hasBlockEntity());
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.removedTiles = new ArrayList<>();
        lit.onRemove(level, AT, lit, false);
        int same = level.removedTiles.size();
        lit.onRemove(level, AT, dark, false);
        System.out.println(name + " server lit to lit " + same + " to dark " + level.removedTiles.size());

        LevelChunk chunk = chunk(level);
        Allocated.set(level, Level.class, "isClientSide", true);
        OldTileBlocks.WORLDS.clear();
        chunk.setBlockState(AT, lit, false);
        System.out.println(name + " placed for " + told(level));
        boolean first = chunk.getBlockEntities().containsKey(AT);
        chunk.setBlockState(AT, dark, false);
        System.out.println(name + " client lit " + first + " dark " + chunk.getBlockEntities().containsKey(AT));
        chunk.setBlockState(AT, lit, false);
        chunk.getBlockEntities().clear();
        OldTileBlocks.WORLDS.clear();
        chunk.getBlockEntity(AT, LevelChunk.EntityCreationType.IMMEDIATE);
        System.out.println(name + " missing one for " + told(level));
    }

    private static String told(Level level) {
        StringBuilder out = new StringBuilder();
        for (BlockGetter g : OldTileBlocks.WORLDS) out.append(g == level ? "its level" : String.valueOf(g)).append(' ');
        return out.toString().trim();
    }

    /** Hears of a changed block and does nothing. */
    private static final class NoLight extends ThreadedLevelLightEngine {
        private NoLight() {
            super(null, null, false, null, null);
        }

        @Override
        public void checkBlock(BlockPos pos) {}
    }

    private static LevelChunk chunk(BlocksLevel level) throws Exception {
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        biomes.register(Biomes.PLAINS, Allocated.of(Biome.class), RegistrationInfo.BUILT_IN);
        var all = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        all.add(biomes.freeze());
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
        Allocated.set(level, Level.class, "freshBlockEntities", new ArrayList<>());
        Allocated.set(level, ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        Allocated.set(level.getChunkSource(), ServerChunkCache.class, "lightEngine", Allocated.of(NoLight.class));
        var chunk = new LevelChunk(level, new ChunkPos(0, 0));
        chunk.getSection(chunk.getSectionIndex(64)).setBlockState(0, 0, 0, Blocks.STONE.defaultBlockState(), false); // not empty: the light hears of no change
        return chunk;
    }
}
