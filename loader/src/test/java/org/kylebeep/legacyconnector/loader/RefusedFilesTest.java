package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.kylebeep.legacyconnector.loader.StandInArchives.cls;
import static org.kylebeep.legacyconnector.loader.StandInArchives.text;
import static org.kylebeep.legacyconnector.loader.StandInArchives.write;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which left-out files are shown on screen ({@link RefusedFiles}). */
class RefusedFilesTest {
    @Test
    void aDroppedDownloadIsToldAndWhatAPackHoldsOnPurposeIsNot(@TempDir Path dir) throws IOException {
        String noCode = "it has no code and no mod metadata, so it is not a mod";
        String code = "it has code, but nothing in it is a Forge or ModLoader mod Legacy Connector recognises";
        Path download = write(dir.resolve("tool.zip"), Map.of("readme.txt", text("copy into minecraft.jar")));
        Path zipWithCode = write(dir.resolve("patch.zip"), Map.of("x/A.class", cls("x/A", "java/lang/Object")));
        Path pack = write(dir.resolve("textures.zip"), Map.of("pack.mcmeta", text("{}"), "assets/a/b.png", new byte[0]));
        Path jar = write(dir.resolve("lib.jar"), Map.of("x/A.class", cls("x/A", "java/lang/Object")));
        assertTrue(RefusedFiles.worthTelling(download, download, false, noCode));
        assertTrue(RefusedFiles.worthTelling(zipWithCode, zipWithCode, false, code));
        assertTrue(RefusedFiles.worthTelling(download, jar, false, code), "the player dropped in a .zip, whatever was unpacked from it");
        assertFalse(RefusedFiles.worthTelling(pack, pack, false, noCode), "a resource pack");
        assertFalse(RefusedFiles.worthTelling(jar, jar, false, code), "NeoForge or another loader speaks for a jar of mods/");
        assertTrue(RefusedFiles.worthTelling(jar, jar, true, code), "nothing else reads a version folder");
        assertFalse(RefusedFiles.worthTelling(zipWithCode, zipWithCode, false, "a Forge or FML distribution, not a mod; Legacy Connector stands in for it"));
    }

    /** Files that were claimed with a line in the log alone: neither the report nor the screen named them. */
    @Test
    void aTweakerAndATranslatedCopySayWhyTheyAreNotLoaded() {
        assertEquals("fps.jar: a LaunchWrapper tweaker (a.b.Tweaker), not a Forge mod; not loaded", RefusedFiles.tweakerLine("fps.jar", "a.b.Tweaker", null));
        String copy = RefusedFiles.translatedCopyLine("tools.jar");
        assertTrue(copy.startsWith("tools.jar: ") && copy.contains("not loaded") && copy.contains("original mod"), copy);
    }

    /** The scan of the mods folders hands every line of a refused file on: a line that only reaches the log is not in the report or on the screen. */
    @Test
    void theScanReportsEveryRefusedFile() throws IOException {
        var makers = java.util.Set.of("reportLine", "tweakerLine", "translatedCopyLine", "providerLine", "jarModLine");
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = RefusedFiles.class.getResourceAsStream("LegacyModLocator.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
        }
        var scan = node.methods.stream().filter(m -> m.name.equals("findCandidates")).findFirst().orElseThrow();
        java.util.Set<String> seen = new java.util.TreeSet<>();
        String open = null;
        for (var insn : scan.instructions) {
            if (!(insn instanceof org.objectweb.asm.tree.MethodInsnNode call)) continue;
            if (makers.contains(call.name)) {
                assertEquals(null, open, "made and not handed on");
                open = call.name;
                seen.add(open);
            } else if (call.name.equals("refuse")) {
                open = null;
            } else if (call.name.equals("addLocated")) {
                assertEquals(null, open, "made and not handed on");
            }
        }
        assertEquals(null, open, "made and not handed on");
        assertEquals(new java.util.TreeSet<>(makers), seen);
    }

    @Test
    void theScreenNamesTheFilesAndStaysShort() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 11; i++) lines.add("file" + i + ".zip: reason " + i);
        String text = RefusedFiles.screenText(lines);
        assertTrue(text.contains("did not load 11 file(s)") && text.contains("file0.zip: reason 0") && text.contains("and 3 more"), text);
        assertFalse(text.contains("file10.zip"), text);
        assertTrue(text.contains("logs/legacyconnector-report.txt"), text);
    }
}
