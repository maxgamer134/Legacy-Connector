package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Loss rows 32/36: the state definitions mods put into 1.16's ModelBakery.STATIC_DEFINITIONS are loaded after the game's own. */
class StaticDefinitions1165Test {
    @BeforeAll
    static void bootstrap() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void modEntriesLoadOnceAndTheGameOnesAreNotLoadedAgain() {
        Identifier frame = Identifier.withDefaultNamespace("item_frame");
        Identifier mine = Identifier.fromNamespaceAndPath("examplemod", "fake_lamp");
        StateDefinition<Block, BlockState> definition = Blocks.REDSTONE_LAMP.getStateDefinition();
        Map<Identifier, StateDefinition<Block, BlockState>> game = Map.of(frame, Blocks.AIR.getStateDefinition());
        Map<Identifier, StateDefinition<Block, BlockState>> mods = RemovedFields1165.staticDefinitions();
        // a mod's copy of the map: the game's entries plus its own
        mods.put(frame, Blocks.AIR.getStateDefinition());
        mods.put(mine, definition);
        try {
            Map<Identifier, StateDefinition<Block, BlockState>> loaded = new LinkedHashMap<>();
            StaticDefinitions1165.loadModDefinitions(game, loaded::put);
            assertEquals(List.of(mine), List.copyOf(loaded.keySet()));
            assertEquals(definition, loaded.get(mine));
        } finally {
            mods.remove(frame);
            mods.remove(mine);
        }
    }
}
