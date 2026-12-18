package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

/** S rows: a @ModifyArg into 1.19.2's GUI text path (Font.drawInternal with a matrix) moves with its call to 1.21.1's drawInBatch -> drawInternal. */
class ScopedRetarget1201Test {
    private static final String FONT = "net/minecraft/client/gui/Font";
    private static final String OLD = "drawInternal(Ljava/lang/String;FFILorg/joml/Matrix4f;ZZ)I";
    private static final String OLD_AT = "L" + FONT + ";drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;ZIIZ)I";
    private static final String NEW = "drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I";
    private static final String NEW_AT = "L" + FONT
            + ";drawInternal(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I";

    private static AnnotationNode modifyArg(String method, String target, Integer index) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", target));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyArg;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method)), "at", at));
        if (index != null) a.values.addAll(List.of("index", index));
        return a;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static final MethodNode COLOUR_HANDLER = new MethodNode(1, "modifyColor", "(I)I", null, null);

    @Test
    void theColourOfTheGuiTextPathMovesWithItsCall() {
        AnnotationNode a = modifyArg(OLD, OLD_AT, 3);
        assertTrue(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(a), List.of(FONT), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(NEW), value(a, "method"));
        assertEquals(NEW_AT, value((AnnotationNode) value(a, "at"), "target"));
    }

    @Test
    void anArgumentOfAnotherTypeOrNoIndexIsLeftAlone() {
        // index 5 of the new call is the matrix: an int handler would modify another value
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(modifyArg(OLD, OLD_AT, 5)), List.of(FONT), "test", new InjectionRepair.Counts()));
        // without an index Mixin picks the argument by type, and the new call has three ints
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(modifyArg(OLD, OLD_AT, null)), List.of(FONT), "test", new InjectionRepair.Counts()));
    }

    @Test
    void otherOverloadsAndOtherCallsAreLeftAlone() {
        String host = "drawInternal(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I";
        AnnotationNode same = modifyArg(host, "L" + FONT + ";renderText(Ljava/lang/String;)F", 0);
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(same), List.of(FONT), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(host), value(same, "method"));
        AnnotationNode otherCall = modifyArg(OLD, "L" + FONT + ";isBidirectional()Z", 3);
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(otherCall), List.of(FONT), "test", new InjectionRepair.Counts()));
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(modifyArg(OLD, OLD_AT, 3)), List.of("net/minecraft/client/gui/GuiGraphics"), "test",
                new InjectionRepair.Counts()));
    }
}
