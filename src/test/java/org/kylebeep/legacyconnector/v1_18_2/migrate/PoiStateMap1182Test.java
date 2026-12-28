package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.18.2's {@code GameData.getBlockStatePointOfInterestTypeMap()} took raw POI types; the game's map holds holders since 1.19. */
class PoiStateMap1182Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aRawTypePutInTheOldMapReachesTheGameAsItsHolder() {
        PoiType fisherman = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getValue(PoiTypes.FISHERMAN);
        BlockState state = Blocks.DIRT.defaultBlockState();
        Map<BlockState, Holder<PoiType>> game = net.neoforged.neoforge.registries.GameData.getBlockStatePointOfInterestTypeMap();
        Holder<PoiType> before = game.get(state);
        try {
            PoiTypes1182.stateMap().put(state, fisherman);
            Object stored = game.get(state);
            assertTrue(stored instanceof Holder<?>, "the game's map keeps holders: " + stored);
            assertSame(fisherman, ((Holder<?>) stored).value());
            Optional<Holder<PoiType>> read = PoiTypes.forState(state);
            assertTrue(read.isPresent());
            assertSame(fisherman, read.get().value());
            assertSame(fisherman, PoiTypes1182.stateMap().get(state), "reads through the old map give the type");
        } finally {
            if (before == null) game.remove(state);
            else game.put(state, before);
        }
    }
}
