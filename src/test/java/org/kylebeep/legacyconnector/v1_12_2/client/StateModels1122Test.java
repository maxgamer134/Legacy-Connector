package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.BlockStateMapper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.DefaultStateMapper;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a coremod finds in the table of state models: the vanilla model each block is made of, by 1.12.2's names. */
class StateModels1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    /** The names a mod meets going up from the model, and the model itself. */
    private static List<String> parents(ModelBlock model) {
        List<String> out = new ArrayList<>();
        for (ModelBlock cur = model; cur.mcc$parent() != null && cur.getParentLocation() != null; cur = cur.mcc$parent()) out.add(cur.getParentLocation().toString());
        return out;
    }

    private static ModelBlock child(String json, ModelBlock parent) {
        ModelBlock model = ModelBlock.deserialize(json);
        model.getParentFromMap(Map.of(model.getParentLocation(), parent));
        return model;
    }

    @Test
    void aLyingLogIsMadeOfTheColumnOfThatTime() {
        ModelBlock cube = ModelBlock.deserialize("{\"textures\":{\"particle\":\"#side\"}}");
        ModelBlock column = child("{\"parent\":\"minecraft:block/cube\",\"textures\":{\"up\":\"#end\"}}", cube);
        ModelBlock log = child("{\"parent\":\"minecraft:block/cube_column_horizontal\",\"textures\":{\"end\":\"minecraft:block/oak_log_top\",\"side\":\"minecraft:block/oak_log\"}}", column);
        assertSame(log, StateModels1122.oldParents(log));
        assertEquals(List.of("minecraft:block/column_side", "minecraft:block/cube_column_horizontal", "minecraft:block/cube"), parents(log));
        assertEquals("minecraft:block/oak_log_top", log.resolveTextureName("up"));
        assertEquals("minecraft:block/oak_log", log.resolveTextureName("particle"));
        assertEquals("missingno", log.resolveTextureName("top"));
    }

    @Test
    void theGrassBlockHasItsOldNames() {
        var file = StateModels1122.Today.of(json("{\"variants\":{\"snowy=false\":[{\"model\":\"minecraft:block/grass_block\"},{\"model\":\"minecraft:block/grass_block\",\"y\":90}],"
                + "\"snowy=true\":{\"model\":\"minecraft:block/grass_block_snow\"}}}"));
        assertNull(file.multipart());
        var green = file.variants().get("snowy=false").getVariantList();
        assertEquals(2, green.size());
        assertEquals("minecraft:block/grass_normal", green.get(0).getModelLocation().toString());
        assertEquals("minecraft:block/grass_block_snow", file.variants().get("snowy=true").getVariantList().get(0).getModelLocation().toString());
        ModelBlock grass = child("{\"parent\":\"minecraft:block/grass_block\"}", ModelBlock.deserialize("{\"textures\":{\"top\":\"minecraft:block/grass_block_top\"}}"));
        assertEquals("minecraft:block/grass", parents(StateModels1122.oldParents(grass)).get(0));
        assertEquals("minecraft:block/grass_block_top", grass.resolveTextureName("top"));
    }

    /** The place as the loader lists it: after the addAll in Forge 14.23.5.2860's setupModelRegistry, which comes before the stitch. */
    @Test
    void theHookHasItsPlace() throws Exception {
        var keys = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site.class.getDeclaredField("keys");
        keys.setAccessible(true);
        assertEquals(List.of("net/minecraftforge/client/model/ModelLoader.func_177570_a()Lnet/minecraft/util/registry/IRegistry;"
                + "#after:invokeinterface java/util/Set.addAll(Ljava/util/Collection;)Z"), List.of((String[]) keys.get(CoremodSitesPictures1122.STATES_READ)));
    }

    @Test
    void aVariantIsFoundByWhatItNames() {
        var log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        assertTrue(StateModels1122.matches("axis=x", log));
        assertFalse(StateModels1122.matches("axis=y", log));
        assertTrue(StateModels1122.matches("", log));
        assertFalse(StateModels1122.matches("facing=north", log));
    }

    @Test
    void aPartIsFoundByItsCondition() {
        var fence = Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.NORTH, true);
        assertTrue(StateModels1122.matches(json("{\"north\":\"true\"}"), fence));
        assertFalse(StateModels1122.matches(json("{\"north\":\"true\",\"south\":\"true\"}"), fence));
        assertTrue(StateModels1122.matches(json("{\"OR\":[{\"south\":\"true\"},{\"north\":\"true\"}]}"), fence));
        assertFalse(StateModels1122.matches(json("{\"AND\":[{\"south\":\"true\"},{\"north\":\"true\"}]}"), fence));
        assertTrue(StateModels1122.matches(json("{\"north\":\"false|true\"}"), fence));
        assertFalse(StateModels1122.matches(json("{\"north\":\"!true\"}"), fence));
        var parts = StateModels1122.Today.of(json("{\"multipart\":[{\"apply\":{\"model\":\"minecraft:block/oak_fence_post\"}},"
                + "{\"when\":{\"north\":\"true\"},\"apply\":{\"model\":\"minecraft:block/oak_fence_side\",\"uvlock\":true}}]}")).multipart();
        assertEquals(2, parts.getSelectors().size());
        assertEquals("minecraft:block/oak_fence_side", parts.getSelectors().get(1).getVariantList().getVariantList().get(0).getModelLocation().toString());
    }

    @Test
    void aBlocksMapperIsInTheMappersOwnTable() throws Exception {
        var field = BlockStateMapper.class.getDeclaredField("blockStateMap");
        field.setAccessible(true);
        BlockStateMapper mappers = new BlockStateMapper();
        Map<?, ?> table = (Map<?, ?>) field.get(mappers);
        Block cactus = Block.REGISTRY.getObject(new ResourceLocation("minecraft", "cactus"));
        assertNotNull(cactus);
        assertNull(table.get(cactus));
        var mapper = new DefaultStateMapper();
        mappers.registerBlockStateMapper(cactus, mapper);
        try {
            assertSame(mapper, table.get(cactus));
            assertTrue(table.containsKey(cactus));
        } finally {
            mappers.registerBlockStateMapper(cactus, null);
        }
        assertNull(table.get(cactus));
    }
}
