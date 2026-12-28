package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The blockstate/model listings with the files of a pack that serves them by id but lists none (a 1.18.2 library's generated pack). */
class UnlistedListing1192Test {
    private static final Identifier JAR = Identifier.fromNamespaceAndPath("mod", "blockstates/jar_block.json");
    private static final Identifier TEMPLATE = Identifier.fromNamespaceAndPath("mod", "blockstates/hanging_sign_oak.json");
    private static final Identifier GENERATED = Identifier.fromNamespaceAndPath("mod", "blockstates/wood/hanging_sign_aspen.json");
    private static final Identifier GONE = Identifier.fromNamespaceAndPath("mod", "blockstates/gone.json");

    @Test
    void anUnlistedFileIsAddedAndAListedOneThePackServesIsReadById() {
        Map<Identifier, String> listed = Map.of(JAR, "jar", TEMPLATE, "jar template");
        Map<Identifier, String> out = UnlistedListing1192.withFiles(listed, Set.of(TEMPLATE, GENERATED, GONE),
                file -> file.equals(TEMPLATE) ? "generated over the template" : file.equals(GENERATED) ? "generated" : null);
        assertEquals("jar", out.get(JAR));
        assertEquals("generated over the template", out.get(TEMPLATE), "the generated file wins, as the top pack did by id");
        assertEquals("generated", out.get(GENERATED), "a key of the map built from the listing (ModernFix's lazy map has only those)");
        assertEquals(3, out.size(), "a file no pack answers is not added");
        assertEquals(2, listed.size(), "the listed map is not changed");
    }

    @Test
    void withoutFilesTheListedMapIsReturnedAsItIs() {
        Map<Identifier, String> listed = Map.of(JAR, "jar");
        assertSame(listed, UnlistedListing1192.withFiles(listed, Set.of(), file -> "x"));
    }
}
