package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * 1.7.10's TextureManager.bindTexture bound the texture in GL at once (TextureUtil.bindTexture, glBindTexture); here the name is only noted. Every GL call
 * that reads or changes the bound texture itself has to bind it first, or it reads another one. A test has no GL: the order is read from the classes.
 */
class BoundTextureCallsTest {
    private static final Set<String> CALLS = Set.of("glGetTexImage", "glGetTexLevelParameteriv", "glGetTexLevelParameterfv", "glGetTexLevelParameteri", "glGetTexLevelParameterf",
            "glGetTexParameteriv", "glGetTexParameterfv", "glGetTexParameteri", "glGetTexParameterf", "glTexParameteriv", "glTexParameterfv", "glTexImage2D", "glTexSubImage2D",
            "glGenerateMipmap");
    private static final String SHIM = "legacyconnector/v1_7_10/org/lwjgl/opengl/";

    private static ClassNode read(String name) throws Exception {
        var node = new ClassNode();
        try (var in = BoundTextureCallsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }

    @Test
    void theTextureIsBoundBeforeItIsReadOrChanged() throws Exception {
        List<String> without = new ArrayList<>();
        Set<String> seen = new TreeSet<>();
        for (String type : List.of("GL11", "GL11Guard", "GL30")) {
            for (var m : read(SHIM + type).methods) {
                if (!CALLS.contains(m.name)) continue;
                boolean bound = false;
                for (var insn : m.instructions) {
                    if (!(insn instanceof MethodInsnNode call)) continue;
                    if (call.name.equals("mcc$bindForGl") || call.name.equals("_bindTexture")) bound = true;
                    boolean gl = call.owner.startsWith("org/lwjgl/opengl/") || call.owner.equals("org/kylebeep/legacyconnector/core/glsl/OldGlTextures")
                            || call.owner.equals(SHIM + "GL11Guard") && type.equals("GL11");
                    if (!gl || !CALLS.contains(call.name)) continue;
                    seen.add(call.name);
                    // the ones GL11 hides, for its own class: it binds before it calls them
                    boolean hidden = type.equals("GL11Guard") && m.name.matches("glTex(Sub)?Image2D") && m.desc.matches(".*Ljava/nio/(Byte|Int)Buffer;\\)V");
                    // these bind in the method they go on to
                    boolean passedOn = type.equals("GL11") && call.owner.equals(SHIM + "GL11Guard") && call.name.startsWith("glGet");
                    if (!bound && !hidden && !passedOn) without.add(type + "." + m.name + m.desc);
                }
            }
        }
        assertEquals(List.of(), without);
        assertTrue(seen.containsAll(CALLS), () -> "all of them were looked at: " + seen);
    }

    /** GL took a filter given as a float for the same as one given as an int: both go through the call that remembers it for the draws. */
    @Test
    void aFilterGivenAsAFloatIsRememberedToo() throws Exception {
        var method = read(SHIM + "GL11").methods.stream().filter(m -> m.name.equals("glTexParameterf")).findFirst().orElseThrow();
        List<Object> filters = new ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof org.objectweb.asm.tree.IntInsnNode number) filters.add(number.operand);
            if (insn instanceof MethodInsnNode call && call.owner.equals(SHIM + "GL11") && call.name.equals("glTexParameteri")) {
                assertEquals(List.of(0x2801, 0x2800), filters, "asked for before the call");
                return;
            }
        }
        org.junit.jupiter.api.Assertions.fail("glTexParameterf does not go on to glTexParameteri: " + filters);
    }

    /** DynamicTexture.updateDynamicTexture bound its texture, set its filters to nearest and left it bound (TextureUtil.uploadTexture). */
    @Test
    void anUploadedDynamicTextureIsTheBoundOne() throws Exception {
        for (String version : List.of("v1_7_10", "v1_12_2")) {
            var method = read("legacyconnector/" + version + "/net/minecraft/client/renderer/texture/DynamicTexture").methods.stream()
                    .filter(m -> m.name.equals("updateDynamicTexture")).findFirst().orElseThrow();
            List<String> calls = new ArrayList<>();
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && (call.name.equals("show") || call.name.equals("uploaded") || call.name.equals("mcc$boundById"))) calls.add(call.name);
            }
            assertEquals(List.of("show", "uploaded", "mcc$boundById"), calls, version);
        }
    }
}
