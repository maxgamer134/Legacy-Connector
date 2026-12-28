package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Which locations the game bakes, for a bakery that lists none of them because it loads models on demand; block state files without a block. */
class ModelBakeryCompatTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static boolean bakes(String id, String variant) {
        return ModelBakeryCompat.bakes(new ModelResourceLocation(Identifier.parse(id), variant));
    }

    @Test
    void registeredItemsAndExistingBlockStates() {
        assertTrue(bakes("minecraft:stick", "inventory"));
        assertTrue(bakes("minecraft:stone", ""));
        assertTrue(bakes("minecraft:oak_log", "axis=x"));
    }

    @Test
    void nothingElse() {
        assertFalse(bakes("mod:absent", "inventory"));
        assertFalse(bakes("mod:absent", ""));
        assertFalse(bakes("minecraft:oak_log", "axis=w"));
        assertFalse(bakes("minecraft:stick", "standalone"));
    }

    /** The model of a block state file {@code mod:festive} that says {@code json} (null: no such file). */
    private static UnbakedModel blockState(String json, UnbakedModel missing, String variant) {
        Identifier id = Identifier.parse("mod:festive");
        Map<Identifier, List<BlockStateModelLoader.LoadedJson>> files = json == null ? Map.of() : Map.of(BlockStateModelLoader.BLOCKSTATE_LISTER.idToFile(id),
                List.of(new BlockStateModelLoader.LoadedJson("test", com.google.gson.JsonParser.parseString(json))));
        return ModelBakeryCompat.blockState(files, missing, new ModelResourceLocation(id, variant));
    }

    private static UnbakedModel missing() {
        return (UnbakedModel) java.lang.reflect.Proxy.newProxyInstance(UnbakedModel.class.getClassLoader(), new Class<?>[] {UnbakedModel.class},
                (self, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> null;
                });
    }

    @Test
    void aFileWithoutABlockGivesItsOnlyVariantWithAllItsModels() {
        UnbakedModel model = blockState("{\"variants\":{\"\":[{\"model\":\"mod:block/plain\",\"weight\":3},{\"model\":\"mod:block/festive_0\"}]}}", missing(), "");
        MultiVariant variants = org.junit.jupiter.api.Assertions.assertInstanceOf(MultiVariant.class, model);
        assertEquals(List.of("mod:block/plain x3", "mod:block/festive_0 x1"),
                variants.getVariants().stream().map(v -> v.getModelLocation() + " x" + v.getWeight()).toList());
    }

    @Test
    void whatSuchAFileCannotGive() {
        UnbakedModel missing = missing();
        assertSame(missing, blockState(null, missing, ""), "no file");
        assertSame(missing, blockState("{\"variants\":{\"lit=true\":{\"model\":\"mod:block/lit\"}}}", missing, ""), "air has no such property");
        assertNull(blockState("{\"variants\":{\"lit=true\":{\"model\":\"mod:block/lit\"}}}", missing, "lit=true"), "nor such a state");
    }
}
