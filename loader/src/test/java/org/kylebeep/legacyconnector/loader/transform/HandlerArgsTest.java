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

    private static final String INJECTION = "Lorg/spongepowered/asm/mixin/injection/", EXTRAS = "Lcom/llamalad7/mixinextras/injector/";
    private static final String OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;", SELF = "L" + SCREEN + ";";
    private static final java.util.Map<String, String> TODAY = java.util.Map.of("selectTab", "(" + TAB + ")V", "checkTabClicked", "(" + TAB + "DD)Z",
            "renderTabButton", "(" + GRAPHICS + TAB + ")V", "mouseClicked", "(DDI)Z", "render", "(" + GRAPHICS + "IIF)V");

    /** A made-up hook of another kind, as it comes out of both repairs: the descriptor of the injector's handler, and everything it calls. */
    private static String[] hooked(String kind, String selector, String call, String desc) {
        ClassNode node = mixin(selector, Opcodes.ACC_PRIVATE);
        node.version = Opcodes.V17;
        node.superName = "java/lang/Object";
        ((List<Object>) (List<?>) node.invisibleAnnotations.get(0).values).set(1, List.of(Type.getObjectType(SCREEN)));
        MethodNode m = node.methods.get(0);
        m.desc = desc;
        m.maxLocals = 12;
        m.maxStack = 2;
        AnnotationNode hook = new AnnotationNode(kind), at = new AnnotationNode(INJECTION + "At;");
        hook.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector))));
        if (!kind.endsWith("WrapMethod;")) {
            at.values = new ArrayList<>(call == null ? List.of("value", "HEAD") : List.of("value", "INVOKE", "target", call));
            hook.values.addAll(List.of("at", at));
        }
        m.visibleAnnotations = new ArrayList<>(List.of(hook));
        java.util.Map<AnnotationNode, List<String>> hints = new java.util.HashMap<>();
        HandlerArgs.takeHostTypes(node, "1.16.5", hints);
        var counts = new org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.Counts();
        var host = new org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex() {
            public boolean hasClass(String owner) { return SCREEN.equals(owner); }
            public Lookup methods(String owner, String name) {
                if (!SCREEN.equals(owner)) return null;
                List<String> found = TODAY.containsKey(name) ? List.of(TODAY.get(name)) : List.of();
                return new Lookup(found, found, true);
            }
            public Boolean isStatic(String owner, String name, String d) { return SCREEN.equals(owner) ? Boolean.FALSE : null; }
            public Boolean hasField(String owner, String name) { return null; }
        };
        org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.run(node, List.of(SCREEN), host, hints, counts);
        LayerHandlers1201.apply(node);
        StringBuilder calls = new StringBuilder();
        for (MethodNode any : node.methods) for (AbstractInsnNode i : any.instructions) if (i instanceof MethodInsnNode c) calls.append(c.owner.substring(c.owner.lastIndexOf('/') + 1)).append('.').append(c.name).append(c.desc).append(' ');
        for (MethodNode h : node.methods) {
            if (h.visibleAnnotations == null) continue;
            for (AnnotationNode a : h.visibleAnnotations) if (a.desc.equals(kind)) return new String[] {h.desc, calls.toString(), String.valueOf(a.values.get(1))
                    + (a.values.size() > 3 && a.values.get(3) instanceof AnnotationNode p ? p.values : "")};
        }
        throw new AssertionError(kind + " in " + selector + " lost its hook: " + counts.notes);
    }

    /** Mixin refuses the whole mixin class when it finds a point and the handler takes another type than the game passes there. */
    @Test
    void aRedirectOfACallWithATabTakesTodaysTab() {
        String select = SELF + "selectTab(" + OLD_TAB + ")V", click = SELF + "checkTabClicked(" + OLD_TAB + "DD)Z";
        String redirect = INJECTION + "Redirect;", wrap = EXTRAS + "wrapoperation/WrapOperation;", condition = EXTRAS + "WrapWithCondition;";
        String[] a = hooked(redirect, "mouseClicked", click, "(" + SELF + OLD_TAB + "DD)Z");
        assertEquals("(" + SELF + TAB + "DD)Z", a[0]);
        assertTrue(a[1].contains("Tabs1192.legacyOf(" + TAB + ")" + OLD_TAB), a[1]);
        assertTrue(a[2].contains("checkTabClicked(" + TAB + "DD)Z"), a[2]);
        assertEquals("(" + SELF + TAB + ")V", hooked(redirect, "render", select, "(" + SELF + OLD_TAB + ")V")[0]);
        assertEquals("(" + SELF + TAB + "DDDDI)Z", hooked(redirect, "mouseClicked", click, "(" + SELF + OLD_TAB + "DDDDI)Z")[0], "with the parameters of the method around it");
        a = hooked(wrap, "mouseClicked", click, "(" + SELF + OLD_TAB + "DD" + OPERATION + ")Z");
        assertEquals("(" + SELF + TAB + "DD" + OPERATION + ")Z", a[0]);
        assertTrue(a[1].contains("TabOperations1192.layer(" + OPERATION + ")" + OPERATION), a[1]);
        assertEquals("(" + SELF + TAB + ")Z", hooked(condition, "mouseClicked", select, "(" + SELF + OLD_TAB + ")Z")[0]);
    }

    @Test
    void aChangedTabGoesOnAsTodaysTab() {
        String both = "(" + OLD_TAB + ")" + OLD_TAB, today = "(" + TAB + ")" + TAB;
        String[] a = hooked(INJECTION + "ModifyArg;", "mouseClicked", SELF + "selectTab(" + OLD_TAB + ")V", both);
        assertEquals(today, a[0]);
        assertTrue(a[1].contains("Tabs1192.modernOf(" + OLD_TAB + ")" + TAB), a[1]);
        assertEquals(today, hooked(INJECTION + "ModifyVariable;", "selectTab", null, both)[0]);
        assertEquals(today, hooked(INJECTION + "ModifyVariable;", SELF + "selectTab(" + OLD_TAB + ")V", null, both)[0]);
        assertEquals("(" + TAB + OPERATION + ")V", hooked(EXTRAS + "wrapmethod/WrapMethod;", "selectTab", null, "(" + OLD_TAB + OPERATION + ")V")[0]);
    }

    /** A call on the old tab itself is not one the game makes; whatever the layer passes there stays the old tab. */
    @Test
    void aPointOnTheOldTabKeepsItsHandler() {
        ClassNode node = mixin("selectTab", Opcodes.ACC_PRIVATE);
        ((List<Object>) (List<?>) node.invisibleAnnotations.get(0).values).set(1, List.of(Type.getObjectType(SCREEN)));
        MethodNode m = node.methods.get(0);
        m.desc = "(" + OLD_TAB + ")I";
        AnnotationNode hook = new AnnotationNode(INJECTION + "Redirect;"), at = new AnnotationNode(INJECTION + "At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", OLD_TAB + "getId()I"));
        hook.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("selectTab")), "at", at));
        m.visibleAnnotations = new ArrayList<>(List.of(hook));
        assertEquals(0, HandlerArgs.takeHostTypes(node, "1.16.5", new java.util.HashMap<>()));
        assertEquals("(" + OLD_TAB + ")I", m.desc);
        assertEquals(1, node.methods.size());
    }

    @Test
    void otherMethodsAreLeftAlone() {
        ClassNode node = mixin("getOrDefault", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        assertEquals(0, HandlerArgs.apply(node, rows()));
        assertTrue(node.methods.get(0).instructions.getFirst() instanceof InsnNode);
    }
}
