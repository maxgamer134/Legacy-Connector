package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.ParamAlignment;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.Refmaps;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The mixin target proof of the 1.20.1 translation against the real 1.21.1 member index: each class of case (exact, signature changed and repaired, gone,
 * unrepairable) on small synthetic mixins, including the shape of issue #250 (a leading parameter added to {@code ItemStack.getTooltipLines}).
 */
class Mixin1201RepairTest implements Opcodes {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String PLAYER = "Lnet/minecraft/world/entity/player/Player;";
    private static final String FLAG = "Lnet/minecraft/world/item/TooltipFlag;";
    private static final String CONTEXT = "Lnet/minecraft/world/item/Item$TooltipContext;";
    private static final String ITEM_STACK = "net/minecraft/world/item/ItemStack";
    private static final String ENTITY = "net/minecraft/world/entity/Entity";

    private static ClassNode mixin(String name, String target) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    /** A handler that reads each of its parameters (so slots matter) and returns. */
    private static MethodNode handler(ClassNode n, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            m.instructions.add(new InsnNode(t.getSize() == 2 ? POP2 : POP));
            slot += t.getSize();
        }
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = slot;
        m.maxStack = 2;
        n.methods.add(m);
        return m;
    }

    private static AnnotationNode injector(MethodNode m, String annotation, String selector, String atValue, String atTarget) {
        AnnotationNode a = new AnnotationNode(annotation);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector))));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(atTarget == null ? List.of("value", atValue) : List.of("value", atValue, "target", atTarget));
        a.values.add("at");
        a.values.add(new ArrayList<Object>(List.of(at)));
        if (m.invisibleAnnotations == null) m.invisibleAnnotations = new ArrayList<>();
        m.invisibleAnnotations.add(a);
        return a;
    }

    private static Mixin1201.Stats run(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        return st;
    }

    private static List<?> methods(AnnotationNode a) {
        return (List<?>) a.values.get(1);
    }

    private static MethodNode find(ClassNode n, String name) {
        for (MethodNode m : n.methods) if (m.name.equals(name)) return m;
        return null;
    }

    @Test
    void overwriteWhoseTargetIsGoneIsDroppedAlone() {
        ClassNode n = mixin("m/OverwriteMixin", ITEM_STACK);
        for (String name : new String[] {"hasCustomHoverName", "isEmpty"}) {
            MethodNode m = new MethodNode(ACC_PUBLIC, name, "()Z", null, null);
            m.instructions.add(new InsnNode(ICONST_0));
            m.instructions.add(new InsnNode(IRETURN));
            m.maxStack = 1;
            m.maxLocals = 1;
            m.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Overwrite;")));
            n.methods.add(m);
        }
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped);
        assertEquals(List.of("isEmpty"), n.methods.stream().map(m -> m.name).toList());
    }

    @Test
    void allowIsLiftedLikeRequire() {
        ClassNode n = mixin("m/AllowMixin", ITEM_STACK);
        MethodNode h = handler(n, "onEmpty", "(" + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "isEmpty()Z", "HEAD", null);
        a.values.add("allow");
        a.values.add(1);
        run(n);
        // removed, not -1: Mixin reads a present allow as max(max(require, 1), allow), so allow = -1 would allow exactly one injection point
        assertEquals(-1, a.values.indexOf("allow"));
    }

    /** A hook written once with the Mojang name and once with the SRG id, one of which must match: both do after the names moved. */
    @Test
    void theTwinOfAGroupedHookGoesAndTheGroupWithIt() {
        ClassNode n = mixin("m/GroupMixin", ITEM_STACK);
        for (String[] w : new String[][] {{"named", "HEAD"}, {"srg", "HEAD"}, {"other", "RETURN"}}) {
            MethodNode h = handler(n, w[0], "(" + CIR + ")V");
            AnnotationNode a = injector(h, INJECT, "isEmpty()Z", w[1], null);
            a.values.set(a.values.indexOf("method") + 1, new ArrayList<>(List.of("isEmpty()Z", "isEmpty()Z")));
            AnnotationNode g = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Group;");
            g.values = new ArrayList<>(List.of("name", "empty", "min", 1, "max", 1));
            (h.visibleAnnotations != null ? h.visibleAnnotations : h.invisibleAnnotations).add(g);
        }
        assertEquals(3, InjectorGroups1201.apply(n));
        List<Integer> left = new ArrayList<>();
        for (MethodNode m : n.methods) if (List.of("named", "srg", "other").contains(m.name)) left.add((m.visibleAnnotations != null ? m.visibleAnnotations : m.invisibleAnnotations).size());
        assertEquals(List.of(1, 0, 1), left);
        assertEquals(0, InjectorGroups1201.apply(n));
    }

    /** NeoForge's own classes are known like the game's: an accessor of a field Forge's ModelData had goes alone, a shadow in use names the mixin that goes. */
    @Test
    void aMemberNeoForgesClassLacksIsFoundBeforeMixinDoes() {
        String data = "net/neoforged/neoforge/client/model/data/ModelData";
        ClassNode n = mixin("m/DataAccessor", data);
        for (String field : List.of("backingMap", "properties")) {
            MethodNode m = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "get_" + field, "()Ljava/util/Map;", null, null);
            AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            a.values = new ArrayList<>(List.of("value", field));
            m.invisibleAnnotations = new ArrayList<>(List.of(a));
            n.methods.add(m);
        }
        assertEquals(List.of("get_backingMap()Ljava/util/Map;"), Mixin1201.removeUnresolvableAccessors(n, List.of(data), new Mc1201Hierarchy()));
        ClassNode player = mixin("m/PlayerMixin", "net/neoforged/neoforge/common/extensions/IPlayerExtension");
        MethodNode reach = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "getBlockReach", "()D", null, null);
        reach.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        player.methods.add(reach);
        assertEquals("getBlockReach()D", Mixin1201.missingShadow(player, List.of("net/neoforged/neoforge/common/extensions/IPlayerExtension"), new Mc1201Hierarchy()));
    }

    @Test
    void aConstructorInvokerThatNoLongerMatchesGoesWithTheInjectorCallingIt() {
        // Item has no Item(int) constructor in 1.21.1 (and is no enum, so nothing rewrites the invoker)
        String icon = "net/minecraft/world/item/Item";
        ClassNode n = mixin("m/IconMixin", icon);
        MethodNode create = new MethodNode(ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "create", "(I)L" + icon + ";", null, null);
        AnnotationNode invoker = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        invoker.values = new ArrayList<>(List.of("value", "<init>"));
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker));
        n.methods.add(create);
        MethodNode clinit = new MethodNode(ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "addIcon", "(" + CI + ")V", null, null);
        clinit.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;")));
        clinit.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, n.name, "create", create.desc, false));
        clinit.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.RETURN));
        n.methods.add(clinit);
        MethodNode other = new MethodNode(ACC_PRIVATE, "other", "()V", null, null);
        n.methods.add(other);
        List<String> removed = Mixin1201.removeUnresolvableAccessors(n, List.of(icon), new Mc1201Hierarchy());
        assertEquals(2, removed.size(), removed.toString());
        assertEquals(List.of("other"), n.methods.stream().map(m -> m.name).toList());
    }

    @Test
    void aSetterOfAFieldWhoseTypeBecameASuperTypeIsReSignedAndItsCallersFollow() {
        // 1.16 Template.size was a BlockPos; StructureTemplate.size is a Vec3i (BlockPos extends Vec3i): @Accessor setSize(BlockPos)
        String template = "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate";
        ClassNode n = mixin("m/TemplateAccess", template);
        n.access |= org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        MethodNode set = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "setSize", "(Lnet/minecraft/core/BlockPos;)V", null, null);
        set.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;")));
        n.methods.add(set);
        Mixin1201.Stats st = new Mixin1201.Stats();
        List<String> done = Mixin1201.resignCompatibleAccessors(n, List.of(template), new Mc1201Hierarchy(), st);
        assertEquals(1, done.size(), done.toString());
        assertEquals("(Lnet/minecraft/core/Vec3i;)V", set.desc);
        assertEquals(List.of(), Mixin1201.removeUnresolvableAccessors(n, List.of(template), new Mc1201Hierarchy()));
        // a caller of the old shape
        ClassNode caller = new ClassNode();
        caller.name = "m/Sync";
        MethodNode use = new MethodNode(ACC_PUBLIC, "apply", "()V", null, null);
        org.objectweb.asm.tree.MethodInsnNode call = new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKEINTERFACE, n.name, "setSize",
                "(Lnet/minecraft/core/BlockPos;)V", true);
        use.instructions.add(call);
        caller.methods.add(use);
        assertTrue(Mixin1201.redirectStandIns(List.of(caller), st) > 0);
        assertEquals("(Lnet/minecraft/core/Vec3i;)V", call.desc);
    }

    @Test
    void aGetterOfAFieldWhoseTypeBecameASubTypeIsReSigned() {
        // 1.16 MainMenuScreen.realmsNotificationsScreen was a Screen; TitleScreen's is a RealmsNotificationsScreen: @Accessor("realmsNotificationsScreen") Screen get()
        String title = "net/minecraft/client/gui/screens/TitleScreen";
        ClassNode n = mixin("m/TitleAccess", title);
        n.access |= org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "getRealmsScreenOfMod", "()Lnet/minecraft/client/gui/screens/Screen;", null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", "realmsNotificationsScreen"));
        get.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(get);
        Mixin1201.Stats st = new Mixin1201.Stats();
        List<String> done = Mixin1201.resignCompatibleAccessors(n, List.of(title), new Mc1201Hierarchy(), st);
        assertEquals(1, done.size(), done.toString());
        assertEquals("()Lcom/mojang/realmsclient/gui/screens/RealmsNotificationsScreen;", get.desc);
    }

    @Test
    void aGetterOfAWidenedFieldThatAlwaysHoldsItsTypeIsReSignedAndItsCallersCastBack() {
        // 1.16 PufferfishRenderer.big was a PufferfishBigModel; 1.21.1 declares an EntityModel and always stores a new PufferfishBigModel (mc-field-values.tsv)
        String renderer = "net/minecraft/client/renderer/entity/PufferfishRenderer";
        ClassNode n = mixin("m/PufferAccess", renderer);
        n.access |= org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "getBigModel", "()Lnet/minecraft/client/model/PufferfishBigModel;", null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", "big"));
        get.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(get);
        Mixin1201.Stats st = new Mixin1201.Stats();
        List<String> done = Mixin1201.resignCompatibleAccessors(n, List.of(renderer), new Mc1201Hierarchy(), st);
        assertEquals(1, done.size(), done.toString());
        assertEquals("()Lnet/minecraft/client/model/EntityModel;", get.desc);
        assertEquals("net/minecraft/client/model/PufferfishBigModel", st.resignedCasts.get("m/PufferAccess.getBigModel()Lnet/minecraft/client/model/PufferfishBigModel;"));

        // a field the table does not list gets no cast (the value could be any EntityModel); unused, it may still be re-signed by the sibling rule
        ClassNode other = mixin("m/OtherAccess", "net/minecraft/client/renderer/entity/LivingEntityRenderer");
        other.access |= org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        MethodNode model = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "getTheModel", "()Lnet/minecraft/client/model/PufferfishBigModel;", null, null);
        AnnotationNode b = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        b.values = new ArrayList<>(List.of("value", "model"));
        model.visibleAnnotations = new ArrayList<>(List.of(b));
        other.methods.add(model);
        Mixin1201.resignCompatibleAccessors(other, List.of("net/minecraft/client/renderer/entity/LivingEntityRenderer"), new Mc1201Hierarchy(), st);
        assertEquals(null, st.resignedCasts.get("m/OtherAccess.getTheModel()Lnet/minecraft/client/model/PufferfishBigModel;"));
    }

    /** A command argument type implements an interface of Brigadier: whether that has the field is known, so an accessor of a gone field does not stay. */
    @Test
    void anAccessorOfAGoneFieldBelowALibraryInterfaceDoesNotStay() {
        // Brigadier's interface as the game's class loader has it; these tests run without the library
        ClassNode argument = new ClassNode();
        argument.version = V17;
        argument.access = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE;
        argument.name = "com/mojang/brigadier/arguments/ArgumentType";
        argument.superName = "java/lang/Object";
        var w = new org.objectweb.asm.ClassWriter(0);
        argument.accept(w);
        Thread thread = Thread.currentThread();
        ClassLoader before = thread.getContextClassLoader();
        thread.setContextClassLoader(new ClassLoader(before) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (!name.equals("com.mojang.brigadier.arguments.ArgumentType")) throw new ClassNotFoundException(name);
                byte[] b = w.toByteArray();
                return defineClass(name, b, 0, b.length);
            }
        });
        try {
            goneFieldsOfTheSlotArgument();
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    private static void goneFieldsOfTheSlotArgument() {
        String slot = "net/minecraft/commands/arguments/SlotArgument";
        for (String field : List.of("SLOTS", "GONE")) {
            ClassNode n = mixin("m/SlotNames", slot);
            MethodNode get = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "slotNames", "()Ljava/util/Map;", null, null);
            AnnotationNode accessor = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            accessor.values = new ArrayList<>(List.of("value", field));
            get.invisibleAnnotations = new ArrayList<>(List.of(accessor));
            n.methods.add(get);
            assertEquals(List.of("slotNames()Ljava/util/Map;"), Mixin1201.removeUnresolvableAccessors(n, List.of(slot), new Mc1201Hierarchy()), field);
        }
        Mc1201Tables.Call row = Mc1201Tables.get().calls.get(slot + ".$get$SLOTS()Ljava/util/Map;");
        assertEquals("slots", row.helperName(), "the slot names have a helper, which the accessor's callers reach");
    }

    @Test
    void anInvokerWithoutAValueThatLostItsTargetGoesAndTheAccessorsStay() {
        // Balm's screen accessor: @Invoker callRenderSlot(PoseStack, Slot) (1.21.1: renderSlot(GuiGraphics, Slot)) beside @Accessor getImageWidth
        String screen = "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen";
        ClassNode n = mixin("m/ScreenAccessor", screen);
        MethodNode call = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "callRenderSlot",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/inventory/Slot;)V", null, null);
        call.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;")));
        n.methods.add(call);
        MethodNode width = new MethodNode(ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "getImageWidth", "()I", null, null);
        width.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;")));
        n.methods.add(width);
        List<String> removed = Mixin1201.removeUnresolvableAccessors(n, List.of(screen), new Mc1201Hierarchy());
        assertEquals(List.of("callRenderSlot(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/inventory/Slot;)V"), removed);
        assertEquals(List.of("getImageWidth"), n.methods.stream().map(m -> m.name).toList());
    }

    @Test
    void aMixinWhoseStaticInitializerCallsAGoneConstructorInvokerIsDropped() {
        // the mixin's static initializer (merged into the target's) would throw there and fail the whole target class
        String icon = "net/minecraft/world/item/Item";
        ClassNode n = mixin("m/IconMixin", icon);
        MethodNode create = new MethodNode(ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "create", "(I)L" + icon + ";", null, null);
        AnnotationNode invoker = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        invoker.values = new ArrayList<>(List.of("value", "<init>"));
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker));
        n.methods.add(create);
        MethodNode clinit = new MethodNode(org.objectweb.asm.Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, n.name, "create", create.desc, false));
        clinit.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
        clinit.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.RETURN));
        n.methods.add(clinit);
        Mixin1201.Stats st = run(n);
        assertTrue(st.droppedClasses.contains("m/IconMixin"), st.dropped.toString());
    }

    @Test
    void anEnumConstantInvokerIsRewrittenOntoTheNewConstructor() {
        // 1.20.1 GuiMessageTag.Icon(String, int, int u, int v, int width, int height); 1.21.1: (String, int, ResourceLocation sprite, int width, int height)
        String icon = "net/minecraft/client/GuiMessageTag$Icon";
        ClassNode n = mixin("m/IconMixin", icon);
        MethodNode create = new MethodNode(ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "create", "(Ljava/lang/String;IIIII)L" + icon + ";", null, null);
        AnnotationNode invoker = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        invoker.values = new ArrayList<>(List.of("value", "<init>"));
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker));
        n.methods.add(create);
        assertEquals(List.of(), Mixin1201.removeUnresolvableAccessors(n, List.of(icon), new Mc1201Hierarchy()));
        assertTrue(create.invisibleAnnotations.isEmpty());
        List<String> code = new ArrayList<>();
        for (var in : create.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v) code.add("load " + v.var);
            else if (in.getOpcode() == org.objectweb.asm.Opcodes.ACONST_NULL) code.add("null");
            else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) code.add(mi.name + mi.desc);
        }
        // name (free of the enum's own ones), ordinal, no sprite, width (slot 4), height (slot 5)
        assertEquals(List.of("load 0", "load 1", "free(Ljava/lang/Class;Ljava/lang/String;I)Ljava/lang/String;", "load 1", "null", "load 4", "load 5", "<init>(Ljava/lang/String;ILnet/minecraft/resources/ResourceLocation;II)V"), code);
    }

    @Test
    void anUppercaseAccessorNameIsTheFieldItself() {
        // Mixin keeps an all-uppercase rest as is: setCACHED_PARAMETERS is the field CACHED_PARAMETERS, not cACHED_PARAMETERS
        String tabs = "net/minecraft/world/item/CreativeModeTabs";
        ClassNode n = mixin("m/TabsAccessor", tabs);
        MethodNode set = new MethodNode(ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "setCACHED_PARAMETERS",
                "(Lnet/minecraft/world/item/CreativeModeTab$ItemDisplayParameters;)V", null, null);
        set.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;")));
        n.methods.add(set);
        assertEquals(List.of(), Mixin1201.removeUnresolvableAccessors(n, List.of(tabs), new Mc1201Hierarchy()));
        assertEquals("CACHED_PARAMETERS", Mixin1201.inflect("CACHED_PARAMETERS"));
        assertEquals("entries", Mixin1201.inflect("Entries"));
    }

    @Test
    void aConstructorInvokerThatStillMatchesStays() {
        String icon = "net/minecraft/client/GuiMessageTag$Icon";
        ClassNode n = mixin("m/IconMixin", icon);
        MethodNode create = new MethodNode(ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "create",
                "(Ljava/lang/String;ILnet/minecraft/resources/ResourceLocation;II)L" + icon + ";", null, null);
        AnnotationNode invoker = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        invoker.values = new ArrayList<>(List.of("value", "<init>"));
        create.invisibleAnnotations = new ArrayList<>(List.of(invoker));
        n.methods.add(create);
        assertEquals(List.of(), Mixin1201.removeUnresolvableAccessors(n, List.of(icon), new Mc1201Hierarchy()));
        assertEquals(1, n.methods.size());
    }

    @Test
    void anUnlimitedAllowIsRemovedToo() {
        ClassNode n = mixin("m/AllowMixin", ITEM_STACK);
        MethodNode h = handler(n, "onEmpty", "(" + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "isEmpty()Z", "HEAD", null);
        a.values.add("allow");
        a.values.add(-1);
        run(n);
        assertEquals(-1, a.values.indexOf("allow"));
    }

    @Test
    void configPluginCallbacksAreGuarded() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "m/Plugin";
        n.superName = "java/lang/Object";
        n.interfaces.add("org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin");
        MethodNode m = new MethodNode(ACC_PUBLIC, "shouldApplyMixin", "(Ljava/lang/String;Ljava/lang/String;)Z", null, null);
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "java/lang/IllegalStateException"));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false));
        m.instructions.add(new InsnNode(ATHROW));
        m.maxStack = 2;
        m.maxLocals = 3;
        n.methods.add(m);
        MethodNode other = new MethodNode(ACC_PUBLIC, "helper", "()V", null, null);
        other.instructions.add(new InsnNode(RETURN));
        n.methods.add(other);
        assertEquals(1, MixinPluginGuard1201.apply(n));
        assertEquals(1, m.tryCatchBlocks.size());
        assertEquals("java/lang/Throwable", m.tryCatchBlocks.get(0).type);
        assertTrue(m.tryCatchBlocks.get(0).handler.getPrevious() != null);
        assertEquals(0, other.tryCatchBlocks.size());
    }

    @Test
    void appendedParametersOfTheSameTypeAreARepair() {
        // EntityRenderDispatcher.renderHitbox(PoseStack, VertexConsumer, Entity, F) gained three trailing floats: four equal types, still a pure addition
        String old = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;F)V";
        String now = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;FFFF)V";
        assertEquals(List.of(new ParamAlignment.Insert(4, "F"), new ParamAlignment.Insert(4, "F"), new ParamAlignment.Insert(4, "F")), ParamAlignment.pureInsertions(old, now));
    }

    @Test
    void leadingParameterAddedToTheTarget_issue250() {
        ClassNode n = mixin("m/TooltipMixin", ITEM_STACK);
        // 1.20.1: getTooltipLines(Player, TooltipFlag)
        MethodNode h = handler(n, "onTooltip", "(" + PLAYER + FLAG + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "getTooltipLines", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals("(" + CONTEXT + PLAYER + FLAG + CIR + ")V", h.desc, "the handler receives the added TooltipContext (ignored) first");
        assertEquals(1, st.repair.repaired);
        assertEquals(1, st.repair.handlersChanged);
        assertEquals("getTooltipLines", methods(a).get(0), "a single overload: the selector may stay a bare name");
        // the old parameters now sit one slot higher: player 2, flag 3, callback info 4
        List<Integer> loads = new ArrayList<>();
        for (var in = h.instructions.getFirst(); in != null; in = in.getNext()) if (in instanceof VarInsnNode v) loads.add(v.var);
        assertEquals(List.of(2, 3, 4), loads);
        assertTrue(h.maxLocals >= 5);
        assertTrue(st.repair.notes.stream().anyMatch(s -> s.contains("onTooltip") && s.contains("re-signed")));
    }

    @Test
    void descriptorSelectorFollowsTheAddedParameter() {
        ClassNode n = mixin("m/TooltipMixin2", ITEM_STACK);
        MethodNode h = handler(n, "onTooltip", "(" + PLAYER + FLAG + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "getTooltipLines(" + PLAYER + FLAG + ")Ljava/util/List;", "HEAD", null);
        run(n);
        assertEquals("getTooltipLines(" + CONTEXT + PLAYER + FLAG + ")Ljava/util/List;", methods(a).get(0));
        assertEquals("(" + CONTEXT + PLAYER + FLAG + CIR + ")V", h.desc);
    }

    @Test
    void nameOnlySelectorMadeAmbiguousByANewOverloadIsPinned_issue511() {
        // ClientLevel.playLocalSound(double x3, SoundEvent, SoundSource, float, float, boolean) gained a sibling playLocalSound(Entity, SoundEvent, SoundSource, float, float):
        // a bare name would hit both and Mixin rejects the handler on the second
        ClassNode n = mixin("m/ClientLevelMixin", "net/minecraft/client/multiplayer/ClientLevel");
        MethodNode h = handler(n, "onSound", "(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "playLocalSound", "HEAD", null);
        run(n);
        assertEquals("playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V", methods(a).get(0));
        assertEquals("(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ" + CI + ")V", h.desc);
    }

    @Test
    void invokerWithImpliedNameTakesTheMojangNameFromTheRefmap_pehkui() {
        ClassNode n = mixin("m/SelectorInvoker", "net/minecraft/commands/arguments/selector/options/EntitySelectorOptions");
        MethodNode h = new MethodNode(ACC_PUBLIC | ACC_STATIC, "callPutOption", "(Ljava/lang/String;)V", null, null);
        h.instructions.add(new InsnNode(RETURN));
        h.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;")));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/SelectorInvoker", Map.of("putOption", "m_121453_(Ljava/lang/String;)V"));
        Mixin1201.apply(n, Map.of("m_121453_", "register"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        AnnotationNode a = h.visibleAnnotations.get(0);
        assertEquals(List.of("value", "register"), a.values);
    }

    @Test
    void accessorNamedAfterA1165SrgIdTakesTheMojangNameWhenTheRefmapKeyWasRenamed() {
        // a 1.16 accessor setField_238438_l_(float) implies the field field_238438_l_; Mcp1165Names renamed the refmap's key and value to x, so the
        // implied id finds no entry there and is the reference itself (1.21.1: Font$StringRenderOutput.x)
        ClassNode n = mixin("m/RenderOutputAccessor", "net/minecraft/client/gui/Font$StringRenderOutput");
        MethodNode h = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "setField_238438_l_", "(F)V", null, null);
        h.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;")));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/RenderOutputAccessor", Map.of("x", "x:F"));
        Mixin1201.apply(n, Map.of("field_238438_l_", "x"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(List.of("value", "x"), h.visibleAnnotations.get(0).values);
    }

    @Test
    void explicitMcpNameOfA1165InvokerTakesTheMojangNameFromItsSrgRefmapEntry() {
        // Forge 1.16 mods wrote MCP names (setFireInfo); only the refmap tied them to the SRG name, and MCP names are not Mojang's (setFlammable)
        ClassNode n = mixin("m/FireInvoker", "net/minecraft/world/level/block/FireBlock");
        MethodNode h = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "mod_setFireInfo", "(Lnet/minecraft/world/level/block/Block;II)V", null, null);
        AnnotationNode inv = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        inv.values = new ArrayList<>(List.of("value", "setFireInfo"));
        h.visibleAnnotations = new ArrayList<>(List.of(inv));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/FireInvoker", Map.of("setFireInfo", "func_180686_a(Lnet/minecraft/block/Block;II)V"));
        Mixin1201.apply(n, Map.of("func_180686_a", "setFlammable"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(List.of("value", "setFlammable"), inv.values);
    }

    @Test
    void explicitMcpNameTakesTheMojangNameAlreadyInTheRenamedRefmap() {
        // Mcp1165Names renames the refmap's SRG ids to the 1.16.5 Mojang names before the mixin pass
        ClassNode n = mixin("m/FireInvoker2", "net/minecraft/world/level/block/FireBlock");
        MethodNode h = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "mod_setFireInfo", "(Lnet/minecraft/world/level/block/Block;II)V", null, null);
        AnnotationNode inv = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        inv.values = new ArrayList<>(List.of("value", "setFireInfo"));
        h.visibleAnnotations = new ArrayList<>(List.of(inv));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/FireInvoker2", Map.of("setFireInfo", "setFlammable(Lnet/minecraft/world/level/block/Block;II)V"));
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(List.of("value", "setFlammable"), inv.values);
    }

    /**
     * 1.20.1 EnchantmentHelper.selectEnchantment(random, stack, level, treasure); 1.21 passes the candidate enchantments instead. An enchanting overhaul's
     * overwrite moves, its treasure flag read from the candidates; an inject into the same method is wrapped and gets the flag too (the layer keeps the
     * candidates while the method runs, so the stream stays the original's).
     */
    @Test
    void theTreasureFlagReachesAnOverwriteAndAnInject_selectEnchantment() {
        String old = "(Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/item/ItemStack;IZ)Ljava/util/List;";
        String now = "(Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/item/ItemStack;ILjava/util/stream/Stream;)Ljava/util/List;";
        ClassNode n = mixin("m/EnchantingMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode o = new MethodNode(ACC_PUBLIC | ACC_STATIC, "selectEnchantment", old, null, null);
        o.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        o.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        o.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Overwrite;")));
        n.methods.add(o);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        MethodNode moved = n.methods.stream().filter(m -> m.name.equals("selectEnchantment") && m.desc.equals(now)).findFirst().orElse(null);
        assertNotNull(moved, "an overwrite in the 1.21.1 shape");
        assertTrue(java.util.stream.StreamSupport.stream(moved.instructions.spliterator(), false)
                .anyMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("treasureOf")), "the flag comes from the candidates");
        assertNotNull(n.methods.stream().filter(m -> m.name.equals("legacyconnector$overwritten$selectEnchantment") && m.desc.equals(old)).findFirst()
                .orElse(null), "the mod's body keeps the old shape");

        var row = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.method("net/minecraft/world/item/enchantment/EnchantmentHelper",
                "selectEnchantment", old);
        assertNotNull(row);
        ClassNode inj = mixin("m/EnchantingInject", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode h = new MethodNode(ACC_PRIVATE | ACC_STATIC, "pick", "(Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/item/ItemStack;IZ"
                + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", null, null);
        h.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        inj.methods.add(h);
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        assertTrue(org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.wrap(inj, h, inject, row));
        MethodNode w = inj.methods.stream().filter(m -> m.name.equals("pick$mcc1201")).findFirst().orElseThrow();
        assertTrue(java.util.stream.StreamSupport.stream(w.instructions.spliterator(), false).anyMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode mi
                && mi.owner.endsWith("/EnchantCandidates1201") && mi.name.equals("treasureOf")), "the flag comes from the kept candidates");
    }

    @Test
    void overwriteOfAReSignedTargetMovesToTheNewShape() {
        // 1.20.1 CombatRules.getDamageAfterAbsorb(damage, armor, toughness); 1.21.1 adds the entity and the damage source (an M row maps 1,3,4)
        ClassNode n = mixin("m/CombatRulesMixin", "net/minecraft/world/damagesource/CombatRules");
        MethodNode o = new MethodNode(ACC_PUBLIC | ACC_STATIC, "getDamageAfterAbsorb", "(FFF)F", null, null);
        o.instructions.add(new org.objectweb.asm.tree.VarInsnNode(FLOAD, 0));
        o.instructions.add(new org.objectweb.asm.tree.InsnNode(FRETURN));
        o.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Overwrite;")));
        n.methods.add(o);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        String newDesc = "(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F";
        MethodNode moved = n.methods.stream().filter(m -> m.name.equals("getDamageAfterAbsorb") && m.desc.equals(newDesc)).findFirst().orElse(null);
        assertNotNull(moved, "an overwrite in the 1.21.1 shape");
        assertEquals("Lorg/spongepowered/asm/mixin/Overwrite;", moved.visibleAnnotations.get(0).desc);
        assertTrue((moved.access & ACC_STATIC) != 0 && (moved.access & ACC_PUBLIC) != 0);
        MethodNode body = n.methods.stream().filter(m -> m.name.equals("legacyconnector$overwritten$getDamageAfterAbsorb")).findFirst().orElse(null);
        assertNotNull(body, "the mod's body under its own name");
        assertEquals("(FFF)F", body.desc);
        assertTrue(body.visibleAnnotations == null || body.visibleAnnotations.isEmpty(), "no longer an overwrite");
        assertTrue((body.access & ACC_PRIVATE) != 0);
    }

    @Test
    void yarnNamedInjectorSelectorIsReadThroughTheRefmap() {
        // a Forge jar built from an Architectury common module keeps Yarn names in its annotations (BetterF3: onKey); its refmap ties them to SRG
        ClassNode n = mixin("m/KeyHook", "net/minecraft/client/KeyboardHandler");
        MethodNode h = new MethodNode(ACC_PRIVATE, "onKey", "(JIIIILorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        h.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("onKey")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/KeyHook", Map.of("onKey", "Lnet/minecraft/client/KeyboardHandler;m_90893_(JIIII)V"));
        Mixin1201.apply(n, Map.of("m_90893_", "keyPress"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        String method = String.valueOf(((List<?>) inject.values.get(1)).get(0));
        assertTrue(method.contains("keyPress(JIIII)V"), method);
        assertEquals(1, st.refmapSpellings);
    }

    @Test
    void yarnClassesInAnAtTargetWithTheSameMemberNameAreReadThroughTheRefmap() {
        // Neruina (Architectury, 1.18.2): @At(target = "Lnet/minecraft/block/BlockState;randomTick(...)V") keeps the Mojang member name but Yarn classes
        ClassNode n = mixin("m/LevelHook", "net/minecraft/server/level/ServerLevel");
        MethodNode h = new MethodNode(ACC_PRIVATE, "hook", "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        h.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        String yarn = "Lnet/minecraft/block/BlockState;randomTick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/random/Random;)V";
        // the 1.18.2 refmap value still takes java.util.Random: 1.21.1's randomTick takes a RandomSource
        String srg = "Lnet/minecraft/world/level/block/state/BlockState;m_222972_(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;"
                + "Ljava/util/Random;)V";
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", yarn));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("tickChunk")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/LevelHook", Map.of(yarn, srg));
        Mixin1201.apply(n, Map.of("m_222972_", "randomTick"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        String target = String.valueOf(at.values.get(3));
        assertTrue(target.startsWith("Lnet/minecraft/world/level/block/state/BlockState;randomTick(Lnet/minecraft/server/level/ServerLevel;"), target);
        assertTrue(target.endsWith("Lnet/minecraft/util/RandomSource;)V"), target);
        assertEquals(1, st.refmapSpellings);
    }

    /** Yarn selectors of members without an SRG id: what a refmap value of the annotation string makes of the selector. */
    private static String spelled(String mixinTarget, String yarn, String value) {
        ClassNode n = mixin("m/NoIdHook", mixinTarget);
        MethodNode h = new MethodNode(ACC_PRIVATE, "hook", "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        h.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", yarn));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("tick")), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/NoIdHook", Map.of(yarn, value));
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        return String.valueOf(at.values.get(3));
    }

    @Test
    void aYarnSelectorOfAMemberWithoutAnSrgIdIsReadThroughTheRefmap() {
        // Forge's own method (Shulker Box Tooltip 1.20.1), and an override of a Java method (Debugify 1.18.2)
        String forge = "Lnet/minecraft/client/gui/screens/inventory/tooltip/TooltipRenderUtil;renderTooltipBackground(Lnet/minecraft/client/gui/GuiGraphics;IIIIIIIII)V";
        assertEquals(forge, spelled("net/minecraft/client/gui/GuiGraphics",
                "Lnet/minecraft/client/gui/tooltip/TooltipBackgroundRenderer;renderTooltipBackground(Lnet/minecraft/client/gui/DrawContext;IIIIIIIII)V", forge));
        String java = "Lnet/minecraft/core/NonNullList;get(I)Ljava/lang/Object;";
        assertEquals(java, spelled("net/minecraft/world/inventory/AbstractContainerMenu", "Lnet/minecraft/util/collection/DefaultedList;get(I)Ljava/lang/Object;", java));
        // a value in Fabric's intermediary (the other loader's refmap of a jar for both) is not read
        String yarn = "Lnet/minecraft/server/world/ServerWorld;close()V";
        assertEquals(yarn, spelled("net/minecraft/server/MinecraftServer", yarn, "Lnet/minecraft/class_3218;close()V"));
    }

    @Test
    void aYarnStringTargetIsReadThroughTheRefmap() {
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("targets", new ArrayList<Object>(List.of("net.minecraft.world.chunk.WorldChunk$DirectBlockEntityTickInvoker", "a.b.C"))));
        assertEquals(1, Mixin1201.refmapStringTargets(mixin, Map.of("net.minecraft.world.chunk.WorldChunk$DirectBlockEntityTickInvoker",
                "net/minecraft/world/level/chunk/LevelChunk$BoundTickingBlockEntity", "a.b.C", "a/b/C")));
        assertEquals(List.of("net/minecraft/world/level/chunk/LevelChunk$BoundTickingBlockEntity", "a.b.C"), mixin.values.get(1));
    }

    @Test
    void explicitNameTheTargetHasIsLeftAlone() {
        // a 1.20.1 jar names the Mojang member already: its refmap entry never overrides a value the 1.21.1 target has
        ClassNode n = mixin("m/FireInvoker3", "net/minecraft/world/level/block/FireBlock");
        MethodNode h = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "mod_setFlammable", "(Lnet/minecraft/world/level/block/Block;II)V", null, null);
        AnnotationNode inv = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        inv.values = new ArrayList<>(List.of("value", "setFlammable"));
        h.visibleAnnotations = new ArrayList<>(List.of(inv));
        n.methods.add(h);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmapNames = Map.of("m/FireInvoker3", Map.of("setFlammable", "m_53444_(Lnet/minecraft/world/level/block/Block;II)V"));
        Mixin1201.apply(n, Map.of("m_53444_", "somethingElse"), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals("setFlammable", inv.values.get(1));
    }

    @Test
    void exactNameIsLeftAlone() {
        ClassNode n = mixin("m/TickMixin", ENTITY);
        MethodNode h = handler(n, "onTick", "(" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "tick", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertEquals("(" + CI + ")V", h.desc);
        assertEquals("tick", methods(a).get(0));
        assertEquals(1, st.repair.exact);
        assertEquals(0, st.repair.dropped);
        assertTrue(n.methods.contains(h));
    }

    @Test
    void injectionIntoAMethodThatIsGoneIsDroppedAlone() {
        ClassNode n = mixin("m/GoneMixin", ENTITY);
        MethodNode gone = handler(n, "onGone", "(" + CI + ")V");
        injector(gone, INJECT, "noSuchMethodInAnyMinecraft", "HEAD", null);
        MethodNode ok = handler(n, "onTick", "(" + CI + ")V");
        injector(ok, INJECT, "tick", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped);
        assertFalse(n.methods.contains(gone), "the handler of the dead injection is removed");
        assertTrue(n.methods.contains(ok), "the other injection stays");
        assertTrue(st.droppedClasses.isEmpty(), "the mixin class and the mod stay");
        assertTrue(st.repair.notes.stream().anyMatch(s -> s.contains("GoneMixin.onGone") && s.contains("dropped") && s.contains("noSuchMethodInAnyMinecraft")), st.repair.notes.toString());
    }

    /**
     * A name-only {@code @Inject} at RETURN whose handler reads the 1.20.1 return type ({@code CallbackInfoReturnable<PathPackResources>}) into a method
     * that now returns an unrelated type ({@code Pack.ResourcesSupplier}): the handler's cast would fail inside the target, so it is dropped alone.
     */
    @Test
    void injectionReadingAReturnTypeThatChangedIsDropped() {
        String loader = "net/neoforged/neoforge/resource/ResourcePackLoader";
        String info = "Lnet/neoforged/neoforgespi/language/IModFileInfo;";
        ClassNode n = mixin("m/PackLoaderMixin", loader);
        MethodNode stale = handler(n, "onCreate", "(" + info + CIR + ")V");
        stale.access |= ACC_STATIC;
        stale.signature = "(" + info + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable<Llegacyconnector/v1_20_1/net/minecraftforge/resource/PathPackResources;>;)V";
        injector(stale, INJECT, "createPackForMod", "RETURN", null);
        MethodNode fits = handler(n, "onCreateFits", "(" + info + CIR + ")V");
        fits.access |= ACC_STATIC;
        fits.signature = "(" + info + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable<Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;>;)V";
        injector(fits, INJECT, "createPackForMod", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertFalse(n.methods.contains(stale), "the handler reading the old return type is removed");
        assertTrue(n.methods.contains(fits), "a handler of the new return type stays");
        assertTrue(st.repair.notes.stream().anyMatch(x -> x.contains("onCreate") && x.contains("return type")), st.repair.notes.toString());
    }

    /** A hook that goes because it uses a shadowed member 1.21.1 lacks was counted as dropped, but no line of the report named it. */
    @Test
    void aHookLostWithItsShadowIsNamedInTheReport() {
        ClassNode n = mixin("m/ShadowUserMixin", ENTITY);
        org.objectweb.asm.tree.FieldNode f = new org.objectweb.asm.tree.FieldNode(org.objectweb.asm.Opcodes.ACC_PRIVATE, "goneSince1201", "I", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode h = handler(n, "onTick", "(" + CI + ")V");
        injector(h, INJECT, "tick", "HEAD", null);
        org.objectweb.asm.tree.InsnList read = new org.objectweb.asm.tree.InsnList();
        read.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
        read.add(new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETFIELD, "m/ShadowUserMixin", "goneSince1201", "I"));
        read.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
        h.instructions.insert(read);
        h.maxStack = Math.max(h.maxStack, 1);
        Mixin1201.Stats st = run(n);
        assertFalse(n.methods.contains(h));
        assertEquals(1, st.repair.dropped);
        assertEquals(1, st.repair.droppedTargets.size(), st.repair.droppedTargets.toString());
        String report = st.droppedSummary();
        assertTrue(report.contains("m/ShadowUserMixin.onTick") && report.contains("goneSince1201"), report);
    }

    @Test
    void oneDeadSelectorOfSeveralIsRemovedFromItsAnnotation() {
        ClassNode n = mixin("m/TwoMixin", ENTITY);
        MethodNode h = handler(n, "onEither", "(" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "tick", "HEAD", null);
        ((List<Object>) a.values.get(1)).add("alsoNotThere");
        run(n);
        assertEquals(List.of("tick"), methods(a));
        assertTrue(n.methods.contains(h));
    }

    @Test
    void removedParameterIsNotRepairable() {
        ClassNode n = mixin("m/RemovedMixin", ITEM_STACK);
        // a 1.20.1 target with an extra parameter the 1.21.1 method no longer has: not an addition
        MethodNode h = handler(n, "onTooltip", "(" + PLAYER + FLAG + "I" + CIR + ")V");
        injector(h, INJECT, "getTooltipLines", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertFalse(n.methods.contains(h));
        assertEquals(1, st.repair.dropped);
        assertEquals(0, st.repair.repaired);
    }

    @Test
    void unknownOwnersAreNotJudged() {
        ClassNode n = mixin("m/OtherMixin", "com/example/SomeLibraryClass");
        MethodNode h = handler(n, "onX", "(" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "whatever", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertTrue(n.methods.contains(h));
        assertEquals("whatever", methods(a).get(0));
        assertEquals(0, st.repair.dropped + st.repair.repaired);
    }

    @Test
    void injectionPointOfAGoneCallIsDropped() {
        ClassNode n = mixin("m/AtMixin", ENTITY);
        MethodNode h = handler(n, "onCall", "(" + CI + ")V");
        injector(h, INJECT, "tick", "INVOKE", "L" + ENTITY + ";noSuchCallAnywhere()V");
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.atDropped);
        assertFalse(n.methods.contains(h), "an injector whose only injection point is gone cannot apply");
    }

    @Test
    void callTargetThatGainedAParameterIsRetargetedForInject() {
        ClassNode n = mixin("m/AtMixin2", ENTITY);
        MethodNode h = handler(n, "onCall", "(" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "tick", "INVOKE", "L" + ITEM_STACK + ";getTooltipLines(" + PLAYER + FLAG + ")Ljava/util/List;");
        Mixin1201.Stats st = run(n);
        AnnotationNode at = (AnnotationNode) ((List<?>) a.values.get(3)).get(0);
        assertEquals("L" + ITEM_STACK + ";getTooltipLines(" + CONTEXT + PLAYER + FLAG + ")Ljava/util/List;", at.values.get(3));
        assertEquals(1, st.repair.atRepaired);
        assertEquals("(" + CI + ")V", h.desc, "an @Inject handler does not mirror the call it hooks");
    }

    @Test
    void redirectSelectorRepairedWithoutTouchingTheHandler() {
        ClassNode n = mixin("m/RedirectMixin", ITEM_STACK);
        MethodNode h = handler(n, "redir", "(" + PLAYER + ")V");
        AnnotationNode a = injector(h, "Lorg/spongepowered/asm/mixin/injection/Redirect;", "getTooltipLines(" + PLAYER + FLAG + ")Ljava/util/List;", "INVOKE", "Lfoo;bar()V");
        run(n);
        assertEquals("getTooltipLines(" + CONTEXT + PLAYER + FLAG + ")Ljava/util/List;", methods(a).get(0));
        assertEquals("(" + PLAYER + ")V", h.desc);
    }

    @Test
    void ambiguousAlignmentIsNotClaimed() {
        // (int) to (int, int): the old int could be either one; Minecraft appends, so the new one is read as trailing
        assertEquals(List.of(new ParamAlignment.Insert(1, "I")), ParamAlignment.pureInsertions("(I)V", "(II)V"));
        // (float) to (int, float, float): two alignments and the old list is not a prefix: nothing is claimed
        assertNull(ParamAlignment.pureInsertions("(F)V", "(IFF)V"));
        // (Player, Flag) to (Context, Player, Flag): one way
        List<ParamAlignment.Insert> ins = ParamAlignment.pureInsertions("(" + PLAYER + FLAG + ")V", "(" + CONTEXT + PLAYER + FLAG + ")V");
        assertNotNull(ins);
        assertEquals(List.of(new ParamAlignment.Insert(0, CONTEXT)), ins);
        // a changed return type is not an addition
        assertNull(ParamAlignment.pureInsertions("(" + PLAYER + ")V", "(" + CONTEXT + PLAYER + ")I"));
        // a removed parameter is not an addition
        assertNull(ParamAlignment.pureInsertions("(" + PLAYER + FLAG + ")V", "(" + FLAG + ")V"));
    }

    @Test
    void wideParameterShiftsLaterSlots() {
        ClassNode n = mixin("m/WideMixin", ITEM_STACK);
        // a handler body reading a long parameter and a following one: slots must move by the width of the inserted parameter
        MethodNode h = handler(n, "h", "(" + PLAYER + "JI" + CIR + ")V");
        h.visibleParameterAnnotations = null;
        assertTrue(org.kylebeep.legacyconnector.loader.transform.mixin1201.HandlerResigner.resign(h, List.of(new ParamAlignment.Insert(1, "D"))));
        assertEquals("(" + PLAYER + "DJI" + CIR + ")V", h.desc);
        List<Integer> loads = new ArrayList<>();
        for (var in = h.instructions.getFirst(); in != null; in = in.getNext()) if (in instanceof VarInsnNode v) loads.add(v.var);
        assertEquals(List.of(1, 4, 6, 7), loads, "player stays, the long moves behind the double (2 slots), the int and callback follow");
    }

    @Test
    void localCaptureOfTheInsertedTypeIsRefused() {
        ClassNode n = mixin("m/LocalMixin", ITEM_STACK);
        MethodNode h = handler(n, "h", "(" + PLAYER + FLAG + CIR + PLAYER + ")V");
        // a @Local Player after the callback: the inserted parameter is a Player too, so the capture would become ambiguous
        AnnotationNode local = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Local;");
        @SuppressWarnings("unchecked") List<AnnotationNode>[] pa = (List<AnnotationNode>[]) new List<?>[4];
        pa[3] = new ArrayList<>(List.of(local));
        h.invisibleParameterAnnotations = pa;
        assertFalse(org.kylebeep.legacyconnector.loader.transform.mixin1201.HandlerResigner.canResign(h, List.of(new ParamAlignment.Insert(0, PLAYER))));
        assertTrue(org.kylebeep.legacyconnector.loader.transform.mixin1201.HandlerResigner.canResign(h, List.of(new ParamAlignment.Insert(0, CONTEXT))));
    }

    @Test
    void handlerOfANarrowerOldParameterRunsOnlyWhereTheOldTargetRan() {
        // 1.20.1 ArrowItem.isInfinite(ammo, bow, Player); 1.21.1 takes any LivingEntity: the handler runs for players only (onlyIf=)
        ClassNode n = mixin("m/ArrowMixin", "net/minecraft/world/item/ArrowItem");
        MethodNode h = handler(n, "onInfinite", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;" + CIR + ")V");
        injector(h, INJECT, "isInfinite", "RETURN", null);
        run(n);
        MethodNode w = n.methods.stream().filter(m -> m.desc.startsWith("(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;"))
                .findFirst().orElse(null);
        assertNotNull(w, "a wrapper in the 1.21.1 shape");
        List<String> calls = new ArrayList<>();
        boolean guarded = false;
        for (org.objectweb.asm.tree.AbstractInsnNode in : w.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.name);
            if (in.getOpcode() == IFEQ) guarded = true;
        }
        assertTrue(guarded, "the handler call is guarded");
        assertEquals("isPlayer", calls.get(0));
        assertTrue(calls.contains("playerOf") && calls.contains("onInfinite"));
    }

    @Test
    void handlerOfAPlayerTheNewTargetNoLongerTakesRunsOnlyWhereThePlayerIsKnown() {
        // 1.20.1 Mob.canBeLeashed(Player); 1.21.1 canBeLeashed(): the player using a lead comes from the layer (no-argument onlyIf= test and helper)
        ClassNode n = mixin("m/MobMixin", "net/minecraft/world/entity/Mob");
        MethodNode h = handler(n, "onLeash", "(Lnet/minecraft/world/entity/player/Player;" + CIR + ")V");
        injector(h, INJECT, "canBeLeashed", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.desc.equals("(" + CIR + ")V")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper in the 1.21.1 shape");
        assertEquals(List.of("hasLeashingPlayer", "leashingPlayer", "onLeash"), callNames(w));
    }

    @Test
    void handlerAtTheEndOfTheForgeStackConstructorRunsAtTheEndOfTheOneEveryStackReaches() {
        // Forge 1.20.1 ItemStack(ItemLike, int, CompoundTag capNbt); 1.21.1 private ItemStack(ItemLike, int, PatchedDataComponentMap)
        ClassNode n = mixin("m/ItemStackMixin", "net/minecraft/world/item/ItemStack");
        MethodNode h = handler(n, "init", "(Lnet/minecraft/world/level/ItemLike;ILnet/minecraft/nbt/CompoundTag;" + CI + ")V");
        injector(h, INJECT, "<init>(Lnet/minecraft/world/level/ItemLike;ILnet/minecraft/nbt/CompoundTag;)V", "TAIL", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.desc.equals("(Lnet/minecraft/world/level/ItemLike;ILnet/minecraft/core/component/PatchedDataComponentMap;" + CI + ")V"))
                .findFirst().orElse(null);
        assertNotNull(w, "a wrapper in the 1.21.1 shape");
        assertEquals(List.of("nullTag", "init"), callNames(w));
    }

    @Test
    void handlerOfTheFrozenRegistryAccessReadsTheCompositeOfTheNewLayers() {
        // 1.19.2/1.20.1 WorldStem.registryAccess()Frozen; 1.21.1 the record component registries()LayeredRegistryAccess
        ClassNode n = mixin("m/WorldStemMixin", "net/minecraft/server/WorldStem");
        MethodNode h = handler(n, "onAccess", "(" + CIR + ")V");
        injector(h, INJECT, "registryAccess()Lnet/minecraft/core/RegistryAccess$Frozen;", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.name.equals("onAccess$mcc1201")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper converting the value");
        assertTrue(callNames(w).contains("frozenOfLayered") && callNames(w).contains("onAccess"), callNames(w).toString());
    }

    @Test
    void handlerOfTheOldLootTableSetterGetsTheLocationAndTheSeed() {
        // 1.20.1 setLootTable(ResourceLocation, long); 1.21.1 setLootTable(ResourceKey) on the block entity
        ClassNode n = mixin("m/ChestMixin", "net/minecraft/world/level/block/entity/RandomizableContainerBlockEntity");
        MethodNode h = handler(n, "onSet", "(Lnet/minecraft/resources/ResourceLocation;J" + CI + ")V");
        injector(h, INJECT, "setLootTable", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.desc.equals("(Lnet/minecraft/resources/ResourceKey;" + CI + ")V")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper in the 1.21.1 shape");
        assertEquals(List.of("lootTableLocation", "lootTableSeedOf", "onSet"), callNames(w));
    }

    @Test
    void handlerOfAVoidTargetThatNowAnswersAValueKeepsWhatACancelMeant() {
        // 1.20.1 MobEffect.applyEffectTick returned nothing; 1.21.1 answers whether the effect stays: the handler gets the returnable as its info, then voidCancel=
        ClassNode n = mixin("m/EffectMixin", "net/minecraft/world/effect/MobEffect");
        MethodNode h = handler(n, "onTick", "(Lnet/minecraft/world/entity/LivingEntity;I" + CI + ")V");
        injector(h, INJECT, "applyEffectTick", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.desc.equals("(Lnet/minecraft/world/entity/LivingEntity;I" + CIR + ")V")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper taking the CallbackInfoReturnable");
        List<String> calls = new ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode in : w.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("onTick", "keepEffect"), calls);
    }

    @Test
    void instanceHandlerOfAnInstanceTargetThatBecameStaticWithNewParametersIsMadeStatic() {
        // 1.20 Screen.getTooltipFromItem(ItemStack) is the static getTooltipFromItem(Minecraft, ItemStack) (M row): a handler that never reads the mixin
        // instance becomes static before its wrapper is built, so the wrapper is static as the target needs
        ClassNode n = mixin("m/TooltipMixin", "net/minecraft/client/gui/screens/Screen");
        MethodNode h = handler(n, "onTooltip", "(Lnet/minecraft/world/item/ItemStack;" + CIR + ")V");
        injector(h, INJECT, "getTooltipFromItem", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertTrue((h.access & ACC_STATIC) != 0, "the handler is static");
        MethodNode w = n.methods.stream().filter(m -> m.desc.equals("(Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/item/ItemStack;" + CIR + ")V")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper of the 1.21.1 shape");
        assertTrue((w.access & ACC_STATIC) != 0, "the wrapper is static");
        for (org.objectweb.asm.tree.AbstractInsnNode in : w.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("onTooltip")) assertEquals(INVOKESTATIC, mi.getOpcode());
        }
    }

    @Test
    void instanceHandlerReadingTheMixinIsDroppedWhenTheRemappedTargetIsStatic() {
        ClassNode n = mixin("m/TooltipThisMixin", "net/minecraft/client/gui/screens/Screen");
        MethodNode h = handler(n, "onTooltip", "(Lnet/minecraft/world/item/ItemStack;" + CIR + ")V");
        h.instructions.insert(new InsnNode(POP));
        h.instructions.insert(new VarInsnNode(ALOAD, 0));
        injector(h, INJECT, "getTooltipFromItem", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped);
        assertTrue((h.access & ACC_STATIC) == 0);
    }

    /** The names the wrapper calls, without their owners. */
    private static List<String> callNames(MethodNode w) {
        return calls(w).stream().map(c -> c.substring(c.lastIndexOf('.') + 1)).toList();
    }

    @Test
    void postAttackHandlersRunWhereTheOldCallsRan() {
        // 1.20.1 doPostDamageEffects(attacker, target) / doPostHurtEffects(victim, attacker) are both 1.21.1 doPostAttackEffectsWithItemSource
        String post = "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/item/ItemStack;" + CI + ")V";
        ClassNode n = mixin("m/PostMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode damage = handler(n, "onDamage", "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;" + CI + ")V");
        damage.access |= ACC_STATIC;
        injector(damage, INJECT, "doPostDamageEffects", "TAIL", null);
        ClassNode n2 = mixin("m/HurtMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode hurt = handler(n2, "onHurt", "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;" + CI + ")V");
        hurt.access |= ACC_STATIC;
        injector(hurt, INJECT, "doPostHurtEffects", "TAIL", null);
        assertEquals(0, run(n).repair.dropped);
        assertEquals(0, run(n2).repair.dropped);
        MethodNode w1 = n.methods.stream().filter(m -> m.desc.equals(post)).findFirst().orElse(null);
        MethodNode w2 = n2.methods.stream().filter(m -> m.desc.equals(post)).findFirst().orElse(null);
        assertNotNull(w1);
        assertNotNull(w2);
        assertEquals(List.of("asksAttacker", "livingAttackerOf", "onDamage"), callNames(w1));
        assertEquals(List.of("isLiving", "asksHurt", "livingOf", "attackerOf", "onHurt"), callNames(w2), "both tests of onlyIf run before the handler");
    }

    @Test
    void knockbackBonusHandlerChangesTheStrengthByWhatItAdded() {
        ClassNode n = mixin("m/KnockbackMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode h = handler(n, "onKnockback", "(Lnet/minecraft/world/entity/LivingEntity;" + CIR + ")V");
        h.access |= ACC_STATIC;
        injector(h, INJECT, "getKnockbackBonus", "RETURN", null);
        assertEquals(0, run(n).repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.desc.startsWith("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;")).findFirst().orElse(null);
        assertNotNull(w);
        List<String> c = callNames(w);
        assertTrue(c.containsAll(List.of("isMeleeSource", "livingAttackerOf", "knockbackLevel", "onKnockback", "knockbackWithLevel")), c.toString());
        assertTrue(c.indexOf("isMeleeSource") < c.indexOf("onKnockback"));
    }

    @Test
    void addPlayerHandlerRunsForPlayersAddedAsEntities() {
        ClassNode n = mixin("m/ClientLevelMixin", "net/minecraft/client/multiplayer/ClientLevel");
        MethodNode h = handler(n, "onAdd", "(ILnet/minecraft/client/player/AbstractClientPlayer;" + CI + ")V");
        injector(h, INJECT, "addPlayer", "RETURN", null);
        assertEquals(0, run(n).repair.dropped);
        MethodNode w = n.methods.stream().filter(m -> m.desc.equals("(Lnet/minecraft/world/entity/Entity;" + CI + ")V")).findFirst().orElse(null);
        assertNotNull(w);
        assertEquals(List.of("isClientPlayer", "entityId", "clientPlayerOf", "onAdd"), callNames(w));
    }

    @Test
    void instanceHandlerCannotTakeAStaticTargetThatReplacedAnInstanceMethod() {
        // Enchantment.getFullname(int) became the static getFullname(Holder, int): an instance handler cannot be re-signed onto it
        ClassNode n = mixin("m/FullnameMixin", "net/minecraft/world/item/enchantment/Enchantment");
        MethodNode h = handler(n, "onName", "(I" + CIR + ")V");
        injector(h, INJECT, "getFullname", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped);
        assertEquals(0, st.repair.repaired);
        assertFalse(n.methods.contains(h));
    }

    @Test
    void srgAndIntermediaryNamesThatNoTableMovedAreNotJudged() {
        ClassNode n = mixin("m/SrgMixin", ENTITY);
        MethodNode h = handler(n, "onX", "(" + CI + ")V");
        injector(h, INJECT, "m_9999999_", "HEAD", null);
        MethodNode h2 = handler(n, "onY", "(" + CI + ")V");
        injector(h2, INJECT, "method_99999", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertTrue(n.methods.contains(h) && n.methods.contains(h2));
        assertEquals(0, st.repair.dropped);
        assertEquals(2, st.repair.unproven);
    }

    @Test
    void zeroCaptureHandlerDoesNotFollowAChangedReturnType() {
        // EntityType.getDefaultLootTable() returned a ResourceLocation in 1.20.1 and returns a ResourceKey in 1.21.1 (no row): the handler would set a value of the wrong type
        ClassNode n = mixin("m/LootMixin", "net/minecraft/world/entity/EntityType");
        MethodNode h = handler(n, "onLootTable", "(" + CIR + ")V");
        injector(h, INJECT, "getDefaultLootTable()Lnet/minecraft/resources/ResourceLocation;", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped);
        assertFalse(n.methods.contains(h));
    }

    @Test
    void ownerQualifiedDefineSynchedDataGetsTheBuilderHandler() {
        ClassNode n = mixin("m/DataMixin", ENTITY);
        MethodNode h = handler(n, "onData", "(" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "L" + ENTITY + ";defineSynchedData()V", "TAIL", null);
        Mixin1201.Stats st = run(n);
        assertEquals("L" + ENTITY + ";defineSynchedData(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V", methods(a).get(0));
        assertEquals("(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;" + CI + ")V", h.desc);
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void refmapDescriptorLetsAPartialHandlerFindItsOverload() {
        // the handler captured only the Player of the 1.20.1 (Player, TooltipFlag) method; the refmap knows the full old descriptor
        ClassNode n = mixin("m/RefmapMixin", ITEM_STACK);
        MethodNode h = handler(n, "onTooltip", "(" + PLAYER + CIR + ")V");
        injector(h, INJECT, "getTooltipLines", "RETURN", null);
        Map<String, byte[]> files = Map.of("m.refmap.json", ("{\"mappings\":{\"m/RefmapMixin\":{\"getTooltipLines\":\"m_41651_(" + PLAYER + FLAG + ")Ljava/util/List;\"}}}").getBytes());
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmaps = Refmaps.parse(files);
        assertEquals("(" + PLAYER + FLAG + ")Ljava/util/List;", st.refmaps.get("m/RefmapMixin").get("getTooltipLines"));
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals("(" + CONTEXT + PLAYER + CIR + ")V", h.desc);
        assertEquals(1, st.repair.repaired);
    }

    private static Mixin1201.Stats runWithRefmap(ClassNode n, String selector, String refmapValue) {
        Map<String, byte[]> files = Map.of("m.refmap.json", ("{\"mappings\":{\"" + n.name + "\":{\"" + selector + "\":\"" + refmapValue + "\"}}}").getBytes());
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.refmaps = Refmaps.parse(files);
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        return st;
    }

    @Test
    void aNameOnlySelectorIsPinnedToTheRefmapOverloadWhen1211DeclaresSeveral() {
        // Botania: getRandomItemsRaw(LootContext, Consumer); 1.21.1 declares getRandomItemsRaw(LootParams, Consumer) first, which Mixin would take
        String loot = "net/minecraft/world/level/storage/loot/";
        String old = "(L" + loot + "LootContext;Ljava/util/function/Consumer;)V";
        ClassNode n = mixin("m/LootRawMixin", loot + "LootTable");
        MethodNode h = handler(n, "onRaw", "(L" + loot + "LootContext;Ljava/util/function/Consumer;" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "getRandomItemsRaw", "RETURN", null);
        Mixin1201.Stats st = runWithRefmap(n, "getRandomItemsRaw", "m_79131_" + old);
        assertEquals("getRandomItemsRaw" + old, methods(a).get(0));
        assertEquals("(L" + loot + "LootContext;Ljava/util/function/Consumer;" + CI + ")V", h.desc, "the handler is unchanged");
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void aNameOnlyModifyVariableSelectorIsPinnedToTheRefmapOverloadToo() {
        // Botania's filterDisposables: @ModifyVariable(argsOnly) of the Consumer, capturing the LootContext; Mixin took the LootParams overload
        String loot = "net/minecraft/world/level/storage/loot/";
        String old = "(L" + loot + "LootContext;Ljava/util/function/Consumer;)V";
        ClassNode n = mixin("m/LootRawModifyMixin", loot + "LootTable");
        MethodNode h = new MethodNode(ACC_PRIVATE, "filter", "(Ljava/util/function/Consumer;L" + loot + "LootContext;)Ljava/util/function/Consumer;", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 1));
        h.instructions.add(new InsnNode(ARETURN));
        h.maxLocals = 3;
        h.maxStack = 1;
        n.methods.add(h);
        AnnotationNode a = injector(h, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "getRandomItemsRaw", "HEAD", null);
        a.values.addAll(List.of("argsOnly", true));
        Mixin1201.Stats st = runWithRefmap(n, "getRandomItemsRaw", "m_79131_" + old);
        assertEquals("getRandomItemsRaw" + old, methods(a).get(0));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void aPrivateCopyOfAPrivateTargetMethodIsMadePublic() {
        // Hexerei's armor layer mixin copies HumanoidArmorLayer.usesInnerModel (private) without annotation; Mixin merges it as an overwrite and refused it
        // once another jar's access transformer had made the target public ("cannot reduce visibility")
        ClassNode n = mixin("m/ArmorLayerMixin", "net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer");
        MethodNode copy = new MethodNode(ACC_PRIVATE, "usesInnerModel", "(Lnet/minecraft/world/entity/EquipmentSlot;)Z", null, null);
        copy.instructions.add(new InsnNode(ICONST_0));
        copy.instructions.add(new InsnNode(IRETURN));
        copy.maxStack = 1;
        copy.maxLocals = 2;
        n.methods.add(copy);
        MethodNode own = new MethodNode(ACC_PRIVATE, "hexOwnHelper", "()V", null, null);
        own.instructions.add(new InsnNode(RETURN));
        n.methods.add(own);
        run(n);
        assertEquals(ACC_PUBLIC, copy.access & (ACC_PUBLIC | ACC_PRIVATE));
        assertEquals(ACC_PRIVATE, own.access & (ACC_PUBLIC | ACC_PRIVATE), "a method the target does not declare stays private");
    }

    @Test
    void aNameOnlySelectorOfASingleOverloadStaysAsItIs() {
        ClassNode n = mixin("m/EmptyMixin", ITEM_STACK);
        MethodNode h = handler(n, "onEmpty", "(" + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "isEmpty", "HEAD", null);
        Mixin1201.Stats st = runWithRefmap(n, "isEmpty", "m_41619_()Z");
        assertEquals("isEmpty", methods(a).get(0));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void aGetDropsHandlerCapturingThe1192BuilderGetsItOverTheNewParameters() {
        // Steam 'n' Rails: getDrops(BlockState, LootContext.Builder) at RETURN; stage C made the capture LegacyLootContextBuilder1192, 1.21.1 takes LootParams.Builder
        String legacy = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyLootContextBuilder1192;";
        String state = "Lnet/minecraft/world/level/block/state/BlockState;";
        ClassNode n = mixin("m/DropsMixin", "net/minecraft/world/level/block/state/BlockBehaviour");
        MethodNode h = handler(n, "onDrops", "(" + state + legacy + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "getDrops", "RETURN", null);
        Mixin1201.Stats st = runWithRefmap(n, "getDrops", "m_7381_(" + state + legacy + ")Ljava/util/List;");
        assertEquals(0, st.repair.dropped);
        // 1.21.1 declares one getDrops, which the name-only selector takes
        assertEquals("getDrops", methods(a).get(0));
        assertEquals("(" + state + "Lnet/minecraft/world/level/storage/loot/LootParams$Builder;" + CIR + ")V", h.desc);
        assertTrue(callNames(h).contains("wrap"), callNames(h).toString());
    }

    @Test
    void anOwnerQualifiedSelectorFollowsItsClassOntoTheStandInTheMixinTargets() {
        // Steam 'n' Rails 1.19.2: @Mixin(LootTables) is a mixin of the layer's LegacyLootData; its refmap selectors still name LootTables, which Mixin
        // rejects for the whole class ("target class not supported")
        String data = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData";
        String old = "Lnet/minecraft/world/level/storage/loot/LootTables;";
        ClassNode n = mixin("m/LootTablesMixin", data);
        MethodNode h = handler(n, "cancelError", "(Lcom/google/common/collect/ImmutableMap$Builder;Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonElement;" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, old + "lambda$apply$0(Lcom/google/common/collect/ImmutableMap$Builder;Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonElement;)V",
                "INVOKE", "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V");
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), st);
        assertTrue(h.invisibleAnnotations != null && h.invisibleAnnotations.contains(a));
        assertTrue(String.valueOf(methods(a).get(0)).startsWith("L" + data + ";lambda$apply$0("), "the selector names the target: " + methods(a));
        // a selector of a class the mixin does not target keeps the stand-in's original name (the stand-in is never named in strings otherwise)
        ClassNode other = mixin("m/OtherMixin", ITEM_STACK);
        MethodNode h2 = handler(other, "onEmpty", "(" + CIR + ")V");
        AnnotationNode a2 = injector(h2, INJECT, "isEmpty", "HEAD", null);
        Mixin1201.apply(other, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.19.2"), new Mixin1201.Stats());
        assertEquals("isEmpty", methods(a2).get(0));
    }

    /** A handler that reads only {@code this} and its callback (its last parameter). */
    private static MethodNode thisOnlyHandler(ClassNode n, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        int slot = 1;
        Type[] args = Type.getArgumentTypes(desc);
        for (int i = 0; i < args.length - 1; i++) slot += args[i].getSize();
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, slot));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = slot + 1;
        m.maxStack = 1;
        n.methods.add(m);
        return m;
    }

    @Test
    void anInjectHandlerReadingNoneOfItsCapturesFitsAReshapedConstructor() {
        // TextureAtlasSprite(TextureAtlas, Info, mips, w, h, x, y, NativeImage) at RETURN; 1.21.1's constructor is
        // (ResourceLocation, SpriteContents, int, int, int, int). A handler of parameters no row gives (one more in front), which registers this only
        String sprite = "net/minecraft/client/renderer/texture/TextureAtlasSprite";
        String captures = "Lnet/minecraft/client/renderer/texture/TextureAtlas;Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacySpriteInfo1192;IIIII"
                + "Lcom/mojang/blaze3d/platform/NativeImage;";
        ClassNode n = mixin("m/SpriteMixin", sprite);
        MethodNode h = thisOnlyHandler(n, "onInit", "(Ljava/lang/String;" + captures + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "<init>", "RETURN", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertEquals("(" + CI + ")V", h.desc, "only the callback");
        // the callback is copied from slot 1 into the slot the body reads (after this and 1+1+1+5+1 captured slots)
        assertTrue(h.instructions.getFirst() instanceof VarInsnNode l && l.getOpcode() == ALOAD && l.var == 1);
        assertTrue(h.instructions.getFirst().getNext() instanceof VarInsnNode s2 && s2.getOpcode() == ASTORE && s2.var == 10);
        // a handler of the row's parameters (Steam 'n' Rails; Copycats keeps the info and the image to build the sprite of one part of a block) gets them from the contents;
        // its refmap still names the old Info class
        String refmap = "<init>(" + captures.replace("org/kylebeep/legacyconnector/v1_19_2/migrate/LegacySpriteInfo1192", sprite + "$Info") + ")V";
        ClassNode n2 = mixin("m/SpriteMixin2", sprite);
        MethodNode h2 = handler(n2, "onInit", "(" + captures + CI + ")V");
        injector(h2, INJECT, "<init>", "RETURN", null);
        Mixin1201.Stats st2 = runWithRefmap(n2, "<init>", refmap);
        assertEquals(0, st2.repair.dropped);
        assertEquals("(" + captures + CI + ")V", h2.desc);
        MethodNode w2 = find(n2, "onInit$mcc1201");
        assertEquals("(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/texture/SpriteContents;IIII" + CI + ")V", w2.desc);
        assertEquals(List.of("atlas", "info", "mipLevel", "image", "onInit"), callNames(w2));
        // values no row gives: that hook alone is left out, not the class with it
        ClassNode n3 = mixin("m/SpriteMixin3", sprite);
        MethodNode h3 = handler(n3, "onInit", "(Ljava/lang/String;" + captures + CI + ")V");
        injector(h3, INJECT, "<init>", "RETURN", null);
        n3.methods.add(thisOnlyHandler(mixin("m/Other", sprite), "own", "(" + CI + ")V"));
        Mixin1201.Stats st3 = runWithRefmap(n3, "<init>", "<init>(Ljava/lang/String;" + refmap.substring(7));
        assertEquals(1, st3.repair.dropped);
        assertEquals(List.of("own"), n3.methods.stream().map(m -> m.name).toList());
    }

    @Test
    void aWrapOperationCapturingTheOldParametersGetsThemRebuilt() {
        // Valkyrien Skies: @WrapOperation of renderBreakingTexture in renderLevel, the handler also takes renderLevel's 1.20.1 parameters
        String call = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;"
                + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/neoforged/neoforge/client/model/data/ModelData;)V";
        String operation = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";
        String values = "(Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;" + call.substring(1, call.length() - 2) + operation;
        String rest = "Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;";
        ClassNode n = mixin("m/BlockDamageMixin", "net/minecraft/client/renderer/LevelRenderer");
        MethodNode h = handler(n, "renderBlockDamage", values + "Lcom/mojang/blaze3d/vertex/PoseStack;FJZ" + rest + ")V");
        AnnotationNode a = injector(h, "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", "renderLevel", "INVOKE",
                "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderBreakingTexture" + call);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        MethodNode w = find(n, "renderBlockDamage$mcc1201");
        assertEquals(values + "Lnet/minecraft/client/DeltaTracker;Z" + rest + "Lorg/joml/Matrix4f;)V", w.desc);
        assertTrue(w.invisibleAnnotations.contains(a), "the hook is the wrapper's");
        assertTrue(h.invisibleAnnotations == null || !h.invisibleAnnotations.contains(a));
        assertEquals(List.of("cameraPose", "partialTick", "noTime", "renderBlockDamage"), callNames(w));
    }

    /** Valkyrien Skies: @WrapMethod of GameEventDispatcher.post, which takes the event's holder now; Mixin refuses the class ("invalid signature"). */
    @Test
    void aMethodWrapperOfTheOldParametersGetsThemFromTheNewOnes() throws Exception {
        ClassNode n = mixin("m/ShipListeners", "net/minecraft/world/level/gameevent/GameEventDispatcher");
        String rest = "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/gameevent/GameEvent$Context;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)V";
        String wrap = "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;";
        MethodNode old = handler(n, "old", "(Lnet/minecraft/world/level/gameevent/GameEvent;" + rest);
        MethodNode now = handler(n, "now", "(Lnet/minecraft/core/Holder;" + rest);
        // a shape no row knows: that hook goes alone
        MethodNode other = handler(n, "other", "(Ljava/lang/String;" + rest);
        for (MethodNode m : List.of(old, now, other)) {
            AnnotationNode a = new AnnotationNode(wrap);
            a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("post"))));
            m.invisibleAnnotations = new ArrayList<>(List.of(a));
        }
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped);
        assertFalse(n.methods.contains(other));
        assertTrue(now.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(wrap)));
        // the old handler stays as it is, called by a wrapper of the 1.21.1 parameters that carries the annotation
        assertTrue(n.methods.contains(old) && old.invisibleAnnotations.stream().noneMatch(a -> a.desc.equals(wrap)));
        MethodNode w = find(n, "old$mcc1201");
        assertEquals("(Lnet/minecraft/core/Holder;" + rest, w.desc);
        AnnotationNode moved = w.invisibleAnnotations.stream().filter(a -> a.desc.equals(wrap)).findFirst().orElseThrow();
        assertEquals(List.of("post(Lnet/minecraft/core/Holder;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V"), methods(moved));
        List<String> calls = new ArrayList<>();
        for (var insn : w.instructions) if (insn instanceof org.objectweb.asm.tree.MethodInsnNode c) calls.add(c.name);
        assertEquals(List.of("gameEventOf", "oldArguments", "old"), calls);
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(n.name, w);
    }

    @Test
    void aShadowOfTheOldOuterSpriteReadsTheContentsAndItsOwnerAndTheFrameOrdinalFollows() {
        // Steam 'n' Rails: @Mixin(TextureAtlasSprite.AnimatedTexture) shadows its outer sprite and modifies uploadFrame(frame)'s frame (ordinal 0 int);
        // 1.21.1: SpriteContents.AnimatedTexture, outer SpriteContents, uploadFrame(x, y, frame)
        String tex = "net/minecraft/client/renderer/texture/";
        ClassNode n = mixin("m/AnimatedMixin", tex + "SpriteContents$AnimatedTexture");
        org.objectweb.asm.tree.FieldNode shadow = new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "f_174747_", "L" + tex + "TextureAtlasSprite;", null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(shadow);
        MethodNode h = new MethodNode(ACC_PRIVATE, "modifyFrame", "(I)I", null, null);
        h.instructions.add(new VarInsnNode(ALOAD, 0));
        h.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "f_174747_", "L" + tex + "TextureAtlasSprite;"));
        h.instructions.add(new InsnNode(POP));
        h.instructions.add(new VarInsnNode(ILOAD, 1));
        h.instructions.add(new InsnNode(IRETURN));
        h.maxLocals = 2;
        h.maxStack = 1;
        n.methods.add(h);
        AnnotationNode a = injector(h, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "uploadFrame", "LOAD", null);
        a.values.addAll(List.of("argsOnly", true, "ordinal", 0));
        runWithRefmap(n, "uploadFrame", "L" + tex + "SpriteContents$AnimatedTexture;uploadFrame(I)V");
        assertTrue(n.methods.contains(h), "the handler stays");
        assertEquals("this$0", shadow.name);
        assertEquals("L" + tex + "SpriteContents;", shadow.desc);
        var get = (org.objectweb.asm.tree.FieldInsnNode) h.instructions.get(1);
        assertEquals("this$0", get.name);
        var lookup = (org.objectweb.asm.tree.MethodInsnNode) get.getNext();
        assertEquals("org/kylebeep/legacyconnector/v1_19_2/client/SpriteOwners1192", lookup.owner);
        assertEquals("(L" + tex + "SpriteContents;)L" + tex + "TextureAtlasSprite;", lookup.desc);
        assertEquals(List.of("uploadFrame(III)V"), methods(a));
        int ord = -1;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if ("ordinal".equals(a.values.get(i))) ord = (Integer) a.values.get(i + 1);
        assertEquals(2, ord, "the frame is the third int of 1.21.1's uploadFrame(x, y, frame)");
        // FrameInfo is a static class in both versions: a sprite shadow there is not an outer read and is left to the usual missing-shadow handling
        ClassNode n2 = mixin("m/FrameInfoMixin", tex + "SpriteContents$FrameInfo");
        org.objectweb.asm.tree.FieldNode s2 = new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "sprite", "L" + tex + "TextureAtlasSprite;", null, null);
        s2.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n2.fields.add(s2);
        run(n2);
        assertFalse(n2.fields.stream().anyMatch(f -> f.name.equals("this$0")));
    }

    @Test
    void aShadowOfTheSpritesOldAnimatedTextureReadsItFromTheContentsAndItsFirstFrameUploadGoesThroughTheSprite() {
        // Steam 'n' Rails: a TextureAtlasSprite mixin reads the sprite's animatedTexture (1.19.3: SpriteContents.animatedTexture) and calls its
        // uploadFirstFrame() (1.21.1: uploadFirstFrame(x, y), the sprite's origin)
        String tex = "net/minecraft/client/renderer/texture/";
        String at = tex + "SpriteContents$AnimatedTexture";
        ClassNode n = mixin("m/SpriteToggleMixin", tex + "TextureAtlasSprite");
        org.objectweb.asm.tree.FieldNode shadow = new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "animatedTexture", "L" + at + ";", null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(shadow);
        MethodNode m = new MethodNode(ACC_PUBLIC, "uploadFrame", "(Z)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "animatedTexture", "L" + at + ";"));
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEVIRTUAL, at, "uploadFirstFrame", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 2;
        m.maxStack = 1;
        n.methods.add(m);
        run(n);
        assertEquals("contents", shadow.name);
        assertEquals("L" + tex + "SpriteContents;", shadow.desc);
        List<String> code = new ArrayList<>();
        for (var in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi) code.add(fi.owner + "." + fi.name);
            else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) code.add(mi.owner + "." + mi.name + mi.desc);
        }
        assertEquals(List.of(n.name + ".contents", tex + "SpriteContents.animatedTexture", at + ".this$0",
                "org/kylebeep/legacyconnector/v1_19_2/client/SpriteOwners1192.uploadFirstFrame(L" + tex + "SpriteContents;)V"), code, "not stubbed to a default");
    }

    @Test
    void reorderedVanillaTargetGetsAWrapperHandler() {
        String old6 = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/renderer/LightTexture;"
                + "Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;)V";
        ClassNode n = mixin("m/EngineMixin", "net/minecraft/client/particle/ParticleEngine");
        MethodNode h = handler(n, "onRender", "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;"
                + "Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "render" + old6, "RETURN", null);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onRender$mcc1201");
        assertNotNull(w, "a wrapper with the 1.21.1 parameters");
        assertEquals("(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;"
                + "Ljava/util/function/Predicate;" + CI + ")V", w.desc);
        assertTrue(w.invisibleAnnotations.contains(a), "the injector moved to the wrapper");
        assertTrue(h.invisibleAnnotations == null || !h.invisibleAnnotations.contains(a));
        assertEquals("render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
                methods(a).get(0));
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void parameterNarrowedToASubclassKeepsTheHandler() {
        // ClientboundUpdateMobEffectPacket.write(FriendlyByteBuf) became write(RegistryFriendlyByteBuf), a subclass: the old handler takes the new buffer as it is
        ClassNode n = mixin("m/PacketMixin", "net/minecraft/network/protocol/game/ClientboundUpdateMobEffectPacket");
        MethodNode h = handler(n, "onWrite", "(Lnet/minecraft/network/FriendlyByteBuf;" + CI + ")V");
        AnnotationNode a = injector(h, INJECT, "write(Lnet/minecraft/network/FriendlyByteBuf;)V", "TAIL", null);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onWrite$mcc1201");
        assertNotNull(w, "a wrapper with the 1.21.1 parameter; notes: " + st.repair.notes);
        assertEquals("(Lnet/minecraft/network/RegistryFriendlyByteBuf;" + CI + ")V", w.desc);
        assertEquals("write(Lnet/minecraft/network/RegistryFriendlyByteBuf;)V", methods(a).get(0));
        assertTrue(w.invisibleAnnotations.contains(a));
    }

    @Test
    void oldBooleanResultHandlerRunsWhereTheNewTargetBreaksTheItem() {
        // ItemStack.hurt(int, RandomSource, ServerPlayer) -> boolean "broke" became hurtAndBreak(int, ServerLevel, LivingEntity, Consumer), which breaks the item itself
        ClassNode n = mixin("m/HurtMixin", ITEM_STACK);
        MethodNode h = handler(n, "onHurt", "(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;" + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z", "TAIL", null);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onHurt$mcc1201");
        assertNotNull(w, "notes: " + st.repair.notes);
        assertEquals("(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;" + CI + ")V", w.desc);
        assertEquals("hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V", methods(a).get(0));
        AnnotationNode at = (AnnotationNode) ((List<?>) a.values.get(a.values.indexOf("at") + 1)).get(0);
        assertEquals(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/item/ItemStack;shrink(I)V"), at.values);
        assertEquals(Boolean.TRUE, a.values.get(a.values.indexOf("cancellable") + 1));
        List<String> calls = new ArrayList<>();
        for (var in = w.instructions.getFirst(); in != null; in = in.getNext()) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("returnableBreaking", "levelRandom", "serverPlayerOf", "onHurt", "propagateBreak"), calls);
    }

    @Test
    void headHandlerOfTheOldBooleanTargetStaysAtTheHead() {
        ClassNode n = mixin("m/HurtHeadMixin", ITEM_STACK);
        MethodNode h = handler(n, "onHurt", "(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;" + CIR + ")V");
        AnnotationNode a = injector(h, INJECT, "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z", "HEAD", null);
        run(n);
        MethodNode w = find(n, "onHurt$mcc1201");
        assertNotNull(w);
        AnnotationNode at = (AnnotationNode) ((List<?>) a.values.get(a.values.indexOf("at") + 1)).get(0);
        assertEquals(List.of("value", "HEAD"), at.values);
        List<String> calls = new ArrayList<>();
        for (var in = w.instructions.getFirst(); in != null; in = in.getNext()) if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) calls.add(mi.name);
        assertTrue(calls.contains("returnableOf") && calls.contains("propagate"), calls.toString());
    }

    @Test
    void injectionIntoAMethodTheLayerPutsBackIsKept() {
        // EnchantmentHelper.getFireAspect(LivingEntity) is gone from 1.21.1; the layer's LegacyQueryMethodsMixin adds it back (E row)
        ClassNode n = mixin("m/FireMixin", "net/minecraft/world/item/enchantment/EnchantmentHelper");
        MethodNode h = new MethodNode(ACC_PRIVATE | ACC_STATIC, "onFire", "(Lnet/minecraft/world/entity/LivingEntity;" + CIR + ")V", null, null);
        h.instructions.add(new InsnNode(RETURN));
        n.methods.add(h);
        AnnotationNode a = injector(h, INJECT, "getFireAspect(Lnet/minecraft/world/entity/LivingEntity;)I", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertTrue(h.invisibleAnnotations.contains(a), "kept: " + st.repair.notes);
        assertEquals(0, st.repair.dropped);
        assertEquals("getFireAspect(Lnet/minecraft/world/entity/LivingEntity;)I", methods(a).get(0));
    }

    @Test
    void injectionsIntoThePutBack1192CommandMethodsAreKept() {
        // 1.19.2's LocalPlayer.commandSigned/commandUnsigned moved to ClientPacketListener in 1.19.3; LocalPlayerCommands1192Mixin puts them back (E rows)
        ClassNode n = mixin("m/CommandMixin", "net/minecraft/client/player/LocalPlayer");
        MethodNode u = new MethodNode(ACC_PRIVATE, "onUnsigned", "(Ljava/lang/String;" + CIR + ")V", null, null);
        u.instructions.add(new InsnNode(RETURN));
        n.methods.add(u);
        AnnotationNode a = injector(u, INJECT, "commandUnsigned(Ljava/lang/String;)Z", "HEAD", null);
        MethodNode s2 = new MethodNode(ACC_PRIVATE, "onSigned", "(Ljava/lang/String;Lnet/minecraft/network/chat/Component;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        s2.instructions.add(new InsnNode(RETURN));
        n.methods.add(s2);
        AnnotationNode b = injector(s2, INJECT, "commandSigned(Ljava/lang/String;Lnet/minecraft/network/chat/Component;)V", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertTrue(u.invisibleAnnotations.contains(a), "kept: " + st.repair.notes);
        assertTrue(s2.invisibleAnnotations.contains(b), "kept: " + st.repair.notes);
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void aHeadCaptureOfARemovedParameterFollowsWhatCarriesItNow() {
        // a library keeps renderLevel's PoseStack and partial tick through @ModifyVariable at HEAD; 1.21.1's renderLevel has neither parameter
        ClassNode n = mixin("m/LevelRendererCaptureMixin", "net/minecraft/client/renderer/LevelRenderer");
        String pose = "Lcom/mojang/blaze3d/vertex/PoseStack;";
        MethodNode ps = handler(n, "keepPose", "(" + pose + ")" + pose);
        ps.instructions.clear();
        ps.instructions.add(new VarInsnNode(ALOAD, 1));
        ps.instructions.add(new InsnNode(ARETURN));
        injector(ps, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "renderLevel", "HEAD", null);
        MethodNode pt = handler(n, "keepTick", "(F)F");
        pt.instructions.clear();
        pt.instructions.add(new VarInsnNode(FLOAD, 1));
        pt.instructions.add(new InsnNode(FRETURN));
        injector(pt, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "renderLevel", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertTrue(ps.invisibleAnnotations == null || ps.invisibleAnnotations.isEmpty(), "the @ModifyVariable left the handler");
        // the camera pose stack is 1.21.1's frustum matrix (row flag rewrap0): the handler's answer goes back into it
        MethodNode wp = find(n, "keepPose$mcc1201rewrap");
        assertTrue(wp != null, "wrapper added: " + st.repair.notes);
        assertEquals("(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;", wp.desc);
        AnnotationNode inject = wp.invisibleAnnotations.get(0);
        assertEquals("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", inject.desc);
        assertEquals(0, annotationValue(inject, "ordinal"), "the first Matrix4f");
        assertEquals(List.of("MixinTargetClientCompat.cameraPose", "LevelRendererCaptureMixin.keepPose", "MixinTargetClientCompat.withCameraPose"), calls(wp));
        // the partial tick is the value of the method's first DeltaTracker call (row flag expr1): the handler modifies it there, no wrapper
        assertTrue(find(n, "keepTick$mcc1201head") == null, String.valueOf(st.repair.notes));
        assertEquals("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", pt.invisibleAnnotations.get(0).desc);
        assertTrue(String.valueOf(methods(pt.invisibleAnnotations.get(0)).get(0)).startsWith("renderLevel(Lnet/minecraft/client/DeltaTracker;"));
        assertTrue(String.valueOf(methods(inject).get(0)).startsWith("renderLevel(Lnet/minecraft/client/DeltaTracker;"), String.valueOf(methods(inject)));
    }

    /** The values an injector annotation holds, by key. */
    private static Object annotationValue(AnnotationNode a, String key) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode i : m.instructions) {
            if (i instanceof org.objectweb.asm.tree.MethodInsnNode mi) out.add(mi.owner.substring(mi.owner.lastIndexOf('/') + 1) + "." + mi.name);
        }
        return out;
    }

    @Test
    void aReplacedParameterGoesBackIntoTheOneThatCarriesIt() {
        // 1.16-1.20 passed the frame's partial tick as a float; 1.21.1 passes the DeltaTracker on (row flag rewrap0)
        ClassNode g = mixin("m/SlowMotionMixin", "net/minecraft/client/renderer/GameRenderer");
        MethodNode tick = handler(g, "slowTick", "(F)F");
        tick.instructions.clear();
        tick.instructions.add(new VarInsnNode(FLOAD, 1));
        tick.instructions.add(new InsnNode(FRETURN));
        injector(tick, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "render(FJZ)V", "HEAD", null);
        Mixin1201.Stats st = run(g);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertTrue(tick.invisibleAnnotations == null || tick.invisibleAnnotations.isEmpty(), "the @ModifyVariable left the handler");
        MethodNode w = find(g, "slowTick$mcc1201rewrap");
        assertTrue(w != null, "wrapper added: " + st.repair.notes);
        assertEquals("(Lnet/minecraft/client/DeltaTracker;)Lnet/minecraft/client/DeltaTracker;", w.desc);
        AnnotationNode mv = w.invisibleAnnotations.get(0);
        assertEquals("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", mv.desc);
        assertEquals(List.of("render(Lnet/minecraft/client/DeltaTracker;Z)V"), methods(mv));
        assertEquals(Boolean.TRUE, annotationValue(mv, "argsOnly"));
        assertEquals(0, annotationValue(mv, "ordinal"));
        assertEquals(List.of("MixinTargetCompat.partialTick", "SlowMotionMixin.slowTick", "MixinTargetClientCompat.withPartialTick"), calls(w));

        // a model's alpha (the fourth float) lives in the packed colour, the third int of the new method
        ClassNode m = mixin("m/FadeMixin", "net/minecraft/client/model/geom/ModelPart");
        MethodNode fade = handler(m, "fade", "(F)F");
        fade.instructions.clear();
        fade.instructions.add(new VarInsnNode(FLOAD, 1));
        fade.instructions.add(new InsnNode(FRETURN));
        AnnotationNode a = injector(fade, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
                "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V", "HEAD", null);
        a.values.addAll(List.of("ordinal", 3));
        st = run(m);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode wf = find(m, "fade$mcc1201rewrap");
        assertTrue(wf != null, "wrapper added: " + st.repair.notes);
        assertEquals("(I)I", wf.desc);
        AnnotationNode mf = wf.invisibleAnnotations.get(0);
        assertEquals(2, annotationValue(mf, "ordinal"));
        assertEquals(List.of("MixinTargetCompat.colorAlpha", "FadeMixin.fade", "MixinTargetCompat.withAlpha"), calls(wf));

        // Camera.getMaxZoom took the camera distance as a double until 1.20.4, a float since: a @ModifyVariable of it (a 1.16.5 mod's zoom limit)
        // modifies the float parameter
        ClassNode c = mixin("m/ZoomMixin", "net/minecraft/client/Camera");
        MethodNode zoom = handler(c, "zoom", "(D)D");
        zoom.instructions.clear();
        zoom.instructions.add(new VarInsnNode(DLOAD, 1));
        zoom.instructions.add(new InsnNode(DRETURN));
        injector(zoom, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "getMaxZoom(D)D", "HEAD", null);
        st = run(c);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode wz = find(c, "zoom$mcc1201rewrap");
        assertTrue(wz != null, "wrapper added: " + st.repair.notes);
        assertEquals("(F)F", wz.desc);
        assertEquals(List.of("getMaxZoom(F)F"), methods(wz.invisibleAnnotations.get(0)));
        assertEquals(List.of("MixinTargetCompat.floatToDouble", "ZoomMixin.zoom", "MixinTargetCompat.withDouble"), calls(wz));

        // 1.16-1.20 GrindstoneMenu.removeNonCurses(stack, damage, count): 1.21.1's stack holds both (row flags rewrap1, rewrap2)
        ClassNode gs = mixin("m/GrindMixin", "net/minecraft/world/inventory/GrindstoneMenu");
        MethodNode count = handler(gs, "moreCount", "(I)I");
        count.instructions.clear();
        count.instructions.add(new VarInsnNode(ILOAD, 1));
        count.instructions.add(new InsnNode(IRETURN));
        AnnotationNode ca = injector(count, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
                "removeNonCurses(Lnet/minecraft/world/item/ItemStack;II)Lnet/minecraft/world/item/ItemStack;", "HEAD", null);
        ca.values.addAll(List.of("ordinal", 1));
        st = run(gs);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode wc = find(gs, "moreCount$mcc1201rewrap");
        assertTrue(wc != null, "wrapper added: " + st.repair.notes);
        assertEquals("(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;", wc.desc);
        assertEquals(List.of("MixinTargetCompat.stackCount", "GrindMixin.moreCount", "MixinTargetCompat.withStackCount"), calls(wc));
    }

    @Test
    void aHandlerOfTheRecipeBooksFillingReadsRecipes() {
        // #728: setupCollections kept its descriptor since 1.19.4 and gets holders since 1.20.2; up to 1.19.3 it took no registries
        String iterable = "Ljava/lang/Iterable;", registries = "Lnet/minecraft/core/RegistryAccess;";
        for (String[] shape : new String[][] {{"setupCollections", iterable + registries}, {"setupCollections(" + iterable + registries + ")V", iterable + registries},
                {"setupCollections(" + iterable + ")V", iterable}}) {
            ClassNode n = mixin("m/BookMixin", "net/minecraft/client/ClientRecipeBook");
            injector(handler(n, "fill", "(" + shape[1] + CI + ")V"), INJECT, shape[0], "HEAD", null);
            Mixin1201.Stats st = run(n);
            assertEquals(0, st.repair.dropped, shape[0] + ": " + st.repair.notes);
            boolean converted = false;
            for (MethodNode m : n.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                converted |= in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.endsWith("/RecipeCollections1201") && mi.name.equals("recipesOf");
            }
            assertTrue(converted, shape[0] + " " + shape[1] + ": " + st.repair.notes);
        }
    }

    @Test
    void aReplacedHolderValueGoesBackIntoItsHolder() {
        // 1.20.1 passed the value, 1.21.1 passes its holder: a @ModifyVariable at the head of the value now replaces the holder (row flags rewrap<p>)
        record Case(String owner, String handlerDesc, String target, int ordinal, String wrapperDesc, String read, String back) {}
        String ench = "Lnet/minecraft/world/item/enchantment/Enchantment;";
        String recipe = "Lnet/minecraft/world/item/crafting/Recipe;";
        String holder = "Lnet/minecraft/core/Holder;";
        String recipeHolder = "Lnet/minecraft/world/item/crafting/RecipeHolder;";
        List<Case> cases = List.of(
                new Case("net/minecraft/world/item/ItemStack", "(" + ench + ")" + ench, "enchant(" + ench + "I)V", 0,
                        "(" + holder + ")" + holder, "MixinTargetCompat.enchantmentOf", "MixinTargetCompat.withEnchantment"),
                new Case("net/minecraft/client/player/LocalPlayer", "(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffect;",
                        "removeEffectNoUpdate(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;", 0,
                        "(" + holder + ")" + holder, "MixinTargetCompat.effectOf", "MixinTargetCompat.withEffect"),
                new Case("net/minecraft/stats/RecipeBook", "(" + recipe + ")" + recipe, "willHighlight(" + recipe + ")Z", 0,
                        "(" + recipeHolder + ")" + recipeHolder, "MixinTargetCompat.recipeOf", "MixinTargetCompat.withRecipe"),
                new Case("net/minecraft/world/item/enchantment/EnchantmentHelper", "(Ljava/util/Map;)Ljava/util/Map;",
                        "setEnchantments(Ljava/util/Map;Lnet/minecraft/world/item/ItemStack;)V", 0,
                        "(Lnet/minecraft/world/item/enchantment/ItemEnchantments;)Lnet/minecraft/world/item/enchantment/ItemEnchantments;",
                        "MixinTargetCompat.enchantmentMap", "MixinTargetCompat.withEnchantmentMap"));
        for (Case c : cases) {
            ClassNode n = mixin("m/SwapMixin", c.owner());
            MethodNode swap = handler(n, "swap", c.handlerDesc());
            swap.instructions.clear();
            swap.instructions.add(new VarInsnNode(ALOAD, 1));
            swap.instructions.add(new InsnNode(ARETURN));
            injector(swap, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", c.target(), "HEAD", null);
            Mixin1201.Stats st = run(n);
            assertEquals(0, st.repair.dropped, c.target() + ": " + st.repair.notes);
            MethodNode w = find(n, "swap$mcc1201rewrap");
            assertTrue(w != null, c.target() + ": wrapper added: " + st.repair.notes);
            assertEquals(c.wrapperDesc(), w.desc, c.target());
            assertEquals(List.of(c.read(), "SwapMixin.swap", c.back()), calls(w), c.target());
        }
    }

    @Test
    void aReplacedDestinationLevelIsSearchedAgainForTheEntity() {
        // Forge's changeDimension(ServerLevel[, ITeleporter]) -> changeDimension(DimensionTransition): a @ModifyVariable answering another level gets a
        // transition rebuilt for that level and the entity (row flag rewrapSelf0: the helper is handed the target instance too)
        String level = "Lnet/minecraft/server/level/ServerLevel;";
        String transition = "Lnet/minecraft/world/level/portal/DimensionTransition;";
        Map<String, String> targets = Map.of(
                "net/minecraft/world/entity/Entity", "changeDimension(" + level + ")Lnet/minecraft/world/entity/Entity;",
                "net/minecraft/server/level/ServerPlayer", "changeDimension(" + level
                        + "Llegacyconnector/v1_20_1/net/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;");
        // Forge's own method spelled out with remap = false keeps Forge's ITeleporter in the selector: the row is found through the stand-in
        List<Map.Entry<String, String>> all = new ArrayList<>(targets.entrySet());
        all.add(Map.entry("net/minecraft/server/level/ServerPlayer", "changeDimension(" + level
                + "Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;"));
        for (var t : all) {
            ClassNode n = mixin("m/ElsewhereMixin", t.getKey());
            MethodNode swap = handler(n, "elsewhere", "(" + level + ")" + level);
            swap.instructions.clear();
            swap.instructions.add(new VarInsnNode(ALOAD, 1));
            swap.instructions.add(new InsnNode(ARETURN));
            injector(swap, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", t.getValue(), "HEAD", null);
            Mixin1201.Stats st = run(n);
            assertEquals(0, st.repair.dropped, t.getKey() + ": " + st.repair.notes);
            MethodNode w = find(n, "elsewhere$mcc1201rewrap");
            assertTrue(w != null, t.getKey() + ": wrapper added: " + st.repair.notes);
            assertEquals("(" + transition + ")" + transition, w.desc, t.getKey());
            assertEquals(List.of("MixinTargetCompat.destinationLevel", "ElsewhereMixin.elsewhere", "MixinTargetCompat.withDestinationLevel"), calls(w), t.getKey());
            org.objectweb.asm.tree.MethodInsnNode back = null;
            for (org.objectweb.asm.tree.AbstractInsnNode i : w.instructions) if (i instanceof org.objectweb.asm.tree.MethodInsnNode mi) back = mi;
            assertEquals("(Ljava/lang/Object;" + transition + level + ")" + transition, back.desc, "the helper gets the entity first");
            assertEquals(ALOAD, w.instructions.getFirst().getOpcode());
            assertEquals(0, ((VarInsnNode) w.instructions.getFirst()).var, "this: the entity");
            org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
            n.accept(cw);
            java.io.StringWriter log = new java.io.StringWriter();
            org.objectweb.asm.util.CheckClassAdapter.verify(new org.objectweb.asm.ClassReader(cw.toByteArray()), getClass().getClassLoader(), false, new java.io.PrintWriter(log));
            assertEquals("", log.toString(), "the wrapper stays valid");
        }
        // a static handler has no entity to hand over: no wrapper
        ClassNode n = mixin("m/ElsewhereStaticMixin", "net/minecraft/world/entity/Entity");
        MethodNode swap = handler(n, "elsewhere", "(" + level + ")" + level);
        swap.access |= ACC_STATIC;
        swap.instructions.clear();
        swap.instructions.add(new VarInsnNode(ALOAD, 0));
        swap.instructions.add(new InsnNode(ARETURN));
        injector(swap, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", targets.get("net/minecraft/world/entity/Entity"), "HEAD", null);
        run(n);
        assertTrue(find(n, "elsewhere$mcc1201rewrap") == null);
    }

    @Test
    void aReplacedValueWithNothingToCarryItGoesToTheAnswerHelper() {
        // 1.16-1.20 dropCustomDeathLoot(source, looting, recentlyHit): 1.21.1 has no looting parameter (row flag answer1)
        ClassNode n = mixin("m/LuckyMixin", "net/minecraft/world/entity/Mob");
        MethodNode luck = handler(n, "moreLooting", "(I)I");
        luck.instructions.clear();
        luck.instructions.add(new VarInsnNode(ILOAD, 1));
        luck.instructions.add(new InsnNode(IRETURN));
        injector(luck, "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "dropCustomDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;IZ)V", "HEAD", null);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode w = find(n, "moreLooting$mcc1201head");
        assertTrue(w != null, "wrapper added: " + st.repair.notes);
        assertEquals(List.of("DeathLooting1201.read", "LuckyMixin.moreLooting", "DeathLooting1201.answer"), calls(w));
        assertEquals("Lorg/spongepowered/asm/mixin/injection/Inject;", w.invisibleAnnotations.get(0).desc);
        assertTrue(String.valueOf(st.repair.notes).contains("goes to DeathLooting1201.answer"), String.valueOf(st.repair.notes));
        org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        n.accept(cw);
        java.io.StringWriter log = new java.io.StringWriter();
        org.objectweb.asm.util.CheckClassAdapter.verify(new org.objectweb.asm.ClassReader(cw.toByteArray()), getClass().getClassLoader(), false, new java.io.PrintWriter(log));
        assertEquals("", log.toString(), "the wrapper stays valid");
    }
    /** A caller that reads the layout through {@code accessor} into a local and calls {@code owner.name desc} on it (an interface call when {@code itf}). */
    private static ClassNode layoutCaller(String accessor, String owner, String name, String desc, boolean itf) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "m/ScrollableBar";
        c.superName = "java/lang/Object";
        MethodNode use = new MethodNode(ACC_PUBLIC, "layout", "()V", null, null);
        use.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        use.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, accessor));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEINTERFACE, accessor, "yacl$getLayout", "()Lnet/minecraft/client/gui/layouts/GridLayout;", true));
        use.instructions.add(new VarInsnNode(Opcodes.ASTORE, 1));
        use.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        if (desc.startsWith("(I)")) {   // YACL's setX(getX() + offset): the layout waits on the stack under the arithmetic
            use.instructions.add(new InsnNode(Opcodes.ICONST_1));
            use.instructions.add(new InsnNode(Opcodes.ICONST_2));
            use.instructions.add(new InsnNode(Opcodes.IADD));
        }
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, owner, name, desc, itf));
        if (!desc.endsWith(")V")) use.instructions.add(new InsnNode(Opcodes.POP));
        use.instructions.add(new InsnNode(Opcodes.RETURN));
        use.maxStack = 3;
        use.maxLocals = 2;
        c.methods.add(use);
        return c;
    }

    private static ClassNode layoutAccessor() {
        ClassNode n = mixin("m/TabNavigationBarAccessor", "net/minecraft/client/gui/components/tabs/TabNavigationBar");
        n.access |= Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        MethodNode get = new MethodNode(ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "yacl$getLayout", "()Lnet/minecraft/client/gui/layouts/GridLayout;", null, null);
        AnnotationNode acc = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        acc.values = new ArrayList<>(List.of("value", "layout"));
        get.visibleAnnotations = new ArrayList<>(List.of(acc));
        n.methods.add(get);
        return n;
    }

    @Test
    void aGetterOfAFieldRetypedToASiblingIsReSignedWhenItsCallersUseOnlyWhatBothTypesAre() {
        // YACL: @Accessor("layout") GridLayout yacl$getLayout(); 1.21.1's TabNavigationBar.layout is a LinearLayout; the caller only arranges it (Layout)
        String bar = "net/minecraft/client/gui/components/tabs/TabNavigationBar";
        ClassNode n = layoutAccessor();
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(layoutCaller(n.name, "net/minecraft/client/gui/layouts/Layout", "arrangeElements", "()V", true));
        List<String> done = Mixin1201.resignCompatibleAccessors(n, List.of(bar), h, new Mixin1201.Stats());
        assertEquals(1, done.size(), done.toString());
        assertEquals("()Lnet/minecraft/client/gui/layouts/LinearLayout;", n.methods.get(0).desc);
        ClassNode setX = layoutAccessor();   // the value under other operands (an addition) is not taken by them
        Mc1201Hierarchy h3 = new Mc1201Hierarchy().add(layoutCaller(setX.name, "net/minecraft/client/gui/layouts/LayoutElement", "setX", "(I)V", true));
        assertEquals(1, Mixin1201.resignCompatibleAccessors(setX, List.of(bar), h3, new Mixin1201.Stats()).size());
        // the twin: a caller that uses a GridLayout-only member keeps the accessor as it was (it is then removed as before)
        ClassNode twin = layoutAccessor();
        Mc1201Hierarchy h2 = new Mc1201Hierarchy().add(layoutCaller(twin.name, "net/minecraft/client/gui/layouts/GridLayout", "rowSpacing",
                "(I)Lnet/minecraft/client/gui/layouts/GridLayout;", false));
        assertEquals(List.of(), Mixin1201.resignCompatibleAccessors(twin, List.of(bar), h2, new Mixin1201.Stats()));
        assertEquals("()Lnet/minecraft/client/gui/layouts/GridLayout;", twin.methods.get(0).desc);
    }

    @Test
    void aDetachedCapabilityProviderMixinGetsTheProvidersConstantAnswers() {
        // IPN: a mixin into ItemStack that extends Forge's CapabilityProvider and returns this.serializeCaps() (no capabilities are kept on stacks: null)
        String provider = "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityProvider";
        ClassNode n = mixin("m/MixinCapabilitiesProvider", "net/minecraft/world/item/ItemStack");
        n.superName = provider;
        MethodNode read = new MethodNode(ACC_PUBLIC, "IPN$serializeCaps", "()Lnet/minecraft/nbt/CompoundTag;", null, null);
        read.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        read.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, "serializeCaps", "()Lnet/minecraft/nbt/CompoundTag;", false));
        read.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(read);
        MethodNode caps = new MethodNode(ACC_PUBLIC, "caps", "()Ljava/lang/Object;", null, null);   // the twin: a member with state stays a call
        caps.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        caps.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL, n.name, "getCapabilities",
                "()Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityDispatcher;", false));
        caps.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(caps);
        assertEquals(1, Mixin1201.detachCapabilityProviderSuper(n));
        assertEquals("java/lang/Object", n.superName);
        assertEquals(List.of(Opcodes.ALOAD, Opcodes.POP, Opcodes.ACONST_NULL, Opcodes.ARETURN), java.util.Arrays.stream(read.instructions.toArray()).map(in -> in.getOpcode()).toList());
        assertTrue(java.util.Arrays.stream(caps.instructions.toArray()).anyMatch(in -> in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("getCapabilities")));
    }
}
