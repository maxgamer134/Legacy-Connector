package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/** A model a mod puts into the map 1.12.2 drew blocks from is drawn. */
class PlacedModels1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T> T named(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> switch (method.getName()) {
            case "equals" -> self == args[0];
            case "hashCode" -> System.identityHashCode(self);
            case "toString" -> type.getSimpleName();
            default -> null;
        }));
    }

    private static Map<BlockState, BakedModel> loaded(BakedModel plain) {
        Map<BlockState, BakedModel> all = new IdentityHashMap<>();
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.COAL_ORE, Blocks.STONE, Blocks.OAK_STAIRS}) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) all.put(state, plain);
        }
        return all;
    }

    @Test
    void theModelStandsInTheGamesMapUntilTheNextLoad() {
        BakedModel plain = named(BakedModel.class);
        BakedModel locked = named(BakedModel.class);
        IBakedModel own = named(IBakedModel.class);
        IBlockState ore = StatesBridge1122.toLegacy(Blocks.COAL_ORE.defaultBlockState());
        var game = loaded(plain);
        var used = PlacedModels1122.put(game, ore, own, m -> locked);
        assertNotSame(game, used, "chunks may be reading the game's map");
        assertSame(locked, used.get(Blocks.COAL_ORE.defaultBlockState()));
        assertSame(plain, used.get(Blocks.STONE.defaultBlockState()));
        assertSame(own, PlacedModels1122.get(used, ore));
        assertSame(used, PlacedModels1122.put(used, ore, own, m -> locked), "one copy per load");

        var again = loaded(plain);
        assertNull(PlacedModels1122.get(again, ore), "loaded anew");
        assertSame(plain, again.get(Blocks.COAL_ORE.defaultBlockState()));
    }

    @Test
    void everyModernStateOfTheOldOneIsDrawnSo() {
        BakedModel plain = named(BakedModel.class);
        BakedModel locked = named(BakedModel.class);
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        var used = PlacedModels1122.put(loaded(plain), StatesBridge1122.toLegacy(stairs), named(IBakedModel.class), m -> locked);
        assertSame(locked, used.get(stairs));
        assertSame(locked, used.get(stairs.setValue(StairBlock.WATERLOGGED, true)));
        assertEquals(plain, used.get(stairs.cycle(StairBlock.FACING)));
    }
}
