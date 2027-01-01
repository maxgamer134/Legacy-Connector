package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Label;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** 1.8.9's particles were entities: one handed to a method that takes an entity is an entity during the call. */
class ParticleEntities189Test {
    private static final String SHIM = "legacyconnector/v1_12_2/net/minecraft/";
    private static final String ENTITY = "L" + SHIM + "entity/Entity;", PARTICLE = SHIM + "client/particle/Particle";

    private static ClassNode type(String name, String superName) {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.access = ACC_PUBLIC;
        c.name = name;
        c.superName = superName;
        return c;
    }

    private static Hierarchy hierarchy() {
        Hierarchy h = new Hierarchy(new ShimIndex(Map.of()), null, Map.of(), LegacyVersion.V1_12_2);
        for (String[] c : new String[][] {{PARTICLE, "java/lang/Object"}, {"mod/Steam", PARTICLE}, {"mod/Drop", PARTICLE}, {"mod/Cow", SHIM + "entity/Entity"},
                {SHIM + "entity/Entity", "java/lang/Object"}}) h.addLocal(ClassInfo.of(type(c[0], c[1])));
        return h;
    }

    private static ClassNode user(java.util.function.Consumer<MethodNode> body) {
        ClassNode user = type("mod/User", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Lmod/Steam;Lmod/Drop;Lmod/Cow;[Lmod/Steam;Z)V", null, null);
        body.accept(m);
        m.visitInsn(RETURN);
        m.visitMaxs(8, 5);
        user.methods.add(m);
        return user;
    }

    private static List<String> calls(ClassNode user) {
        List<String> out = new ArrayList<>();
        for (var in : user.methods.get(0).instructions) if (in instanceof MethodInsnNode call) out.add(call.name);
        return out;
    }

    @Test
    void aParticleArgumentIsAnEntityDuringTheCall() {
        ClassNode user = user(m -> {
            m.visitVarInsn(ALOAD, 0);
            m.visitLdcInsn(2.0D);
            m.visitVarInsn(ALOAD, 2);
            m.visitMethodInsn(INVOKESTATIC, "mod/Util", "push", "(" + ENTITY + "D" + ENTITY + ")V", false);
        });
        assertEquals(1, ParticleEntities189.apply(user, hierarchy(), LegacyVersion.V1_8_9));
        assertEquals(List.of("of", "push", "back"), calls(user), "the cow is an entity already");
        MethodNode m = user.methods.get(0);
        assertEquals(9, m.maxLocals);
        assertEquals(0, ParticleEntities189.apply(user, hierarchy(), LegacyVersion.V1_8_9), "an entity by now");
    }

    @Test
    void aConstructorsResultStaysOnTheStack() {
        ClassNode user = user(m -> {
            m.visitTypeInsn(NEW, SHIM + "util/math/BlockPos");
            m.visitInsn(DUP);
            m.visitVarInsn(ALOAD, 3);
            m.visitInsn(ICONST_0);
            m.visitInsn(AALOAD);
            m.visitMethodInsn(INVOKESPECIAL, SHIM + "util/math/BlockPos", "<init>", "(" + ENTITY + ")V", false);
            m.visitInsn(POP);
        });
        assertEquals(1, ParticleEntities189.apply(user, hierarchy(), LegacyVersion.V1_8_9));
        assertEquals(List.of("of", "<init>", "back"), calls(user));
    }

    @Test
    void eitherOfTwoParticlesIsOne() {
        ClassNode user = user(m -> {
            Label other = new Label(), end = new Label();
            m.visitVarInsn(ILOAD, 4);
            m.visitJumpInsn(IFEQ, other);
            m.visitVarInsn(ALOAD, 0);
            m.visitJumpInsn(GOTO, end);
            m.visitLabel(other);
            m.visitVarInsn(ALOAD, 1);
            m.visitLabel(end);
            m.visitMethodInsn(INVOKESTATIC, "mod/Util", "see", "(" + ENTITY + ")V", false);
        });
        assertEquals(1, ParticleEntities189.apply(user, hierarchy(), LegacyVersion.V1_8_9));
    }

    @Test
    void newerJarsAndEntitiesKeepTheirCalls() {
        java.util.function.Consumer<MethodNode> body = m -> {
            m.visitVarInsn(ALOAD, 2);
            m.visitMethodInsn(INVOKESTATIC, "mod/Util", "see", "(" + ENTITY + ")V", false);
        };
        assertEquals(0, ParticleEntities189.apply(user(body), hierarchy(), LegacyVersion.V1_8_9));
        assertEquals(0, ParticleEntities189.apply(user(m -> {
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKESTATIC, "mod/Util", "see", "(" + ENTITY + ")V", false);
        }), hierarchy(), LegacyVersion.V1_9_4));
    }
}
