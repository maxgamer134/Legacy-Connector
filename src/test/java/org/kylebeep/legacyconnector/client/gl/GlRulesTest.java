package org.kylebeep.legacyconnector.client.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** A draw as the game makes it has no finding; each test changes one thing. */
class GlRulesTest {
    private static final GlDraw.Memory VERTICES = new GlDraw.Memory(4, 80, false), INDICES = new GlDraw.Memory(5, 12, false);
    private static final GlDraw.Input POSITION = input("Position", false, true, false, VERTICES, 0), LIGHT = input("UV2", true, true, true, VERTICES, 16);
    private static final GlDraw.Texture BLOCKS = new GlDraw.Texture("Sampler0", "sampler2D", 0, 7, true, null);
    private static final GlDraw.Range FOUR = new GlDraw.Range(0, 3, 1, INDICES, 0, 12);

    private static GlDraw.Input input(String name, boolean whole, boolean on, boolean arrayWhole, GlDraw.Memory memory, long offset) {
        return new GlDraw.Input(name, whole, on, arrayWhole, memory, offset, 20, 4, 0);
    }

    private static GlDraw draw(List<GlDraw.Input> inputs, List<GlDraw.Texture> textures, List<GlDraw.Attached> attached, GlDraw.Range range) {
        return new GlDraw(3, true, 2, inputs, textures, 9, true, attached, List.of(), range, List.of());
    }

    private static List<String> inputs(GlDraw.Input... inputs) {
        return GlCheck.texts(draw(List.of(inputs), List.of(BLOCKS), List.of(), FOUR));
    }

    private static List<String> textures(GlDraw.Texture... textures) {
        return GlCheck.texts(draw(List.of(POSITION), List.of(textures), List.of(new GlDraw.Attached("colour 0", 8)), FOUR));
    }

    @Test
    void aProperDrawHasNoFinding() {
        assertEquals(List.of(), inputs(POSITION, LIGHT));
        assertEquals(List.of(), textures(BLOCKS, new GlDraw.Texture("Sampler2", "sampler2D", 2, 6, true, null)));
        // two samplers of one type may share a unit
        assertEquals(List.of(), textures(BLOCKS, new GlDraw.Texture("Again", "sampler2D", 0, 7, true, null)));
    }

    @Test
    void theProgramTheArraysAndTheTarget() {
        var none = new GlDraw(0, false, 0, List.of(), List.of(), 9, false, List.of(), List.of(1), null, List.of("blending is on, OpenGL has it off"));
        assertEquals(List.of("drawn without a program", "drawn without a vertex array object", "drawn into an incomplete framebuffer",
                "draw buffer 1 is written, and the fragment shader has no output for it: its colour is undefined", "the game believes blending is on, OpenGL has it off"),
                GlCheck.texts(none));
        assertEquals(List.of("drawn with a program that is not linked"), GlCheck.texts(new GlDraw(3, false, 2, List.of(), List.of(), 0, true, List.of(), List.of(), null, List.of())));
    }

    @Test
    void anInputWithoutItsArray() {
        var off = GlRules.of(draw(List.of(input("UV1", true, false, false, null, 0), input("Color", false, false, false, null, 0)), List.of(), List.of(), FOUR));
        assertEquals(List.of("HIGH", "LOW"), off.stream().map(GlRules.Finding::severity).toList());
        assertEquals(List.of("vertex input Position has an array without a buffer"), inputs(input("Position", false, true, false, new GlDraw.Memory(0, -1, false), 0)));
        assertEquals(List.of("vertex input UV2 takes whole numbers, its array gives fractions"), inputs(input("UV2", true, true, false, VERTICES, 16)));
        assertEquals(List.of("vertex input Normal takes fractions, its array gives whole numbers"), inputs(input("Normal", false, true, true, VERTICES, 16)));
    }

    @Test
    void theEndOfABuffer() {
        assertEquals(1, inputs(input("UV2", true, true, true, VERTICES, 17)).size()); // the last vertex ends a byte too late
        assertEquals(List.of(), inputs(input("UV2", true, true, true, new GlDraw.Memory(4, -1, false), 17))); // a size nobody knows
        var instance = new GlDraw.Input("Place", false, true, false, new GlDraw.Memory(4, 20, false), 0, 20, 20, 1);
        assertEquals(List.of(), inputs(instance)); // one per instance, and there is one
        var late = new GlDraw.Range(0, 3, 1, INDICES, 2, 12);
        assertEquals(List.of("indices are read past the end of their buffer: 14 of 12 bytes"), GlCheck.texts(draw(List.of(), List.of(), List.of(), late)));
        var held = new GlDraw.Memory(4, 80, true);
        assertEquals(List.of("vertex input Position reads a buffer that is mapped"), inputs(input("Position", false, true, false, held, 0)));
        assertEquals(List.of("the index buffer is mapped"), GlCheck.texts(draw(List.of(), List.of(), List.of(), new GlDraw.Range(0, 3, 1, held, 0, 12))));
    }

    @Test
    void theTextures() {
        assertEquals(List.of("sampler2D Sampler0 reads a unit without a texture"), textures(new GlDraw.Texture("Sampler0", "sampler2D", 0, 0, false, null)));
        assertEquals(List.of("sampler2D Sampler0 reads a texture that never got a picture"), textures(new GlDraw.Texture("Sampler0", "sampler2D", 0, 7, false, null)));
        assertEquals(List.of("sampler2D Sampler0 reads an incomplete texture: level 1 is missing"),
                textures(new GlDraw.Texture("Sampler0", "sampler2D", 0, 7, true, "level 1 is missing")));
        assertEquals(List.of("sampler2D Sampler0 reads the texture that is drawn into as colour 0"), textures(new GlDraw.Texture("Sampler0", "sampler2D", 0, 8, true, null)));
        assertTrue(textures(BLOCKS, new GlDraw.Texture("Shadow", "sampler2DShadow", 0, 7, true, null)).get(0).contains("the same texture unit"));
    }
}
