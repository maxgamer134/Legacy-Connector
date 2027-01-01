package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Files the game accepts and a strict JSON reader refuses. */
class LenientJsonTest {
    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void aMixinConfigIsReadTheWayMixinReadsIt() {
        for (String json : List.of(
                "{\"package\": \"a.b\", \"mixins\": [\"One\"], \"client\": [\"c.Two\"]}",
                "{'package': 'a.b', 'mixins': ['One'], 'client': ['c.Two']}",
                "{package: 'a.b.', mixins: [One], client: [c.Two]}",
                "{\n// \"package\": \"x.y\",\n\"package\": \"a.b\",\n\"mixins\": [\n\"One\" // \"Three\"\n],\n/* \"server\": [\"Four\"], */ \"client\": [\n// \"Five\",\n\"c.Two\"]}")) {
            assertEquals(new LenientJson.MixinConfig("a.b", List.of("a/b/One", "a/b/c/Two")), LenientJson.mixinConfig(bytes(json)), json);
            assertEquals(Set.of("a/b/One.class", "a/b/c/Two.class"), EngineSignature.mixinClasses(Map.of("x.mixins.json", bytes(json))), json);
        }
    }

    @Test
    void otherFilesAreNoMixinConfig() {
        for (String json : List.of("{\"package\": \"a.b\"}", "[\"package\", \"mixins\"]", "{\"x\": {\"package\": \"a\", \"mixins\": []}}", "package mixins", "{\"package\": [], \"mixins\": []}", "")) {
            assertNull(LenientJson.mixinConfig(bytes(json)), json);
        }
    }

    @Test
    void modInfoIsReadTheWayForgeReadsIt() {
        for (String json : List.of(
                "[{\"modid\": \"a\", \"description\": \"two\nlines\"}, {\"name\": \"no id\"}, {\"modid\": \"b\"}]",
                "{'modListVersion': 2, 'modList': [{'modid': 'a'}, {'modid': 'b'}]}",
                "{modlist: [{modid: a}, /* {modid: c}, */ {modid: b}]}")) {
            assertEquals(List.of("a", "b"), LenientJson.modInfos(json).stream().map(m -> m.get("modid").getAsString()).toList(), json);
        }
    }
}
