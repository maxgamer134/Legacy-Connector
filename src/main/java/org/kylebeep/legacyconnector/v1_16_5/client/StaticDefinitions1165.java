package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * The state definitions 1.16-1.18 mods put into {@code ModelBakery.STATIC_DEFINITIONS} (model locations without a block: the item frame's, and the
 * mods' own), loaded the way 1.16's model loader loaded them: each location's blockstate file is read and every state of the definition becomes a
 * baked model under {@code ModelResourceLocation(location, variant)}. 1.21.1's {@code BlockStateModelLoader.loadAllBlockStates} loads its own static
 * definitions through the same method; {@code StaticDefinitions1165Mixin} hands it the mods' ones right after.
 */
public final class StaticDefinitions1165 {
    private StaticDefinitions1165() {}

    /** Loads each entry of the mods' map that the game's own static definitions do not have (a mod's copy of the map holds those as well). */
    public static void loadModDefinitions(Map<Identifier, StateDefinition<Block, BlockState>> game,
            BiConsumer<Identifier, StateDefinition<Block, BlockState>> load) {
        Map<Identifier, StateDefinition<Block, BlockState>> mods = RemovedFields1165.staticDefinitions();
        if (mods == null || mods.isEmpty()) return;
        for (Map.Entry<Identifier, StateDefinition<Block, BlockState>> e : Map.copyOf(mods).entrySet()) {
            if (!game.containsKey(e.getKey())) load.accept(e.getKey(), e.getValue());
        }
    }
}
