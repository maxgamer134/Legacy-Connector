package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The rows that give a JEI 5 to 9 recipe category and plugin what JEI 19 asks for ({@code forward/1.18.2/lib-*.tsv}). */
class Jei7RowsTest {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_18_2/jei7/";
    private static final String CATEGORY = "mezz/jei/api/recipe/category/IRecipeCategory";
    private static final String RL = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;";

    private static MethodNode method(ClassNode node, int access, String name, String desc) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        m.maxStack = 8;
        m.maxLocals = 8;
        node.methods.add(m);
        return m;
    }

    private static void migrate(ClassNode node) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.loadChain(ForwardStage.chainFrom("1.18.2")));
    }

    @Test
    void anOldRecipeCategoryAnswersTheNewMethods() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Category";
        node.superName = "java/lang/Object";
        node.interfaces.add(CATEGORY);
        for (String[] m : new String[][] {{"getUid", "()" + RL}, {"getTitle", "()Ljava/lang/String;"}}) {
            MethodNode old = method(node, Opcodes.ACC_PUBLIC, m[0], m[1]);
            old.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            old.instructions.add(new InsnNode(Opcodes.ARETURN));
        }
        method(node, Opcodes.ACC_PUBLIC, "draw", "(Ljava/lang/Object;" + POSE + "DD)V").instructions.add(new InsnNode(Opcodes.RETURN));
        migrate(node);
        assertTrue(node.interfaces.contains(HELPER + "Jei7Category"), node.interfaces.toString());
        List<String> methods = node.methods.stream().map(m -> m.name + m.desc).toList();
        assertTrue(methods.contains("getTitle()Lnet/minecraft/network/chat/Component;"), methods.toString());
        assertTrue(methods.contains("draw(Ljava/lang/Object;Lmezz/jei/api/gui/ingredient/IRecipeSlotsView;Lnet/minecraft/client/gui/GuiGraphics;DD)V"),
                methods.toString());
    }

    @Test
    void registrationByCategoryIdReachesTheHelper() {
        String registration = "mezz/jei/api/registration/IRecipeRegistration";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Plugin";
        node.superName = "java/lang/Object";
        MethodNode m = method(node, Opcodes.ACC_STATIC, "register", "(L" + registration + ";Ljava/util/Collection;" + RL + ")V");
        for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, registration, "addRecipes", "(Ljava/util/Collection;" + RL + ")V", true));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        migrate(node);
        MethodInsnNode call = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i)
                .findFirst().orElseThrow();
        assertEquals(HELPER + "Jei7.addRecipes", call.owner + "." + call.name);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
    }

    @Test
    void aSubtypeInterpreterIsRegisteredThroughTheHelper() {
        String registration = "mezz/jei/api/registration/ISubtypeRegistration";
        String desc = "(Lnet/minecraft/world/item/Item;L" + HELPER + "SubtypeInterpreter7;)V";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Plugin";
        node.superName = "java/lang/Object";
        MethodNode m = method(node, Opcodes.ACC_STATIC, "register", "(L" + registration + ";Lnet/minecraft/world/item/Item;L" + HELPER + "SubtypeInterpreter7;)V");
        for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, registration, "registerSubtypeInterpreter", desc, true));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        migrate(node);
        MethodInsnNode call = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i)
                .findFirst().orElseThrow();
        assertEquals(HELPER + "Jei7.registerSubtypeInterpreter", call.owner + "." + call.name);
    }

    /** Every row that names a static helper of the layer finds a method of the shape the rewritten call has. */
    @Test
    void theHelpersHaveTheShapesTheRowsCall() throws Exception {
        String rows;
        try (var in = getClass().getResourceAsStream("/legacyconnector/forward/1.18.2/lib-calls.tsv")) {
            rows = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        int checked = 0;
        for (String line : rows.split("\\R")) {
            String[] f = line.split("\t");
            if (!line.startsWith("mezz/jei/api/") || !f[3].startsWith(HELPER)) continue;
            ClassNode helper = new ClassNode();
            try (var in = getClass().getResourceAsStream("/" + f[3] + ".class")) {
                new org.objectweb.asm.ClassReader(in).accept(helper, org.objectweb.asm.ClassReader.SKIP_CODE);
            }
            String instance = "(L" + f[0] + ";" + f[2].substring(1);
            assertTrue(helper.methods.stream().anyMatch(m -> m.name.equals(f[4]) && (m.desc.equals(instance) || m.desc.equals(f[2]))), line);
            checked++;
        }
        assertTrue(checked > 60, String.valueOf(checked));
    }

    public static final class Broken {
        public Broken(String why, long unused) {
            throw new IllegalStateException(why);
        }
    }

    @Test
    void aCategoryThatCannotBeMadeDoesNotEndTheRegistration() throws Exception {
        String registration = "mezz/jei/api/registration/IRecipeCategoryRegistration";
        String broken = org.objectweb.asm.Type.getInternalName(Broken.class);
        ClassNode plugin = new ClassNode();
        plugin.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "lc/test/Plugin", null, "java/lang/Object", null);
        MethodNode m = method(plugin, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "registerCategories", "(L" + registration + ";)V");
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, broken));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("no icon"));
        m.instructions.add(new InsnNode(Opcodes.LCONST_1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, broken, "<init>", "(Ljava/lang/String;J)V", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        assertEquals(1, JeiCategories1182Pass.apply(plugin, broken::equals));
        var writer = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        plugin.accept(writer);
        byte[] bytes = writer.toByteArray();
        Class<?> loaded = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("lc.test.Plugin", bytes, 0, bytes.length);
            }
        }.define();
        java.util.Arrays.stream(loaded.getMethods()).filter(x -> x.getName().equals("registerCategories")).findFirst().orElseThrow()
                .invoke(null, new Object[] {null});
    }
}
