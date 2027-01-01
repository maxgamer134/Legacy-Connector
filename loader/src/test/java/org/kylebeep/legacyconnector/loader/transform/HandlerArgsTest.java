package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@link HandlerArgs}: a 1.19.2 handler of {@code ClientLanguage.loadFrom} gets its language list turned back into LanguageInfos at its start. */
class HandlerArgsTest {
    private static final String TARGET = "net/minecraft/client/resources/language/ClientLanguage";
    private static final String HANDLER_DESC = "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Z"
            + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V";
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_19_2/migrate/ClientMisc1192";

    private static ClassNode mixin(String selector, int access) {
        ClassNode node = new ClassNode();
        node.name = "mod/mixins/LanguageMixin";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", List.of(Type.getObjectType(TARGET))));
        node.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(access, "onLoad", HANDLER_DESC, null, null);
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", List.of(selector)));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        return node;
    }

    private static List<String[]> rows() {
        return List.<String[]>of(new String[] {TARGET, "loadFrom", "1", "Ljava/util/List;", HELPER, "languageInfos"});
    }

    @Test
    void staticHandlerConvertsItsListParameter() {
        ClassNode node = mixin("loadFrom", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        assertEquals(1, HandlerArgs.apply(node, rows()));
        AbstractInsnNode first = node.methods.get(0).instructions.getFirst();
        assertEquals(1, ((VarInsnNode) first).var, "slot of the list in a static handler");
        MethodInsnNode call = (MethodInsnNode) first.getNext();
        assertEquals(HELPER, call.owner);
        assertEquals("(Ljava/util/List;)Ljava/util/List;", call.desc);
        assertEquals(Opcodes.ASTORE, call.getNext().getOpcode());
    }

    @Test
    void instanceHandlerAndFullSelector() {
        ClassNode node = mixin("Lnet/minecraft/client/resources/language/ClientLanguage;loadFrom(Lnet/minecraft/server/packs/resources/ResourceManager;"
                + "Ljava/util/List;Z)Lnet/minecraft/client/resources/language/ClientLanguage;", Opcodes.ACC_PRIVATE);
        assertEquals(1, HandlerArgs.apply(node, rows()));
        assertEquals(2, ((VarInsnNode) node.methods.get(0).instructions.getFirst()).var, "slot of the list after this and the manager");
    }

    @Test
    void aHandlerOfTheCreativeScreenTakesTodaysTabAndReadsTheOldOne() {
        String screen = "net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen", migrate = "org/kylebeep/legacyconnector/v1_19_2/migrate/";
        String old = "L" + migrate + "LegacyCreativeModeTab1192;", now = "Lnet/minecraft/world/item/CreativeModeTab;";
        String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
        ClassNode node = mixin("selectTab", Opcodes.ACC_PRIVATE);
        ((List<Object>) (List<?>) node.invisibleAnnotations.get(0).values).set(1, List.of(Type.getObjectType(screen)));
        MethodNode m = node.methods.get(0);
        m.desc = "(" + old + callback;
        assertEquals(1, HandlerArgs.apply(node, "1.16.5"), "the row of the 1.19.2 stage");
        assertEquals("(" + now + callback, m.desc);
        AbstractInsnNode first = m.instructions.getFirst();
        assertEquals(1, ((VarInsnNode) first).var);
        MethodInsnNode call = (MethodInsnNode) first.getNext();
        assertEquals(migrate + "Tabs1192.legacyOf(" + now + ")" + old, call.owner + "." + call.name + call.desc);
        assertEquals(1, ((VarInsnNode) call.getNext()).var);
    }

    private static final String SCREEN = "net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen";
    private static final String OLD_TAB = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyCreativeModeTab1192;", TAB = "Lnet/minecraft/world/item/CreativeModeTab;";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;", GRAPHICS = "Lnet/minecraft/client/gui/GuiGraphics;";

    /** A hook at the head of a method of the creative screen, through both repairs as a jar goes through them; the injector that is left. */
    private static MethodNode repaired(String name, String selector, String hint, String args, String ret, String today) {
        String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo" + (ret.equals("V") ? ";" : "Returnable;");
        ClassNode node = mixin(selector, Opcodes.ACC_PRIVATE);
        node.version = Opcodes.V17;
        node.superName = "java/lang/Object";
        ((List<Object>) (List<?>) node.invisibleAnnotations.get(0).values).set(1, List.of(Type.getObjectType(SCREEN)));
        MethodNode m = node.methods.get(0);
        m.desc = "(" + args + callback + ")V";
        m.maxLocals = 8;
        m.maxStack = 2;
        AnnotationNode inject = m.visibleAnnotations.get(0), at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        inject.values.addAll(List.of("at", new ArrayList<>(List.of(at))));
        java.util.Map<AnnotationNode, List<String>> hints = new java.util.HashMap<>();
        hints.put(inject, new ArrayList<>(java.util.Collections.singletonList(hint)));
        assertEquals(1, HandlerArgs.takeHostTypes(node, "1.16.5", hints));
        var counts = new org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.Counts();
        org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.run(node, List.of(SCREEN), screen(name, today), hints, counts);
        for (MethodNode h : node.methods) {
            if (h.visibleAnnotations == null) continue;
            for (AnnotationNode a : h.visibleAnnotations) {
                if (!a.desc.equals(inject.desc)) continue;
                assertEquals(today.substring(0, today.indexOf(')')) + callback + ")V", h.desc, name + " " + counts.notes);
                String s = String.valueOf(((List<?>) a.values.get(a.values.indexOf("method") + 1)).get(0));
                assertTrue(s.equals(name) || s.endsWith(name + today), s);
                StringBuilder calls = new StringBuilder();
                for (MethodNode any : node.methods) for (AbstractInsnNode i : any.instructions) if (i instanceof MethodInsnNode c) calls.append(c.name).append(c.desc).append(' ');
                assertTrue(calls.toString().contains((name.equals("renderTabButton") ? "tabToDraw(" : "legacyOf(") + TAB + ")" + OLD_TAB), calls.toString());
                assertEquals(args.startsWith(POSE), calls.toString().contains("pose(" + GRAPHICS + ")" + POSE), calls.toString());
                return h;
            }
        }
        throw new AssertionError(name + " lost its hook: " + counts.notes);
    }

    private static org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex screen(String method, String desc) {
        return new org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex() {
            public boolean hasClass(String owner) { return SCREEN.equals(owner); }
            public Lookup methods(String owner, String name) {
                if (!SCREEN.equals(owner)) return null;
                List<String> found = method.equals(name) ? List.of(desc) : List.of();
                return new Lookup(found, found, true);
            }
            public Boolean isStatic(String owner, String name, String d) { return SCREEN.equals(owner) ? Boolean.FALSE : null; }
            public Boolean hasField(String owner, String name) { return null; }
        };
    }

    @Test
    void everyMethodOfTheCreativeScreenWithATabKeepsItsHooks() {
        String[][] methods = {{"selectTab", "", "", "V"}, {"checkTabClicked", "", "DD", "Z"}, {"checkTabHovering", "P", "II", "Z"}, {"renderTabButton", "P", "", "V"}};
        for (String[] m : methods) {
            String args = (m[1].isEmpty() ? "" : POSE) + OLD_TAB + m[2], old = "(" + args + ")" + m[3];
            String today = "(" + (m[1].isEmpty() ? "" : GRAPHICS) + TAB + m[2] + ")" + m[3];
            repaired(m[0], m[0], null, args, m[3], today);
            repaired(m[0], m[0], old, args, m[3], today);
            repaired(m[0], "L" + SCREEN + ";" + m[0] + old, null, args, m[3], today);
        }
    }

    @Test
    void otherMethodsAreLeftAlone() {
        ClassNode node = mixin("getOrDefault", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        assertEquals(0, HandlerArgs.apply(node, rows()));
        assertTrue(node.methods.get(0).instructions.getFirst() instanceof InsnNode);
    }
}
