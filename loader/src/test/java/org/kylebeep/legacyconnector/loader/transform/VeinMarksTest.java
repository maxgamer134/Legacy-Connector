package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** {@link VeinMarks}: a mod's own generator says at which position it was called, and that it ended, whichever way. */
public class VeinMarksTest implements Opcodes {
    private static final List<LegacyVersion> BOTH = List.of(LegacyVersion.V1_7_10, LegacyVersion.V1_12_2);
    public static final List<String> SAID = new ArrayList<>();

    /** Stands for the runtime's classes. */
    public static final class Runtime {
        public static void enter(int x, int y, int z) {
            SAID.add("enter " + x + " " + y + " " + z);
        }

        public static void enter(Pos p) {
            SAID.add("enter " + p);
        }

        public static void exit() {
            SAID.add("exit");
        }

        /** The two of {@link BuildingMarks}. */
        public static void enter(Object building) {
            SAID.add("building");
        }

        public static void exit(Object building) {
            SAID.add("built");
        }
    }

    /** Stands for the shim's world. */
    public static final class World {}

    /** Stands for the shim's position. */
    public record Pos(int x, int y, int z) {
        @Override
        public String toString() {
            return x + " " + y + " " + z;
        }
    }

    /** Stands for the shim's world generator. */
    public static class Generator {}

    @BeforeEach
    void quiet() {
        SAID.clear();
    }

    private static String feature(LegacyVersion v, String name) {
        return v.linkPrefix() + "net/minecraft/world/gen/feature/" + name;
    }

    private static String desc(LegacyVersion v) {
        return "(L" + v.linkPrefix() + "net/minecraft/world/World;Ljava/util/Random;" + (v == LegacyVersion.V1_7_10 ? "III" : "L" + v.linkPrefix() + "net/minecraft/util/math/BlockPos;") + ")Z";
    }

    private static int marked(ClassNode n, LegacyVersion v) {
        return VeinMarks.apply(n, hierarchy(v), v);
    }

    private static Hierarchy hierarchy(LegacyVersion v) {
        Map<String, ClassInfo> shim = new HashMap<>();
        String object = "java/lang/Object", generator = feature(v, "WorldGenerator"), minable = feature(v, "WorldGenMinable");
        shim.put(object, new ClassInfo(object, null, List.of(), ACC_PUBLIC));
        shim.put(generator, new ClassInfo(generator, object, List.of(), ACC_PUBLIC));
        shim.put(minable, new ClassInfo(minable, generator, List.of(), ACC_PUBLIC));
        shim.put("mod/Base", new ClassInfo("mod/Base", generator, List.of(), ACC_PUBLIC));
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), v);
    }

    /** {@code boolean generate(World, Random, position) { while (true) { if (random == null) throw new IllegalStateException(); return world != null; } }} */
    private static ClassNode vein(LegacyVersion v, String parent, int access, String desc) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "mod/Vein";
        n.superName = parent;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, parent, "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(1, 1);
        n.methods.add(init);
        MethodNode m = new MethodNode(access, "generate", desc, null, null);
        Label some = new Label(), no = new Label();
        m.visitVarInsn(ALOAD, 2);
        m.visitJumpInsn(IFNONNULL, some);
        m.visitTypeInsn(NEW, "java/lang/IllegalStateException");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
        m.visitInsn(ATHROW);
        m.visitLabel(some);
        m.visitFrame(F_SAME, 0, null, 0, null);
        m.visitVarInsn(ALOAD, 1);
        m.visitJumpInsn(IFNULL, no);
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitLabel(no);
        m.visitFrame(F_SAME, 0, null, 0, null);
        m.visitInsn(ICONST_0);
        m.visitInsn(IRETURN);
        m.visitMaxs(2, 6);
        n.methods.add(m);
        return n;
    }

    /** The class as the game loads it (its frames are checked by the machine), with this test's classes in the place of the runtime's. */
    private static Object call(ClassNode n, LegacyVersion v, World world, Random random) throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        Map<String, String> names = Map.of(BuildingMarks.RUNTIME, Type.getInternalName(Runtime.class), VeinMarks.RUNTIME, Type.getInternalName(Runtime.class), VeinMarks.RUNTIME_1122, Type.getInternalName(Runtime.class),
                v.linkPrefix() + "net/minecraft/world/World", Type.getInternalName(World.class), v.linkPrefix() + "net/minecraft/util/math/BlockPos", Type.getInternalName(Pos.class),
                feature(v, "WorldGenerator"), Type.getInternalName(Generator.class));
        n.accept(new ClassRemapper(w, new Remapper(ASM9) {
            @Override
            public String map(String name) {
                return names.getOrDefault(name, name);
            }
        }));
        byte[] bytes = w.toByteArray();
        Object made = new ClassLoader(VeinMarksTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("mod.Vein", bytes, 0, bytes.length);
            }
        }.define().getConstructor().newInstance();
        return v == LegacyVersion.V1_7_10
                ? made.getClass().getMethod("generate", World.class, Random.class, int.class, int.class, int.class).invoke(made, world, random, 5, -6, 7)
                : made.getClass().getMethod("generate", World.class, Random.class, Pos.class).invoke(made, world, random, new Pos(5, -6, 7));
    }

    @Test
    void theCallSaysItsPositionAndItsEnd() throws Exception {
        for (LegacyVersion v : BOTH) {
            SAID.clear();
            ClassNode n = vein(v, feature(v, "WorldGenerator"), ACC_PUBLIC, desc(v));
            assertEquals(1, marked(n, v), v.toString());
            assertEquals(true, call(n, v, new World(), new Random()), v.toString());
            assertEquals(false, call(n, v, null, new Random()), v.toString());
            assertEquals(List.of("enter 5 -6 7", "exit", "enter 5 -6 7", "exit"), SAID, v.toString());
        }
    }

    @Test
    void anExceptionEndsItToo() throws Exception {
        for (LegacyVersion v : BOTH) {
            SAID.clear();
            ClassNode n = vein(v, feature(v, "WorldGenerator"), ACC_PUBLIC, desc(v));
            marked(n, v);
            Throwable t = assertThrows(InvocationTargetException.class, () -> call(n, v, new World(), null)).getCause();
            assertEquals(IllegalStateException.class, t.getClass());
            assertEquals(List.of("enter 5 -6 7", "exit"), SAID, v.toString());
        }
    }

    /** Every class built on the API's generator itself gets both marks, in this order. */
    @Test
    void theMarkOfABuildingGoesAroundIt() throws Exception {
        for (LegacyVersion v : BOTH) {
            SAID.clear();
            ClassNode n = vein(v, feature(v, "WorldGenerator"), ACC_PUBLIC, desc(v));
            assertEquals(1, marked(n, v), v.toString());
            assertEquals(1, BuildingMarks.apply(n, hierarchy(v), v), v.toString());
            assertEquals(true, assertDoesNotThrow(() -> call(n, v, new World(), new Random()), "the machine takes the class, " + v), v.toString());
            assertEquals(List.of("building", "enter 5 -6 7", "exit", "built"), SAID, v.toString());
            SAID.clear();
            Throwable t = assertThrows(InvocationTargetException.class, () -> call(n, v, new World(), null)).getCause();
            assertEquals(IllegalStateException.class, t.getClass());
            assertEquals(List.of("building", "enter 5 -6 7", "exit", "built"), SAID, "ended by an exception, " + v);
        }
    }

    /** A handler of the mod's own that knows no variable any more, as a program that shrinks jars leaves it. */
    @Test
    void aMethodThatForgetsItsObjectGetsTheVeinsMarkOnly() {
        for (LegacyVersion v : BOTH) {
            SAID.clear();
            ClassNode n = vein(v, feature(v, "WorldGenerator"), ACC_PUBLIC, desc(v));
            MethodNode m = n.methods.get(1);
            var from = new org.objectweb.asm.tree.LabelNode();
            var handler = new org.objectweb.asm.tree.LabelNode();
            m.instructions.insert(from);
            m.instructions.add(handler);
            m.instructions.add(new org.objectweb.asm.tree.FrameNode(F_FULL, 0, new Object[0], 1, new Object[] {"java/lang/Throwable"}));
            m.instructions.add(new org.objectweb.asm.tree.InsnNode(ATHROW));
            m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(from, handler, handler, null));
            assertEquals(1, marked(n, v), v.toString());
            assertEquals(0, BuildingMarks.apply(n, hierarchy(v), v), v.toString());
            assertEquals(true, assertDoesNotThrow(() -> call(n, v, new World(), new Random()), "the machine takes the class, " + v), v.toString());
            assertEquals(List.of("enter 5 -6 7", "exit"), SAID, v.toString());
        }
    }

    @Test
    void generatorsOfEveryDepthAndNothingElse() {
        for (LegacyVersion v : BOTH) {
            assertEquals(1, marked(vein(v, "mod/Base", ACC_PUBLIC, desc(v)), v), "built on a mod's base class, " + v);
            assertEquals(1, marked(vein(v, feature(v, "WorldGenMinable"), ACC_PUBLIC, desc(v)), v), "built on the game's vein, " + v);
            assertEquals(0, marked(vein(v, "java/lang/Object", ACC_PUBLIC, desc(v)), v), "no world generator, " + v);
            assertEquals(0, marked(vein(v, "mod/Base", ACC_PUBLIC, desc(v).replace(")Z", "I)Z")), v), "another method, " + v);
            assertEquals(0, marked(vein(v, "mod/Base", ACC_PUBLIC | ACC_STATIC, desc(v)), v), "a static one, " + v);
        }
    }
}
