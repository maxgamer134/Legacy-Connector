package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockModelShaper;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block state models a legacy mod writes into the {@code ModelEvent.BakingCompleted} map. Forge 1.19.2 and 1.20.1 built the block-state model cache
 * after that event ({@code BlockModelShaper.rebuildCache()}, reading the model manager's map), so a model a mod put there for a block state (a crop
 * whose blockstate file it never shipped, a wrapped model) is what the block drew. NeoForge 1.21.1 builds the cache before the event and only hands
 * it over afterwards ({@code replaceCache}); when the event's map took a legacy write, the cache is rebuilt from the map the same way, right before it
 * is handed over. Without such a write nothing changes.
 */
public final class BakedStateModels1201 {
    private BakedStateModels1201() {}

    private static volatile boolean written;
    /** A BakingCompleted map was handed to a legacy handler and the cache is not handed over yet. */
    private static volatile boolean baking;

    /** A legacy write (put, remove, entry value) to the BakingCompleted map. */
    public static void markWritten() {
        written = true;
    }

    /** A legacy handler took the BakingCompleted map: the cache of this bake is handed over after the event. */
    public static void bakeOpen() {
        baking = true;
    }

    /**
     * 1.18.2's {@code BlockModelShaper.rebuildCache()}: every block state's model read again from the model manager (a mod that replaced models in the
     * bake event asks for it so its blocks draw them). Inside a bake the cache is not handed over yet, and the handover rebuilds it from the same map;
     * outside one it is rebuilt now.
     */
    public static void rebuildCache(BlockModelShaper shaper) {
        written = true;
        if (baking) return;
        shaper.replaceCache(new IdentityHashMap<>());
    }

    /** The cache {@code BlockModelShaper.replaceCache} is handed: rebuilt from the model manager's map when a legacy handler wrote to it. */
    public static Map<BlockState, BakedModel> cache(BlockModelShaper shaper, Map<BlockState, BakedModel> built) {
        baking = false;
        if (!written) return built;
        written = false;
        ModelManager manager = shaper.getModelManager();
        if (manager == null) return built;
        Map<BlockState, BakedModel> out = new IdentityHashMap<>(built);
        for (Block block : BuiltInRegistries.BLOCK) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                out.put(state, manager.getModel(BlockModelShaper.stateToModelLocation(state)));
            }
        }
        return out;
    }
}
