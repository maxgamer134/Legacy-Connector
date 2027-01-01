package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

/** The files of a 1.12.2 mod that runs beside its newer copy. */
class UnitNamespaces1122Test {
    private static final Map<String, String> PAIRS = Map.of("magic", "magic_l1122");

    private static byte[] text(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static String string(byte[] b) {
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }

    @Test
    void foldersMoveAndTheNamesTheGameReadsFollow() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        byte[] png = {1, 2, 3}, foreign = text("{\"parent\":\"block/cube\"}");
        files.put("assets/magic/textures/blocks/altar.png", png);
        files.put("assets/magic/blockstates/altar.json", text("{\"variants\":{\"normal\":{\"model\":\"Magic:altar\"}}}"));
        files.put("assets/addon/models/item/x.json", text("{\"parent\":\"magic:item/base\",\"textures\":{\"a\":\"#magic:x\",\"b\":\"magical:y\",\"c\":\"other:magic:z\"}}"));
        files.put("assets/addon/models/block/plain.json", foreign);
        files.put("assets/magic/models/block/m.mtl", text("map_Kd magic:blocks/altar\nnewmtl nomagic:x"));
        files.put("legacyconnector_legacy/assets/magic/recipes/r.json", text("{\"result\":{\"item\":\"magic:altar\"}}"));
        files.put("legacyconnector_raw/assets/magic/models/t.json", text("[\"magic:t\"]"));
        files.put("legacyconnector_written/assets/magic/blockstates/altar.json", text("{\"model\":\"Magic:altar\"}"));
        files.put("assets/magic/lang/en_us.json", text("{\"magic:key\":\"magic: a word\"}"));
        files.put("assets/magic/books/b.json", text("\"magic:page\""));
        files.put("assets/minecraft/optifine/ctm/a.properties", text("matchTiles=magic:blocks/altar\n"));
        files.put("data/magic/structure/s.nbt", png);
        files.put("magic/config.json", text("\"magic:altar\""));
        assertEquals(9, UnitNamespaces1122.apply(files, PAIRS));
        assertSame(png, files.get("assets/magic_l1122/textures/blocks/altar.png"));
        assertSame(png, files.get("data/magic_l1122/structure/s.nbt"));
        assertEquals("{\"variants\":{\"normal\":{\"model\":\"magic_l1122:altar\"}}}", string(files.get("assets/magic_l1122/blockstates/altar.json")));
        assertEquals("{\"parent\":\"magic_l1122:item/base\",\"textures\":{\"a\":\"#magic_l1122:x\",\"b\":\"magical:y\",\"c\":\"other:magic:z\"}}",
                string(files.get("assets/addon/models/item/x.json")));
        assertSame(foreign, files.get("assets/addon/models/block/plain.json"), "a file without such a name stays the user's own");
        assertEquals("map_Kd magic_l1122:blocks/altar\nnewmtl nomagic:x", string(files.get("assets/magic_l1122/models/block/m.mtl")));
        assertEquals("matchTiles=magic_l1122:blocks/altar\n", string(files.get("assets/minecraft/optifine/ctm/a.properties")));
        // what only the mods' code reads keeps the names the code knows
        assertEquals("{\"result\":{\"item\":\"magic:altar\"}}", string(files.get("legacyconnector_legacy/assets/magic_l1122/recipes/r.json")));
        assertEquals("[\"magic:t\"]", string(files.get("legacyconnector_raw/assets/magic_l1122/models/t.json")));
        assertEquals("{\"model\":\"Magic:altar\"}", string(files.get("legacyconnector_written/assets/magic_l1122/blockstates/altar.json")));
        assertEquals("{\"magic:key\":\"magic: a word\"}", string(files.get("assets/magic_l1122/lang/en_us.json")));
        assertEquals("\"magic:page\"", string(files.get("assets/magic_l1122/books/b.json")));
        assertEquals("\"magic:altar\"", string(files.get("magic/config.json")));
    }

    @Test
    void nothingChangesWithoutASecondCopy() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        byte[] state = text("{\"model\":\"magic:altar\"}");
        files.put("assets/magic/blockstates/altar.json", state);
        assertEquals(0, UnitNamespaces1122.apply(files, Map.of()));
        assertArrayEquals(state, files.get("assets/magic/blockstates/altar.json"));
    }

    @Test
    void onlyThe1122CopiesAreNamed() {
        LegacyJar old = jar(LegacyVersion.V1_7_10, "tools", "tools_l1710"), mid = jar(LegacyVersion.V1_12_2, "Magic", "magic_l1122"), plain = jar(LegacyVersion.V1_12_2, "other", null);
        assertEquals("magic=magic_l1122", UnitNamespaces1122.describe(List.of(old, mid, plain)));
        assertEquals("", UnitNamespaces1122.describe(List.of(old, plain)));
    }

    private static LegacyJar jar(LegacyVersion version, String id, String own) {
        LegacyJar jar = new LegacyJar(java.nio.file.Path.of(id + ".jar"));
        jar.version = version;
        LegacyModDecl m = new LegacyModDecl();
        m.legacyId = id;
        m.namespaceOverride = own;
        jar.mods.add(m);
        return jar;
    }
}
