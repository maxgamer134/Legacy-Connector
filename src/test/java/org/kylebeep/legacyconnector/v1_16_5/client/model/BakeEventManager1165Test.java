package org.kylebeep.legacyconnector.v1_16_5.client.model;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The manager of Forge's ModelBakeEvent (1.13.2 to 1.16.5) has the models of the bake the event is about, the game's own keeps the last ones until all is baked. */
class BakeEventManager1165Test {
    private static final ModelResourceLocation STONE = new ModelResourceLocation(ResourceLocation.withDefaultNamespace("stone"), "");
    private static final ModelResourceLocation ABSENT = new ModelResourceLocation(ResourceLocation.withDefaultNamespace("absent"), "");

    @BeforeAll
    static void registries() {
        GameForTests.boot();
    }

    private static BakedModel model(String name) {
        return (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class}, (self, method, args) -> switch (method.getName()) {
            case "toString" -> name;
            case "hashCode" -> name.hashCode();
            case "equals" -> self == args[0];
            default -> null;
        });
    }

    private static Map<ModelResourceLocation, BakedModel> bake(BakedModel stone, BakedModel missing) {
        Map<ModelResourceLocation, BakedModel> models = new HashMap<>();
        models.put(STONE, stone);
        models.put(ModelBakery.MISSING_MODEL_VARIANT, missing);
        return models;
    }

    /** The game's manager before its first load: no models, no missing one. */
    private static ModelManager fresh() {
        ModelManager manager = UnsafeHacks.newInstance(ModelManager.class);
        manager.bakedRegistry = new HashMap<>();
        return manager;
    }

    @Test
    void theFirstBakeHasItsMissingModel() {
        BakedModel stone = model("stone"), missing = model("missing");
        ModelManager during = Models1165.during(fresh(), bake(stone, missing), null);
        assertSame(stone, during.getModel(STONE));
        assertSame(missing, during.getMissingModel());
        assertSame(missing, during.getModel(ABSENT));
    }

    @Test
    void aReloadAnswersTheNewModelsAndLeavesTheGameTheOld() {
        BakedModel oldStone = model("old stone"), oldMissing = model("old missing"), stone = model("stone"), missing = model("missing");
        ModelManager game = Models1165.during(fresh(), bake(oldStone, oldMissing), null);
        ModelManager during = Models1165.during(game, bake(stone, missing), null);
        assertNotSame(game, during);
        assertSame(stone, during.getModel(STONE));
        assertSame(missing, during.getMissingModel());
        assertSame(oldStone, game.getModel(STONE));
        assertSame(oldMissing, game.getMissingModel());
    }

    @Test
    void aModelPutIntoTheEventsMapIsFound() {
        Map<ModelResourceLocation, BakedModel> models = bake(model("stone"), model("missing"));
        ModelManager during = Models1165.during(fresh(), models, null);
        BakedModel own = model("a mod's own");
        models.put(STONE, own);
        assertSame(own, during.getModel(STONE));
    }
}
