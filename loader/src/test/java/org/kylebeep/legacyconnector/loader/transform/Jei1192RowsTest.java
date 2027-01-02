package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A 1.19.2 mod's recipe viewer code (JEI up to 11 drew with a PoseStack) on JEI 19: its overrides get the new shapes, its calls are forwarded. */
class Jei1192RowsTest implements Opcodes {
    private static final String P = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    private static final String G = "Lnet/minecraft/client/gui/GuiGraphics;";
    private static final String API = "mezz/jei/api/";
    private static final String JEI = "org/kylebeep/legacyconnector/v1_19_2/migrate/Jei1192";

    private static final Mc1201Tables CHAIN = Mc1201Tables.loadChain(ForwardStage.chainFrom("1.19.2"));

    private static MethodNode method(ClassNode n, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.maxLocals = 10;
        m.maxStack = 10;
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        return m;
    }

    private static ClassNode apply(String itf, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "some/mod/Viewer";
        n.superName = "java/lang/Object";
        n.interfaces.add(API + itf);
        method(n, name, desc);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, CHAIN);
        return n;
    }

    private static boolean declares(ClassNode n, String name, String desc) {
        return n.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc));
    }

    @Test
    void oldDrawingMethodsGetTheShapesTheViewerCalls() {
        assertNotNull(find(apply("gui/drawable/IDrawable", "draw", "(" + P + "II)V"), "(" + G + "II)V"));
        String view = "Lmezz/jei/api/gui/ingredient/IRecipeSlotsView;";
        assertNotNull(find(apply("recipe/category/IRecipeCategory", "draw", "(Ljava/lang/Object;" + view + P + "DD)V"),
                "(Ljava/lang/Object;" + view + G + "DD)V"));
        assertNotNull(find(apply("ingredients/IIngredientRenderer", "render", "(" + P + "Ljava/lang/Object;)V"), "(" + G + "Ljava/lang/Object;)V"));
        ClassNode ghost = apply("gui/handlers/IGhostIngredientHandler", "getTargets",
                "(Lnet/minecraft/client/gui/screens/Screen;Ljava/lang/Object;Z)Ljava/util/List;");
        assertEquals(true, declares(ghost, "getTargetsTyped",
                "(Lnet/minecraft/client/gui/screens/Screen;Lmezz/jei/api/ingredients/ITypedIngredient;Z)Ljava/util/List;"));
    }

    private static MethodNode find(ClassNode n, String desc) {
        return n.methods.stream().filter(m -> m.desc.equals(desc)).findFirst().orElse(null);
    }

    @Test
    void callsOnTheViewersDrawablesAreForwarded() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "some/mod/Category";
        n.superName = "java/lang/Object";
        MethodNode m = method(n, "paint", "(L" + API + "gui/drawable/IDrawableAnimated;" + P + ")V");
        MethodInsnNode call = new MethodInsnNode(INVOKEINTERFACE, API + "gui/drawable/IDrawableAnimated", "draw", "(" + P + ")V", true);
        m.instructions.insertBefore(m.instructions.getFirst(), new VarInsnNode(ALOAD, 1));
        m.instructions.insertBefore(m.instructions.getLast(), new VarInsnNode(ALOAD, 2));
        m.instructions.insertBefore(m.instructions.getLast(), call);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, CHAIN);
        MethodInsnNode forwarded = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.name.equals("draw")) forwarded = c;
        assertNotNull(forwarded);
        assertEquals(INVOKESTATIC, forwarded.getOpcode());
        assertEquals(JEI, forwarded.owner);
        assertEquals("(L" + API + "gui/drawable/IDrawableAnimated;" + P + ")V", forwarded.desc);
    }

    /** A pack's own JEI 11 is translated and loaded with its API (the locator names its packages fallback roots): these rows are off for it and for its plugins. */
    @Test
    void aPacksOwnOldViewerKeepsTheOldShapes() {
        Mc1201Tables.setFallbackRoots(java.util.Set.of("mezz/jei/api/"));
        try {
            Mc1201Tables hosted = Mc1201Tables.loadChain(ForwardStage.chainFrom("1.19.2"));
            ClassNode n = new ClassNode();
            n.version = V17;
            n.access = ACC_PUBLIC;
            n.name = "some/mod/Drawable";
            n.superName = "java/lang/Object";
            n.interfaces.add(API + "gui/drawable/IDrawable");
            method(n, "draw", "(" + P + "II)V");
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(n);
            Mc1201Migration.apply(n, h, hosted);
            assertEquals(null, find(n, "(" + G + "II)V"));
        } finally {
            Mc1201Tables.setFallbackRoots(java.util.Set.of());
        }
    }
}
