package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.mapping.ForwardRenames;
import org.kylebeep.legacyconnector.loader.mapping.NotchNames;
import org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData;

class Forward164Test {
    @Test
    void versionStringsPickTheRightFamily() {
        assertSame(LegacyVersion.V1_6_4, LegacyVersion.fromMinecraftVersion("[1.6.4]"));
        assertSame(LegacyVersion.V1_6_4, LegacyVersion.fromMinecraftVersion("1.6.2"));
        assertSame(LegacyVersion.V1_7_10, LegacyVersion.fromMinecraftVersion("1.7.10"));
        assertSame(LegacyVersion.V1_12_2, LegacyVersion.fromMinecraftVersion("1.12.2"));
        assertSame(LegacyVersion.V1_7_10, LegacyVersion.V1_6_4.forward());
        assertNull(LegacyVersion.V1_7_10.forward());
        assertEquals("legacyconnector/v1_7_10/", LegacyVersion.V1_6_4.linkPrefix());
        assertEquals("legacyconnector/v1_6_4/", LegacyVersion.V1_6_4.shimPrefix());
    }

    /** A library's class is not in the hierarchy data of the game and Forge: the shim itself must have it. */
    static void assertLibraryClass(String to) {
        String outer = to.contains("$") ? to.substring(0, to.indexOf('$')) : to;
        var shim = java.nio.file.Path.of("..", "src", "main", "java", "legacyconnector");
        assertTrue(java.nio.file.Files.exists(shim.resolve("v1_7_10/" + outer + ".java"))
                || java.nio.file.Files.exists(shim.resolve("v1_6_4/facade/" + outer + ".java")), "the shim has no " + to);
    }

    @Test
    void renameTargetsExistIn1710() {
        var h17 = LegacyHierarchyData.forVersion(LegacyVersion.V1_7_10);
        var h16 = LegacyHierarchyData.forVersion(LegacyVersion.V1_6_4);
        var table = ForwardRenames.forVersion(LegacyVersion.V1_6_4);
        assertTrue(table.size() > 50);
        table.forEach((from, to) -> {
            if (from.startsWith("codechicken/")) { assertLibraryClass(to); return; }
            // nested classes (Configuration$UnicodeInputStreamReader) are not in the hierarchy data, only their outer class is
            assertNotNull(h16.get(from.contains("$") ? from.substring(0, from.indexOf('$')) : from), "1.6.4 has no " + from);
            assertNotNull(h17.get(to), "1.7.10 has no " + to);
        });
        assertEquals("net/minecraft/util/IIcon", ForwardRenames.map(LegacyVersion.V1_6_4, "net/minecraft/util/Icon"));
        assertEquals("net/minecraft/util/Icon", ForwardRenames.map(LegacyVersion.V1_7_10, "net/minecraft/util/Icon"));
    }

    @Test
    void notchNamesResolveThroughSupertypes() {
        NotchNames n = NotchNames.get();
        assertEquals("net/minecraft/block/Block", n.mcpClass("aqz"));
        assertNull(n.mcpClass("net"));
    }

    /** Jars of 1.5.2 and 1.6.4 rebuilt with newer tools name game classes net/minecraft/src/<Name>, beside SRG member names. */
    @Test
    void flatClassNamesOfRebuiltJarsAreThePackagedClasses() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_5_2, LegacyVersion.V1_6_4}) {
            assertEquals("net/minecraft/client/gui/GuiScreen", ForwardRenames.flat(v, "net/minecraft/src/GuiScreen"), v.id());
            assertEquals("net/minecraft/client/gui/GuiScreen$Inner", ForwardRenames.flat(v, "net/minecraft/src/GuiScreen$Inner"), v.id());
            assertEquals("net/minecraft/command/CommandBase", ForwardRenames.flat(v, "net/minecraft/src/CommandBase"), v.id());
            // ModLoader's API has no packaged name, and a mod's own class beside it stays
            assertEquals("net/minecraft/src/ModLoader", ForwardRenames.flat(v, "net/minecraft/src/ModLoader"), v.id());
            assertEquals("net/minecraft/src/mod_Example", ForwardRenames.flat(v, "net/minecraft/src/mod_Example"), v.id());
        }
        assertEquals("net/minecraft/src/GuiScreen", ForwardRenames.flat(LegacyVersion.V1_7_10, "net/minecraft/src/GuiScreen"));
    }
}
