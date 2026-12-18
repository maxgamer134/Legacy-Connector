package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.transform.mixin1201.ParamAlignment;
import org.kylepitcock.legacyconnector.loader.transform.mixin1201.Refmaps;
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
        // name, ordinal, no sprite, width (slot 4), height (slot 5)
        assertEquals(List.of("load 0", "load 1", "null", "load 4", "load 5", "<init>(Ljava/lang/String;ILnet/minecraft/resources/ResourceLocation;II)V"), code);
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
        assertTrue(org.kylepitcock.legacyconnector.loader.transform.mixin1201.HandlerResigner.resign(h, List.of(new ParamAlignment.Insert(1, "D"))));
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
        assertFalse(org.kylepitcock.legacyconnector.loader.transform.mixin1201.HandlerResigner.canResign(h, List.of(new ParamAlignment.Insert(0, PLAYER))));
        assertTrue(org.kylepitcock.legacyconnector.loader.transform.mixin1201.HandlerResigner.canResign(h, List.of(new ParamAlignment.Insert(0, CONTEXT))));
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
        // FrogAi.getTemptations() returned an Ingredient in 1.20.1 and returns a Predicate in 1.21.1: the handler would set a value of the wrong type
        ClassNode n = mixin("m/FrogMixin", "net/minecraft/world/entity/animal/frog/FrogAi");
        MethodNode h = handler(n, "onTempt", "(" + CIR + ")V");
        injector(h, INJECT, "getTemptations()Lnet/minecraft/world/item/crafting/Ingredient;", "RETURN", null);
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
    void aHeadCaptureOfARemovedParameterBecomesAnInjectWithTheRebuiltValue() {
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
        MethodNode wp = find(n, "keepPose$mcc1201head");
        MethodNode wt = find(n, "keepTick$mcc1201head");
        assertTrue(wp != null && wt != null, "wrappers added: " + st.repair.notes);
        assertEquals("(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;" + CI + ")V", wt.desc);
        AnnotationNode inject = wt.invisibleAnnotations.get(0);
        assertEquals("Lorg/spongepowered/asm/mixin/injection/Inject;", inject.desc);
        assertTrue(String.valueOf(methods(inject).get(0)).startsWith("renderLevel(Lnet/minecraft/client/DeltaTracker;"), String.valueOf(methods(inject)));
    }
}
