package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** 1.16.5 blocks whose block entity depends on the state, in the game's chunk as the real Mixin makes it and without the layer's mixins ({@link OldTilesRun}). */
class OldTilesMixinTest {
    private static final String BLOCK = "net.minecraft.world.level.block.state.BlockBehaviour", CHUNK = "net.minecraft.world.level.chunk.LevelChunk",
            REGION = "net.minecraft.server.level.WorldGenRegion";
    private static final List<String> MIXINS = List.of("OldTileStateMixin", "OldTileRemovalMixin", "OldTileChunkMixin", "OldTileRegionMixin");

    @TempDir
    static Path dir;
    private static List<String> with, without;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        without = FakePlayers1201MixinTest.run(dir, "without", root, "-Dfile.encoding=UTF-8", OldTilesRun.class.getName());
        Files.writeString(root.resolve("tiles.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"" + String.join("\",\"", MIXINS) + "\"]}");
        List<String> targets = List.of(BLOCK, BLOCK + "$BlockStateBase", CHUNK, REGION);
        // into the class path only when all are made: a changed class must not be read by the next application
        for (String t : targets) {
            FakePlayers1201MixinTest.run(dir, "apply-" + t, root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                    dir.resolve(t).toString(), "tiles.json", t, root.toString());
        }
        for (String t : targets) {
            Path made = root.resolve(t.replace('.', '/') + ".class");
            Files.createDirectories(made.getParent());
            Files.copy(dir.resolve(t), made);
        }
        with = FakePlayers1201MixinTest.run(dir, "with", root, "-Dfile.encoding=UTF-8", OldTilesRun.class.getName());
    }

    private static void says(String repaired, String before) {
        assertTrue(with.contains(repaired), () -> repaired + " expected in " + String.join(" | ", with));
        assertTrue(without.contains(before), () -> before + " expected in " + String.join(" | ", without));
    }

    @Test
    void theStateIsAsked() {
        says("by state has lit true dark false", "by state has lit true dark true");
        says("provider has lit true dark true", "provider has lit true dark true");
    }

    @Test
    void theOneOfTheOldStateGoes() {
        says("by state server lit to lit 0 to dark 1", "by state server lit to lit 0 to dark 0");
        says("by state client lit true dark false", "by state client lit true dark true");
        says("provider server lit to lit 0 to dark 0", "provider server lit to lit 0 to dark 0");
        says("provider client lit true dark true", "provider client lit true dark true");
    }

    @Test
    void theChunkNamesItsLevel() {
        says("by state placed for its level", "by state placed for null");
        says("provider placed for its level", "provider placed for null");
        says("by state missing one for its level", "by state missing one for null");
    }

    /** What the run does not reach: a loaded chunk's waiting ones and the region of world generation. */
    @Test
    void everyPlaceThatMakesOneIsCovered() throws Exception {
        assertEquals(Map.of("createBlockEntity", 1, "promotePendingBlockEntity", 1, "setBlockState", 1), calls(CHUNK, "forThisLevel"));
        assertEquals(Map.of("setBlock", 1), calls(REGION, "forTheRegion"));
        assertEquals(Map.of("getBlockEntity", 1), calls(REGION, "forTheLevel"));
    }

    private static Map<String, Integer> calls(String type, String handler) throws Exception {
        ClassNode n = new ClassNode();
        new ClassReader(Files.readAllBytes(dir.resolve(type))).accept(n, 0);
        Map<String, Integer> out = new TreeMap<>();
        for (var m : n.methods) {
            for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.name.contains("legacyconnector$" + handler)) out.merge(m.name, 1, Integer::sum);
        }
        return out;
    }

    @Test
    void theyAreInTheListOfMixins() throws Exception {
        try (var in = OldTilesMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (String m : MIXINS) assertTrue(json.contains('"' + m + '"'), m);
        }
    }
}
