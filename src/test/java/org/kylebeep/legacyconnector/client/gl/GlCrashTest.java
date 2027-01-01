package org.kylebeep.legacyconnector.client.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What is left of a start that the graphics driver ended. */
class GlCrashTest {
    private static String hsErr(String frame) {
        return "#\n# A fatal error has been detected by the Java Runtime Environment:\n#\n# Problematic frame:\n# C  [" + frame + "]\n#\n"
                + "java_command: Main --accessToken SECRETTOKEN --username Somebody\n\nJava frames: (J=compiled Java code, j=interpreted, Vv=VM code)\n"
                + "J 9120  org.lwjgl.opengl.GL11C.nglDrawElements(IIIJ)V org.lwjgl.opengl@3.3.3 (0 bytes) @ 0x0000021d [0x0000021c+0x0000000000000077]\n"
                + "j  oldmod.client.Renderer.draw(Ljava/lang/Object;)V+17\nv  ~StubRoutines::call_stub 0x0000021d3b9710e7\n\nsiginfo: EXCEPTION_ACCESS_VIOLATION\n"
                + "j  not.part.of.it()V\n";
    }

    @Test
    void theDriversFileAndTheJavaCallsAreRead(@TempDir Path game) throws Exception {
        Path log = game.resolve("hs_err_pid10.log");
        Files.writeString(log, hsErr("atio6axx.dll+0x1b2c"));
        GlCrash.Found f = GlCrash.newest(game, 0);
        assertNotNull(f);
        assertEquals("atio6axx.dll", f.library());
        assertEquals("+0x1b2c", f.offset());
        assertEquals(3, f.javaFrames().size(), f.javaFrames().toString());
        assertEquals("org.lwjgl.opengl.GL11C.nglDrawElements(IIIJ)V", f.javaFrames().get(0));
        assertTrue(f.javaFrames().get(1).startsWith("oldmod.client.Renderer.draw("), f.javaFrames().get(1));
        String text = GlCrashText.of(f, null, List.of("Card: X"), List.of("", "HIGH CHECK, 1 time: drawn with indices and no index buffer"));
        assertTrue(text.contains("atio6axx.dll+0x1b2c") && text.contains("Card: X") && text.contains("held by then:\n\nHIGH CHECK, 1 time: drawn with") && text.contains("log.opengl = true"), text);
        assertFalse(text.contains("SECRETTOKEN") || text.contains("Somebody"), "nothing of the command line");
        long old = System.currentTimeMillis() - 100_000;
        Files.setLastModifiedTime(log, FileTime.fromMillis(old));
        assertNull(GlCrash.newest(game, old + 50_000), "a crash from before the last start is not its own");
    }

    @Test
    void onlyAGraphicsDriverCounts() {
        assertNull(GlCrash.parse(hsErr("jvm.dll+0x1b2c"), 0));
        assertNull(GlCrash.parse("", 0));
        for (String d : List.of("atio6axx.dll", "nvoglv64.dll", "ig9icd64.dll", "igxelpicd64.dll", "libGLX_nvidia.so.0", "libnvidia-glcore.so.570.86", "radeonsi_dri.so", "libgallium-25.0.7.so",
                "AppleMetalOpenGLRenderer", "/usr/lib/libGLX_mesa.so.0", "libGL.so.1")) assertTrue(GlCrash.isDriver(d), d);
        for (String d : List.of("glfw.dll", "libglfw.so", "lwjgl.dll", "ntdll.dll", "libc.so.6")) assertFalse(GlCrash.isDriver(d), d);
    }

    @Test
    void theLastCallsSurviveUntilTheNextStart() throws Exception {
        Path file = Files.createTempDirectory("lc-trail").resolve("trail"); // no @TempDir: Windows keeps a mapped file until its buffer is collected
        GlTrail t = GlTrail.open(file, 77);
        int bind = GlTable.index("glBindTexture"), draw = GlTable.index("glDrawElements");
        for (int i = 0; i < GlTrail.RECORDS + 3; i++) {
            t.entered(bind, new long[] {0x0DE1, i % 100}, 2);
            t.returned();
        }
        t.entered(draw, new long[] {4, 36, 0x1405, 0x7FFE12345678L}, 4); // the game ends in here: nothing is closed
        GlTrail.Left left = GlTrail.read(file);
        assertEquals(77, left.started());
        List<GlTrail.Call> calls = left.calls();
        assertEquals(GlTrail.RECORDS, calls.size());
        assertEquals("glBindTexture(0xde1, " + (GlTrail.RECORDS + 2) % 100 + ")", calls.get(calls.size() - 2).text());
        assertEquals("glDrawElements(4, 36, 0x1405, address)   <- the driver did not come back from this call", calls.get(calls.size() - 1).text());
        assertTrue(GlCrashText.of(null, left, List.of(), List.of()).contains("glDrawElements(4, 36"));
        t.close();
        assertNull(GlTrail.read(file), "a start that ended in order left nothing");
        assertNull(GlTrail.read(file.resolveSibling("missing")));
        assertNull(GlCrashText.of(null, null, List.of(), List.of()));
    }
}
