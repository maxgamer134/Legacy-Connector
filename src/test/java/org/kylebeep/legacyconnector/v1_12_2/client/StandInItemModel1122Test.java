package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BuiltInModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The empty model of an item without a model file is the missing model to a mod that asks (Extra Utilities 2 puts its tools only there). */
class StandInItemModel1122Test {
    private static final Identifier THING = Identifier.fromNamespaceAndPath("testmod", "thing");
    private static final ModelResourceLocation ITEM = ModelResourceLocation.inventory(THING);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BuiltInModel empty() {
        return new BuiltInModel(ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY, null, true);
    }

    private static SimpleBakedModel cube() {
        Map<Direction, List<net.minecraft.client.resources.model.geometry.BakedQuad>> sides = new java.util.EnumMap<>(Direction.class);
        for (Direction d : Direction.values()) sides.put(d, List.of());
        return new SimpleBakedModel(List.of(), sides, true, true, true, null, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
    }

    @Test
    void theLayersEmptyItemModelStandsIn() {
        assertTrue(BakedRegistry1122.standsIn(ITEM, empty(), true));
    }

    @Test
    void theMissingModelIsTheOneBeingBaked() {
        BakedModel last = cube();
        BakedModel fresh = cube();
        var baking = Map.of(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT, fresh);
        assertSame(fresh, Models1122.missingOf(baking, last));
        assertSame(fresh, Models1122.missingOf(baking, null));
        assertSame(last, Models1122.missingOf(Map.of(), last));
        assertSame(last, Models1122.missingOf(null, last));
    }

    @Test
    void theCubeOfItsBlockStandsIn() {
        assertTrue(BakedRegistry1122.standsIn(ITEM, cube(), true));
    }

    @Test
    void aModelOfTheModsOwnFileDoesNot() {
        assertFalse(BakedRegistry1122.standsIn(ITEM, empty(), false));
        assertFalse(BakedRegistry1122.standsIn(ITEM, cube(), false));
    }

    @Test
    void aModelPutInItsPlaceDoesNot() {
        IBakedModel put = (IBakedModel) java.lang.reflect.Proxy.newProxyInstance(IBakedModel.class.getClassLoader(), new Class<?>[] {IBakedModel.class},
                (self, method, args) -> switch (method.getName()) {
                    case "hashCode" -> 1;
                    case "equals" -> self == args[0];
                    default -> null;
                });
        assertFalse(BakedRegistry1122.standsIn(ITEM, Models1122.modern(put), true));
    }

    @Test
    void aBlockStatesStandInCubeStillDoes() {
        assertTrue(BakedRegistry1122.standsIn(new ModelResourceLocation(THING, "meta=0"), cube(), true));
    }
}
