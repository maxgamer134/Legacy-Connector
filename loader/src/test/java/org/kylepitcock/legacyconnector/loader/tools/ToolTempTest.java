package org.kylepitcock.legacyconnector.loader.tools;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylepitcock.legacyconnector.loader.LoaderFlags;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The offline tools' temporary folders go under {@code legacyconnector.tmp} and are gone when the tool ends, on success and on failure. */
class ToolTempTest {
    @TempDir
    Path root;

    @AfterEach
    void clear() {
        LoaderFlags.TOOL_TMP.clear();
        LoaderFlags.TOOL_TMP_KEEP.clear();
    }

    @Test
    void folderGoesUnderTheRootAndIsDeleted() throws Exception {
        LoaderFlags.TOOL_TMP.set(root.resolve("lc-tmp").toString());
        Path dir = ToolTemp.createDirectory("gap1201-");
        assertEquals(root.resolve("lc-tmp").toAbsolutePath(), dir.getParent());
        Files.createDirectories(dir.resolve("a/b"));
        Files.writeString(dir.resolve("a/b/x.jar"), "x");
        assertEquals(0, ToolTemp.cleanup());
        assertFalse(Files.exists(dir));
    }

    @Test
    void keepFlagKeepsTheFolder() throws Exception {
        LoaderFlags.TOOL_TMP.set(root.toString());
        LoaderFlags.TOOL_TMP_KEEP.set("true");
        Path dir = ToolTemp.createDirectory("legacyconnector-check");
        ToolTemp.cleanup();
        assertTrue(Files.isDirectory(dir));
    }

    /** A tool that fails (an exception out of main) still leaves no folder behind; so does one that ends normally. */
    @Test
    void goneAfterTheToolEndsEvenWhenItFails() throws Exception {
        for (String mode : List.of("fail", "exit", "ok")) {
            Path out = root.resolve(mode + ".txt");
            Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-cp", classPath(), "-D" + LoaderFlags.TOOL_TMP.property() + "=" + root.resolve("tools"),
                    FakeTool.class.getName(), mode, out.toString())
                    .redirectErrorStream(true).redirectOutput(root.resolve(mode + ".log").toFile()).start();
            assertTrue(p.waitFor(60, TimeUnit.SECONDS), "tool did not end");
            if (!mode.equals("ok")) assertNotEquals(0, p.exitValue(), mode);
            Path made = Path.of(Files.readString(out, StandardCharsets.UTF_8).trim());
            assertTrue(made.startsWith(root.resolve("tools")), made.toString());
            assertFalse(Files.exists(made), mode + ": " + made + " left behind");
        }
    }

    private static String classPath() throws Exception {
        Path main = Path.of(ToolTemp.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path test = Path.of(ToolTempTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return main + File.pathSeparator + test;
    }

    /** Stands in for a gap or check tool: makes a temporary folder with a file in it, then ends as asked. */
    public static final class FakeTool {
        public static void main(String[] args) throws Exception {
            Path dir = ToolTemp.createDirectory("gap1201-");
            Files.writeString(dir.resolve("translated.jar"), "jar");
            Files.writeString(Path.of(args[1]), dir.toString());
            switch (args[0]) {
                case "fail" -> throw new IllegalStateException("tool failed");
                case "exit" -> System.exit(3);
                default -> { }
            }
        }
    }
}
