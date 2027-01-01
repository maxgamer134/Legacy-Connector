package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.kylebeep.legacyconnector.mixinplugin.late.PutBackHooks1165MixinTest.applied;
import static org.kylebeep.legacyconnector.mixinplugin.late.PutBackHooks1165MixinTest.calls;
import static org.kylebeep.legacyconnector.mixinplugin.late.PutBackHooks1165MixinTest.method;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** The mixins that give an old mod's screen and list the look of their version, applied by the real Mixin to the game's classes. */
class OldScreenLookMixinTest {
    @Test
    void allThreePartsOfTheBackgroundAskWhoseScreenItIs(@TempDir Path dir) throws Exception {
        ClassNode n = applied(dir, "ScreenMenuBackground1201Mixin", "net.minecraft.client.gui.screens.Screen");
        List<String> calls = method(n, "renderBackground");
        for (String[] part : new String[][] {{"noPanorama", "renderPanorama"}, {"noBlur", "renderBlurredBackground"}}) {
            int ask = index(calls, "legacyconnector$" + part[0]);
            assertTrue(ask >= 0 && ask < calls.indexOf(part[1]), part[1] + " without a question: " + calls);
        }
        assertTrue(index(calls, "legacyconnector$oldMenuBackground") >= 0 && !calls.contains("renderMenuBackground"), calls.toString());
        assertTrue(calls.contains("post"), "the background event still comes: " + calls);
        MethodNode part = n.methods.stream().filter(m -> m.name.equals("renderMenuBackground") && m.desc.endsWith("IIII)V")).findFirst().orElseThrow();
        assertTrue(index(calls(part), "legacyconnector$legacyBackground") < calls(part).indexOf("renderMenuBackgroundTexture"), calls(part).toString());
    }

    @Test
    void aListsRowsStandFromTheWidthItWasBuiltWith(@TempDir Path dir) throws Exception {
        ClassNode n = applied(dir, "AbstractSelectionListLookLegacy1201Mixin", "net.minecraft.client.gui.components.AbstractSelectionList");
        for (String m : List.of("getRowLeft", "getEntryAtPosition", "renderSelection"))
            assertEquals(m.equals("renderSelection") ? 2 : 1, method(n, m).stream().filter(c -> c.contains("legacyconnector$rowMiddle")).count(), m + " " + method(n, m));
        assertEquals(1, method(n, "legacyconnector$oldHeight").stream().filter(c -> c.contains("legacyconnector$placeHeight")).count(), method(n, "legacyconnector$oldHeight").toString());
    }

    @Test
    void rowsEndAtTheScrollBarAndTwoListsHaveTheirOldRows(@TempDir Path list, @TempDir Path keys, @TempDir Path options) throws Exception {
        ClassNode n = applied(list, "AbstractSelectionListLookLegacy1201Mixin", "net.minecraft.client.gui.components.AbstractSelectionList");
        assertTrue(index(method(n, "getEntryAtPosition"), "legacyconnector$leftOfTheBar") >= 0, method(n, "getEntryAtPosition").toString());
        assertTrue(index(method(applied(keys, "ListRowWidth1201Mixin", "net.minecraft.client.gui.screens.options.controls.KeyBindsList"), "getRowWidth"),
                "legacyconnector$oldRowWidth") >= 0);
        assertTrue(index(method(applied(options, "ListRowWidth1201Mixin", "net.minecraft.client.gui.components.OptionsList"), "getRowWidth"),
                "legacyconnector$oldRowWidth") >= 0);
    }

    private static int index(List<String> calls, String part) {
        for (int i = 0; i < calls.size(); i++) if (calls.get(i).contains(part)) return i;
        return -1;
    }
}
