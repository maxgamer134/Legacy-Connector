package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's blocks under 1.12.2's model names, and a mod's block state file for one of them in today's words. */
class VanillaLooks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static List<Block> blocks(String file, String variant) {
        return VanillaLooks1122.named(file, variant).stream().map(BlockState::getBlock).distinct().toList();
    }

    @Test
    void namesOfTheStateMappers() {
        assertEquals(List.of(Blocks.OAK_LEAVES), blocks("oak_leaves", "normal"));
        assertEquals(Blocks.OAK_LEAVES.getStateDefinition().getPossibleStates().size(), VanillaLooks1122.named("oak_leaves", "normal").size());
        assertEquals(List.of(Blocks.STONE), blocks("stone", "normal"));
        assertEquals(List.of(Blocks.POLISHED_GRANITE), blocks("smooth_granite", "normal"));
        assertEquals(List.of(Blocks.LIGHT_GRAY_WOOL), blocks("silver_wool", "normal"));
        assertEquals(List.of(Blocks.OAK_PLANKS), blocks("oak_planks", "normal"));
        assertEquals(List.of(Blocks.DEAD_BUSH), blocks("dead_bush", "normal"));
        assertEquals(List.of(Blocks.QUARTZ_PILLAR), blocks("quartz_column", "axis=x"));
        assertEquals(List.of(Blocks.OAK_LOG.defaultBlockState()), VanillaLooks1122.named("oak_log", "axis=y"));
        assertEquals(List.of(), blocks("log", "axis=y,variant=oak"), "a mapper named the file");
    }

    private static Map<String, JsonObject> translate(String file, String json) {
        return VanillaLooks1122.translate(file, JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void variantsAreWrittenForEveryStateTheyStoodFor() {
        var out = translate("oak_log", "{\"variants\": {\"axis=y\": {\"model\": \"m:own_log\"}, \"axis=x\": {\"model\": \"oak_log\", \"x\": 90, \"y\": 90}}}");
        assertEquals("{\"variants\":{\"axis=x\":{\"x\":90,\"y\":90,\"model\":\"minecraft:block/oak_log\"},\"axis=y\":{\"model\":\"m:block/own_log\"}}}",
                out.get("oak_log").toString());
        assertEquals(1, out.size());
        // blocks that are two today
        var slab = translate("stone_slab", "{\"variants\": {\"half=bottom\": {\"model\": \"m:low\"}, \"half=top\": {\"model\": \"m:high\"}}}");
        assertTrue(slab.containsKey("smooth_stone_slab"), slab.keySet().toString());
        String text = slab.get("smooth_stone_slab").toString();
        assertTrue(text.contains("m:block/low") && text.contains("m:block/high"), text);
        var list = translate("stone", "{\"variants\": {\"normal\": [{\"model\": \"m:a\", \"weight\": 2}, {\"model\": \"m:b\"}]}}");
        assertEquals("{\"variants\":{\"\":[{\"weight\":2,\"model\":\"m:block/a\"},{\"model\":\"m:block/b\"}]}}", list.get("stone").toString());
    }

    @Test
    void partsKeepTheirConditions() {
        var out = translate("cobblestone_wall", "{\"multipart\": [{\"when\": {\"up\": \"true\"}, \"apply\": {\"model\": \"m:post\"}},"
                + "{\"when\": {\"north\": \"true\"}, \"apply\": {\"model\": \"m:side\"}}, {\"apply\": {\"model\": \"m:base\"}}]}");
        assertEquals("{\"multipart\":[{\"when\":{\"up\":\"true\"},\"apply\":{\"model\":\"m:block/post\"}},"
                + "{\"when\":{\"north\":\"low|tall\"},\"apply\":{\"model\":\"m:block/side\"}},{\"apply\":{\"model\":\"m:block/base\"}}]}",
                out.get("cobblestone_wall").toString());
    }

    /** What is written is what the game's own reader takes: every variant name is one of the block's states. */
    @Test
    void theGameReadsIt() {
        var out = translate("fence", "{\"multipart\": [{\"when\": {\"OR\": [{\"north\": \"true\"}, {\"south\": \"true\"}]}, \"apply\": {\"model\": \"m:side\", \"uvlock\": true}}]}");
        var context = new net.minecraft.client.renderer.block.model.BlockModelDefinition.Context();
        context.setDefinition(Blocks.OAK_FENCE.getStateDefinition());
        var read = net.minecraft.client.renderer.block.model.BlockModelDefinition.fromJsonElement(context, out.get("oak_fence"));
        assertTrue(read.isMultiPart());
        var log = net.minecraft.client.renderer.block.model.BlockModelDefinition.fromJsonElement(context,
                translate("oak_log", "{\"variants\": {\"axis=y\": {\"model\": \"m:own_log\"}}}").get("oak_log"));
        assertEquals(java.util.Set.of("axis=y"), log.getVariants().keySet());
    }
}
