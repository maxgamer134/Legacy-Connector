package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * Models a mod puts into {@code BlockModelShapes.bakedModelStore}, the map 1.12.2 drew every block state from. They go into the game's own map of the same
 * kind, under each modern state that reads as the legacy one, so everything that draws blocks uses them. As in 1.12.2 they last until the models are
 * loaded again, after which a mod's reload listener puts them anew: the game sets a new map then, and what stood in the old one no longer counts.
 */
public final class PlacedModels1122 {
    private static final Map<IBlockState, IBakedModel> PLACED = new ConcurrentHashMap<>();
    /** The game's map with the mods' models in it; chunks are built from it on other threads. */
    private static volatile Map<BlockState, BakedModel> store;

    private PlacedModels1122() {}

    /** The model a mod put for the state, or null. */
    public static IBakedModel get(IBlockState state) {
        if (store == null || state == null) return null;
        BlockModelShaper shaper = shaper();
        return shaper == null ? null : get(shaper.modelByStateCache, state);
    }

    static IBakedModel get(Map<BlockState, BakedModel> current, IBlockState state) {
        return current == store ? PLACED.get(StatesBridge1122.canonical(state)) : null;
    }

    /** Before the game has loaded its models there is nothing to put into: 1.12.2's first load emptied the map as well. */
    public static void put(IBlockState state, IBakedModel model) {
        if (state == null || model == null || !Models1122.baked()) return;
        BlockModelShaper shaper = shaper();
        shaper.modelByStateCache = put(shaper.modelByStateCache, state, model, Models1122::modern);
    }

    /** Puts the model into a copy of {@code current} (or into {@code current}, when it is that copy already) and answers the map to use. */
    static synchronized Map<BlockState, BakedModel> put(Map<BlockState, BakedModel> current, IBlockState state, IBakedModel model, Function<IBakedModel, BakedModel> modern) {
        if (current != store) {
            PLACED.clear();
            current = new ConcurrentHashMap<>(current);
            store = current;
        }
        IBlockState own = StatesBridge1122.canonical(state);
        PLACED.put(own, model);
        BlockState target = StatesBridge1122.toModern(own);
        if (target == null) return current;
        BakedModel drawn = modern.apply(model);
        // one old state may be several modern ones (waterlogged or not)
        for (BlockState each : target.getBlock().getStateDefinition().getPossibleStates()) {
            if (own.equals(StatesBridge1122.canonical(StatesBridge1122.toLegacy(each)))) current.put(each, drawn);
        }
        return current;
    }

    /** {@code BlockModelShapes.reloadModels}: every state has the model the manager's registry has for it now, and what was put is forgotten. */
    public static void reload() {
        if (!Models1122.baked()) return;
        var manager = Minecraft.getInstance().getModelManager();
        Map<BlockState, BakedModel> all = new java.util.IdentityHashMap<>();
        for (var block : BuiltInRegistries.BLOCK) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BakedModel model = manager.bakedRegistry.get(BlockModelShaper.stateToModelLocation(state));
                all.put(state, model != null ? model : manager.getMissingModel());
            }
        }
        shaper().replaceCache(all);
    }

    private static BlockModelShaper shaper() {
        var mc = Minecraft.getInstance();
        var renderer = mc == null ? null : mc.getBlockRenderer();
        return renderer == null ? null : renderer.getBlockModelShaper();
    }
}
