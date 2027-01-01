package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a program is given to read for a texture its draw may write to. */
class ReadWhileDrawnTest {
    private static final int COLOUR = 0x8CE0;

    private static final class Calls implements ReadWhileDrawn.Gl {
        final List<String> all = new ArrayList<>();
        int framebuffer = 5, asked;
        int[] outputs = {COLOUR}, textures = {9};
        int[] shape = {64, 32, 0x8058};

        @Override
        public int drawFramebuffer() {
            asked++;
            return framebuffer;
        }

        @Override
        public int outputs() {
            return outputs.length;
        }

        @Override
        public int output(int n) {
            return outputs[n];
        }

        @Override
        public int attached(int attachment) {
            return textures[attachment - COLOUR];
        }

        @Override
        public int[] shape(int texture) {
            return shape.clone();
        }

        @Override
        public int copy(int framebuffer, int attachment, int texture, int copy, int[] shape, boolean sameShape) {
            all.add(framebuffer + ":" + (attachment - COLOUR) + " " + texture + " into " + copy + (sameShape ? " as before" : " new"));
            return copy == 0 ? 100 + attachment - COLOUR : copy;
        }
    }

    private final Calls calls = new Calls();
    private ReadWhileDrawn.Gl before;

    @BeforeEach
    void record() {
        before = ReadWhileDrawn.gl;
        ReadWhileDrawn.gl = calls;
        ReadWhileDrawn.forget();
    }

    @AfterEach
    void back() {
        ReadWhileDrawn.gl = before;
        ReadWhileDrawn.forget();
    }

    @Test
    void theTextureDrawnIntoIsReadFromACopy() {
        ReadWhileDrawn.attached(COLOUR, 9);
        long made = ReadWhileDrawn.made();
        assertEquals(100, ReadWhileDrawn.toRead(9));
        assertEquals(100, ReadWhileDrawn.toRead(9));
        calls.shape = new int[] {128, 64, 0x8058};
        assertEquals(100, ReadWhileDrawn.toRead(9));
        assertEquals(List.of("5:0 9 into 0 new", "5:0 9 into 100 as before", "5:0 9 into 100 new"), calls.all);
        assertEquals(3, ReadWhileDrawn.made() - made);
    }

    @Test
    void everyOtherTextureIsReadItself() {
        assertEquals(9, ReadWhileDrawn.toRead(9));
        assertEquals(0, ReadWhileDrawn.toRead(0));
        assertEquals(0, calls.asked, "a texture that was never attached asks the driver nothing");
        ReadWhileDrawn.attached(COLOUR, 9);
        ReadWhileDrawn.attached(COLOUR, 8);
        assertEquals(8, ReadWhileDrawn.toRead(8), "part of another framebuffer");
        calls.framebuffer = 0;
        assertEquals(9, ReadWhileDrawn.toRead(9), "the window is drawn into");
        assertEquals(List.of(), calls.all);
    }

    @Test
    void onlyOutputsThatAreDrawnCount() {
        calls.textures = new int[] {9, 10};
        ReadWhileDrawn.attached(COLOUR, 9);
        ReadWhileDrawn.attached(COLOUR + 1, 10);
        assertEquals(10, ReadWhileDrawn.toRead(10), "attached, but the draw leaves it alone");
        calls.outputs = new int[] {0, COLOUR + 1};
        assertEquals(9, ReadWhileDrawn.toRead(9));
        assertEquals(101, ReadWhileDrawn.toRead(10));
    }

    @Test
    void aDepthIsNoOutput() {
        ReadWhileDrawn.attached(0x8D00, 9);
        assertEquals(9, ReadWhileDrawn.toRead(9));
        assertEquals(0, calls.asked);
    }

    /** The one place that binds the textures of a mod's program asks for each. */
    @Test
    void aProgramsTexturesAreAskedFor() {
        ReadWhileDrawn.attached(COLOUR, 9);
        List<String> bound = new ArrayList<>();
        LegacyProgramShader.bindUnits(List.of(0, 3), unit -> unit == 0 ? 4 : 9, (unit, id) -> bound.add(unit + "=" + id));
        assertEquals(List.of("0=4", "3=100"), bound);
    }

    /** One draw that reads it twice needs one copy; the next draw needs a new one, as the first has changed it. */
    @Test
    void oneCopyForADraw() {
        ReadWhileDrawn.attached(COLOUR, 9);
        List<String> bound = new ArrayList<>();
        for (int draw = 0; draw < 2; draw++) LegacyProgramShader.bindUnits(List.of(0, 1, 3), unit -> unit == 1 ? 4 : 9, (unit, id) -> bound.add(unit + "=" + id));
        assertEquals(List.of("0=100", "1=4", "3=100", "0=100", "1=4", "3=100"), bound);
        assertEquals(List.of("5:0 9 into 0 new", "5:0 9 into 100 as before"), calls.all);
    }
}
