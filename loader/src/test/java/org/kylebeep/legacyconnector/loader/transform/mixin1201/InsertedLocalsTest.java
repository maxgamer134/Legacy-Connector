package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A capturing {@code @Inject} into a method that gained locals: the captured types are placed among the new ones, in order. */
class InsertedLocalsTest {
    private static final String CIR = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String POINT = "Lhost/Mob;spawn()V";

    /** {@code tick(boolean)}: a Random, a for-each loop over a list holding a ServerPlayer, then the added event and flag, an int and the hooked call. */
    private static MethodNode tick() {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "tick", "(Z)V", null, null);
        Label start = new Label(), loop = new Label(), body = new Label(), out = new Label(), end = new Label();
        m.visitCode();
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "host/Random", "create", "()Lhost/Random;", false);
        m.visitVarInsn(Opcodes.ASTORE, 2);
        m.visitLabel(start);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "host/Level", "players", "()Ljava/util/Iterator;", false);
        m.visitVarInsn(Opcodes.ASTORE, 3); // the loop's iterator: no name
        m.visitLabel(loop);
        m.visitJumpInsn(Opcodes.GOTO, body);
        m.visitLabel(body);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitVarInsn(Opcodes.ASTORE, 4);
        Label player = new Label();
        m.visitLabel(player);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitVarInsn(Opcodes.ASTORE, 5);
        Label event = new Label();
        m.visitLabel(event);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitVarInsn(Opcodes.ISTORE, 6);
        Label flag = new Label();
        m.visitLabel(flag);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitVarInsn(Opcodes.ISTORE, 7);
        Label count = new Label();
        m.visitLabel(count);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "host/Mob", "spawn", "()V", false);
        m.visitJumpInsn(Opcodes.GOTO, loop);
        m.visitLabel(out);
        m.visitInsn(Opcodes.RETURN);
        m.visitLabel(end);
        m.visitLocalVariable("random", "Lhost/Random;", null, start, end, 2);
        m.visitLocalVariable("player", "Lhost/ServerPlayer;", null, player, out, 4);
        m.visitLocalVariable("event", "Lhost/Event;", null, event, out, 5);
        m.visitLocalVariable("allowed", "Z", null, flag, out, 6);
        m.visitLocalVariable("count", "I", null, count, out, 7);
        m.visitEnd();
        return m;
    }

    private static final HostIndex INDEX = new HostIndex() {
        public boolean hasClass(String owner) {
            return owner.startsWith("host/");
        }

        public List<String> allSupers(String owner) {
            return owner.equals("host/ServerPlayer") ? List.of("host/Player") : List.of();
        }

        public Lookup methods(String owner, String name) {
            return new Lookup(List.of("(Z)V"), List.of("(Z)V"), true);
        }

        public Boolean isStatic(String owner, String name, String desc) {
            return false;
        }

        public Boolean hasField(String owner, String name) {
            return null;
        }

        @Override
        public MethodNode code(String owner, String name, String desc) {
            return tick();
        }
    };

    private static MethodNode run(String desc) {
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "hook", desc, null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", POINT));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("tick(Z)V")), "at", new ArrayList<>(List.of(at)),
                "locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILSOFT"}));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        int last = 1;
        for (Type t : Type.getArgumentTypes(desc)) last += t.getSize();
        h.instructions.add(new VarInsnNode(Opcodes.ILOAD, last - 1)); // the last captured local
        h.instructions.add(new InsnNode(Opcodes.POP));
        h.instructions.add(new InsnNode(Opcodes.RETURN));
        h.maxLocals = last;
        h.maxStack = 1;
        ClassNode node = new ClassNode();
        node.name = "mod/M";
        node.methods = new ArrayList<>(List.of(h));
        CapturedLocals1201.apply(node, List.of("host/Level"), INDEX, new InjectionRepair.Counts());
        return h;
    }

    @Test
    void addedLocalsAreTakenToo() {
        MethodNode h = run("(ZL" + CIR + ";Lhost/Random;Ljava/util/Iterator;Lhost/Player;I)V");
        assertEquals("(ZL" + CIR + ";Lhost/Random;Ljava/util/Iterator;Lhost/ServerPlayer;Lhost/Event;ZI)V", h.desc);
        // the body's read of the count moved with its parameter
        assertEquals(8, ((VarInsnNode) h.instructions.getFirst()).var);
    }

    @Test
    void twoWaysToPlaceLeaveTheHandler() {
        // the int after the Random may be either of the two the method holds there
        List<Type> locals = List.of(Type.INT_TYPE, Type.getObjectType("host/Random"), Type.INT_TYPE, Type.INT_TYPE);
        assertNull(CapturedLocals1201.place(List.of(Type.getObjectType("host/Random"), Type.INT_TYPE), locals, INDEX));
        assertNull(CapturedLocals1201.place(List.of(Type.LONG_TYPE), locals, INDEX));
    }

    @Test
    void aCaptureThatFitsStays() {
        String desc = "(ZL" + CIR + ";Lhost/Random;Ljava/util/Iterator;)V";
        assertEquals(desc, run(desc).desc);
    }
}
