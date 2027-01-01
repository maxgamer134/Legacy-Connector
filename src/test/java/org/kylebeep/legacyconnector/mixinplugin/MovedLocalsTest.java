package org.kylebeep.legacyconnector.mixinplugin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A handler that captures locals finds those it reads in 1.21.1's layout of the method, or stays skipped when that would be a guess. */
public class MovedLocalsTest implements Opcodes {
    private static final Type I = Type.INT_TYPE, J = Type.LONG_TYPE, Z = Type.BOOLEAN_TYPE, ITERATOR = type("java/util/Iterator"), POS = type("game/Pos"), STATE = type("game/State"),
            HIT = type("game/Hit"), BLOCK_HIT = type("game/BlockHit"), LIST = type("java/util/List");
    private static final BiPredicate<Type, Type> BELOW = (a, b) -> a.equals(BLOCK_HIT) && b.equals(HIT);

    private static Type type(String name) {
        return Type.getObjectType(name);
    }

    private static int[] places(List<Type> wanted, String read, List<Type> layout) {
        boolean[] r = new boolean[read.length()];
        for (int i = 0; i < r.length; i++) r[i] = read.charAt(i) == 'x';
        return MovedLocals.places(wanted, r, layout, BELOW);
    }

    @Test
    void aVariableTheHandlerDoesNotReadMayBeGone() {
        assertArrayEquals(new int[] {-1, -1, -1, -1, 3}, places(List.of(Z, Z, ITERATOR, POS, STATE), "....x", List.of(Z, Z, POS, STATE)));
        assertArrayEquals(new int[] {-1, 0}, places(List.of(POS, STATE), ".x", List.of(STATE, LIST, Z)));
    }

    @Test
    void aVariableOfAnotherTypeStandsAtItsPlace() {
        assertArrayEquals(new int[] {-1, 1, -1, 3}, places(List.of(STATE, I, I, I), ".x.x", List.of(STATE, I, J, I, I)));
        assertArrayEquals(new int[] {0, 1}, places(List.of(LIST, HIT), "xx", List.of(LIST, BLOCK_HIT)));
    }

    @Test
    void nothingIsGuessed() {
        assertNull(places(List.of(POS, POS), "x.", List.of(POS)), "which of the two is left?");
        assertNull(places(List.of(POS, Z), "x.", List.of(POS, POS)), "a second one came: the old one may have moved");
        assertNull(places(List.of(STATE, POS), ".x", List.of(Z, Z, POS)), "it is not among the variables Mixin passes");
        assertNull(places(List.of(POS, STATE), "xx", List.of(STATE, POS)), "the order changed");
        assertNull(places(List.of(BLOCK_HIT), "x", List.of(HIT)), "any hit is no block hit");
    }

    public static String seen;

    /** The surrogate runs: it hands the arguments, the callback and the variables that are there to the handler. */
    @Test
    void theSurrogateCallsTheHandler() throws Exception {
        for (boolean isStatic : new boolean[] {true, false}) {
            String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
            ClassNode mixin = new ClassNode();
            mixin.visit(V21, ACC_PUBLIC, "moved/Mixin", null, "java/lang/Object", null);
            var init = mixin.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
            init.visitVarInsn(ALOAD, 0);
            init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            init.visitInsn(RETURN);
            init.visitMaxs(1, 1);
            MethodNode handler = (MethodNode) mixin.visitMethod(ACC_PUBLIC | (isStatic ? ACC_STATIC : 0), "hook", "(J" + callback + "Ljava/util/Iterator;DLjava/lang/CharSequence;)V", null, null);
            int first = isStatic ? 0 : 1;
            handler.visitVarInsn(LLOAD, first);
            handler.visitVarInsn(DLOAD, first + 4);
            handler.visitVarInsn(ALOAD, first + 6);
            handler.visitMethodInsn(INVOKESTATIC, "org/kylebeep/legacyconnector/mixinplugin/MovedLocalsTest", "see", "(JDLjava/lang/CharSequence;)V", false);
            handler.visitInsn(RETURN);
            handler.visitMaxs(6, 8);
            MethodNode target = new MethodNode(ACC_PUBLIC, "run", "(J)V", null, null);
            Type text = Type.getType(String.class), chars = Type.getType(CharSequence.class), number = Type.DOUBLE_TYPE;
            List<MethodNode> added = MovedLocals.add(mixin, handler, target, List.of(List.of(number, text, I), List.of(text), List.of(ITERATOR, number, chars)),
                    (a, b) -> a.equals(text) && b.equals(chars));
            assertEquals(List.of("(J" + callback + "DLjava/lang/String;I)V"), added.stream().map(m -> m.desc).toList());
            assertEquals(mixin.methods.indexOf(handler) + 1, mixin.methods.indexOf(added.get(0)));
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            mixin.accept(writer);
            byte[] code = writer.toByteArray();
            Class<?> made = new ClassLoader(MovedLocalsTest.class.getClassLoader()) {
                Class<?> define() {
                    return defineClass("moved.Mixin", code, 0, code.length);
                }
            }.define();
            var info = Class.forName("org.spongepowered.asm.mixin.injection.callback.CallbackInfo");
            seen = null;
            made.getMethod("hook", long.class, info, double.class, String.class, int.class).invoke(made.getConstructor().newInstance(), 7L, null, 2.5, "there", 3);
            assertEquals("7 2.5 there", seen);
        }
    }

    public static void see(long argument, double number, CharSequence text) {
        seen = argument + " " + number + " " + text;
    }

    @Test
    void aHandlerOfAnotherMethodIsLeftAlone() {
        MethodNode handler = new MethodNode(ACC_PUBLIC, "hook", "(ILorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;Ljava/util/List;)V", null, null);
        ClassNode mixin = new ClassNode();
        mixin.name = "moved/Mixin";
        mixin.methods = new ArrayList<>(List.of(handler));
        assertEquals(List.of(), MovedLocals.add(mixin, handler, new MethodNode(ACC_PUBLIC, "run", "(J)V", null, null), List.of(List.of(I, LIST)), BELOW));
    }
}
