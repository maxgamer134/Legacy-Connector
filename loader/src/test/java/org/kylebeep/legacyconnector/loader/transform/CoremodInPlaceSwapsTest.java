package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A synthetic Player-API-style coremod change: {@code onUpdate()V} and {@code getEyeHeight()F} replaced by calls into the coremod's API, their original
 * bodies moved into added {@code localOnUpdate()V} / {@code localGetEyeHeight()F}, plus a {@code superOnUpdate()V} and an added interface.
 */
class CoremodInPlaceSwapsTest {
    private static final String PLAYER = "net/minecraft/client/entity/EntityPlayerSP";
    private static final String API = "api/player/client/ClientPlayerAPI";
    private static final String TICK = "func_70071_h_";
    private static final String EYE = "func_70047_e";

    private static MethodNode original(String name) {
        if (name.equals(TICK)) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, TICK, "()V", null, null);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, "net/minecraft/entity/player/EntityPlayer", TICK, "()V", false);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, PLAYER, "field_71159_c", "Lnet/minecraft/client/Minecraft;");
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(1, 1);
            return m;
        }
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, EYE, "()F", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, PLAYER, "field_70131_O", "F");
        m.visitLdcInsn(0.12F);
        m.visitInsn(Opcodes.FSUB);
        m.visitInsn(Opcodes.FRETURN);
        m.visitMaxs(2, 1);
        return m;
    }

    private static ClassNode before() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V1_6;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = PLAYER;
        c.superName = "net/minecraft/entity/player/EntityPlayer";
        c.methods.add(original(TICK));
        c.methods.add(original(EYE));
        return c;
    }

    private static MethodNode dispatch(String name, String desc, String apiName) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, API, apiName, "(Lapi/player/client/IClientPlayerAPI;)" + desc.substring(2), false);
        m.visitInsn(desc.endsWith("V") ? Opcodes.RETURN : Opcodes.FRETURN);
        m.visitMaxs(1, 1);
        return m;
    }

    private static MethodNode renamed(MethodNode m, String name) {
        MethodNode copy = new MethodNode(m.access, name, m.desc, null, null);
        m.accept(copy);
        copy.name = name;
        return copy;
    }

    private static ClassNode after() {
        ClassNode c = before();
        c.interfaces.add("api/player/client/IClientPlayerAPI");
        c.methods.clear();
        c.methods.add(dispatch(TICK, "()V", "onUpdate"));
        c.methods.add(dispatch(EYE, "()F", "getEyeHeight"));
        c.methods.add(renamed(original(TICK), "localOnUpdate"));
        c.methods.add(renamed(original(EYE), "localGetEyeHeight"));
        MethodNode sup = new MethodNode(Opcodes.ACC_PUBLIC, "superOnUpdate", "()V", null, null);
        sup.visitVarInsn(Opcodes.ALOAD, 0);
        sup.visitMethodInsn(Opcodes.INVOKESPECIAL, "net/minecraft/entity/player/EntityPlayer", TICK, "()V", false);
        sup.visitInsn(Opcodes.RETURN);
        sup.visitMaxs(1, 1);
        c.methods.add(sup);
        return c;
    }

    private static MethodNode method(ClassNode c, String name) {
        for (MethodNode m : c.methods) if (m.name.equals(name)) return m;
        return null;
    }

    private static boolean calls(MethodNode m, String owner, String name) {
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(name)) return true;
        }
        return false;
    }

    @Test
    void replacedMethodsWithMovedOriginalsAreFound() {
        List<String> leftAlone = new ArrayList<>();
        List<CoremodInPlaceSwaps.Swap> swaps = CoremodInPlaceSwaps.find(before(), after(), n -> true, leftAlone);
        assertEquals(List.of(new CoremodInPlaceSwaps.Swap(TICK + "()V", "localOnUpdate()V"), new CoremodInPlaceSwaps.Swap(EYE + "()F", "localGetEyeHeight()F")), swaps);
        assertTrue(leftAlone.isEmpty());
    }

    @Test
    void anInsertionIsAHookNotASwap() {
        ClassNode after = before();
        MethodNode tick = method(after, TICK);
        MethodInsnNode hook = new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Hooks", "onTick", "()V", false);
        tick.instructions.insert(hook);
        assertTrue(CoremodInPlaceSwaps.find(before(), after, n -> true, new ArrayList<>()).isEmpty());
    }

    @Test
    void failsClosedWhenTheShimDoesNotDeclareTheMethodOrTheOriginalChanged() {
        List<String> leftAlone = new ArrayList<>();
        // the shim declares onUpdate only: the eye height stays as it is and is named
        List<CoremodInPlaceSwaps.Swap> swaps = CoremodInPlaceSwaps.find(before(), after(), (TICK + "()V")::equals, leftAlone);
        assertEquals(1, swaps.size());
        assertEquals(List.of(EYE + "()F (the shim class neither declares nor inherits it)"), leftAlone);
        // a moved original that is not the original body (and a new body that keeps the old calls) is no swap
        ClassNode after = after();
        method(after, "localOnUpdate").instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Hooks", "x", "()V", false));
        MethodNode tick = method(after, TICK);
        tick.instructions.insert(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/entity/player/EntityPlayer", TICK, "()V", false));
        tick.instructions.insert(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        for (CoremodInPlaceSwaps.Swap s : CoremodInPlaceSwaps.find(before(), after, n -> true, new ArrayList<>())) assertFalse(s.method().startsWith(TICK));
    }

    @Test
    void theMixinInjectsTheDispatchAndRoutesTheMovedOriginalToTheShim() throws Exception {
        Set<String> done = new HashSet<>();
        ClassNode mixin = CoremodAdditionMixins.mixin(before(), after(), "mcc_coremod/j1/", Set.of("api/player/client/IClientPlayerAPI"), done, false, true,
                n -> n.startsWith(TICK) || n.startsWith(EYE), m -> m.equals(TICK + "()V") ? "onUpdate()V" : "getEyeHeight()F", "api.player.forge.PlayerAPITransformer");
        assertNotNull(mixin);
        assertEquals(List.of("api/player/client/IClientPlayerAPI"), mixin.interfaces);
        // the replaced methods themselves are never copied (Mixin would take them as overwrites of the shim's bodies)
        assertNull(method(mixin, TICK));
        assertNull(method(mixin, EYE));
        // the transformer's bodies, callable from the injections
        assertTrue(calls(method(mixin, "mcc$api$onUpdate"), API, "onUpdate"));
        assertTrue(calls(method(mixin, "mcc$api$getEyeHeight"), API, "getEyeHeight"));
        // HEAD injections into the shim methods, by their translated names, cancellable, not remapped, never required
        MethodNode handler = method(mixin, "mcc$swap$getEyeHeight");
        assertEquals("(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", handler.desc);
        AnnotationNode inject = handler.visibleAnnotations.get(0);
        assertEquals("Lorg/spongepowered/asm/mixin/injection/Inject;", inject.desc);
        assertEquals(List.of("getEyeHeight()F"), inject.values.get(inject.values.indexOf("method") + 1));
        assertEquals(Boolean.TRUE, inject.values.get(inject.values.indexOf("cancellable") + 1));
        assertEquals(Boolean.FALSE, inject.values.get(inject.values.indexOf("remap") + 1));
        assertTrue(calls(handler, CoremodInPlaceSwaps.GUARD, "consume"));
        assertTrue(calls(handler, "java/lang/Float", "valueOf"));
        assertTrue(calls(method(mixin, "mcc$swap$onUpdate"), "org/spongepowered/asm/mixin/injection/callback/CallbackInfo", "cancel"));
        // the moved originals arm the guard and call the (shim) method, never the vanilla body
        MethodNode local = method(mixin, "localGetEyeHeight");
        assertTrue(calls(local, CoremodInPlaceSwaps.GUARD, "arm"));
        assertTrue(calls(local, PLAYER, EYE));
        for (AbstractInsnNode insn : local.instructions) assertFalse(insn instanceof org.objectweb.asm.tree.FieldInsnNode, "vanilla body left in the moved original");
        // the added super call is an ordinary added method
        assertNotNull(method(mixin, "superOnUpdate"));
        // a second pass over the same class adds nothing twice
        assertNull(CoremodAdditionMixins.mixin(before(), after(), "mcc_coremod/j1/", Set.of("api/player/client/IClientPlayerAPI"), done, false, true,
                n -> n.startsWith(TICK) || n.startsWith(EYE), m -> m, "t"));
        // the generated class is well formed: written with frames and defined in a fresh loader
        ClassNode copy = new ClassNode();
        mixin.accept(copy);
        copy.version = Opcodes.V17;
        copy.invisibleAnnotations = null;
        for (MethodNode m : copy.methods) m.visibleAnnotations = null;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        copy.accept(writer);
        org.objectweb.asm.util.CheckClassAdapter.verify(new org.objectweb.asm.ClassReader(writer.toByteArray()), false, new java.io.PrintWriter(java.io.Writer.nullWriter()));
    }

    @Test
    void aMethodTheShimInheritsBecomesAnOverrideWhoseMovedOriginalCallsSuper() throws Exception {
        // the shim class declares neither method; a shim superclass has the eye height (the vanilla class overrode it)
        List<CoremodInPlaceSwaps.Swap> swaps = CoremodInPlaceSwaps.find(before(), after(), n -> false, m -> m.equals(EYE + "()F"), new ArrayList<>());
        assertEquals(List.of(new CoremodInPlaceSwaps.Swap(EYE + "()F", "localGetEyeHeight()F", true)), swaps);
        ClassNode mixin = CoremodAdditionMixins.mixin(before(), after(), "mcc_coremod/j1/", Set.of("api/player/client/IClientPlayerAPI"), new HashSet<>(), false, true,
                n -> false, m -> m, "api.player.forge.PlayerAPITransformer", m -> m.equals(EYE + "()F"));
        assertNotNull(mixin);
        // the transformer's body is the class's override; no injection, no guard
        assertTrue(calls(method(mixin, EYE), API, "getEyeHeight"));
        assertNull(method(mixin, "mcc$swap$getEyeHeight"));
        // the moved original is the superclass's method, never the vanilla body
        MethodNode local = method(mixin, "localGetEyeHeight");
        assertFalse(calls(local, CoremodInPlaceSwaps.GUARD, "arm"));
        boolean superCall = false;
        for (AbstractInsnNode insn : local.instructions) {
            if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals("net/minecraft/entity/player/EntityPlayer") && call.name.equals(EYE)) superCall = true;
            assertFalse(insn instanceof org.objectweb.asm.tree.FieldInsnNode, "vanilla body left in the moved original");
        }
        assertTrue(superCall);
        // the onUpdate replacement, neither declared nor inherited, stays out: no override, its moved original copied as it is
        assertNull(method(mixin, TICK));
    }

    private static final String RAY = "func_174822_a";
    private static final String RAY_DESC = "(DF)Ljava/lang/Object;";

    private static MethodNode passes(String name, int opcode, String owner) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, name, RAY_DESC, null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.DLOAD, 1);
        m.visitVarInsn(Opcodes.FLOAD, 3);
        m.visitMethodInsn(opcode, owner, RAY, RAY_DESC, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(4, 4);
        return m;
    }

    /** Player API's way with a method the Minecraft class only inherits: an added override, and real-, super- and localX beside it. */
    private static ClassNode withAddedOverride() {
        ClassNode c = before();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, RAY, RAY_DESC, null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.DLOAD, 1);
        m.visitVarInsn(Opcodes.FLOAD, 3);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, API, "rayTrace", "(Lapi/player/client/IClientPlayerAPI;DF)Ljava/lang/Object;", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(4, 4);
        c.methods.add(m);
        c.methods.add(passes("realRayTrace", Opcodes.INVOKEVIRTUAL, PLAYER));
        c.methods.add(passes("superRayTrace", Opcodes.INVOKESPECIAL, "net/minecraft/entity/player/EntityPlayer"));
        c.methods.add(passes("localRayTrace", Opcodes.INVOKESPECIAL, "net/minecraft/entity/player/EntityPlayer"));
        return c;
    }

    @Test
    void anAddedOverrideOfAMethodTheShimHasItselfIsSwappedInPlace() {
        var swaps = CoremodInPlaceSwaps.find(before(), withAddedOverride(), (RAY + RAY_DESC)::equals, new ArrayList<>());
        assertEquals(List.of(new CoremodInPlaceSwaps.Swap(RAY + RAY_DESC, "superRayTrace" + RAY_DESC)), swaps);
        ClassNode mixin = CoremodAdditionMixins.mixin(before(), withAddedOverride(), "mcc_coremod/j1/", Set.of(), new HashSet<>(), true, true,
                (RAY + RAY_DESC)::equals, m -> "rayTrace" + RAY_DESC, "api.player.forge.PlayerAPITransformer");
        assertNotNull(mixin);
        assertNull(method(mixin, RAY), "would overwrite the shim's own body");
        assertTrue(calls(method(mixin, "mcc$api$rayTrace"), API, "rayTrace"));
        assertTrue(calls(method(mixin, "mcc$swap$rayTrace"), CoremodInPlaceSwaps.GUARD, "consume"));
        for (String original : List.of("superRayTrace", "localRayTrace")) {
            assertTrue(calls(method(mixin, original), CoremodInPlaceSwaps.GUARD, "arm"), original + " runs the shim's body");
            assertTrue(calls(method(mixin, original), PLAYER, RAY), original);
        }
        assertFalse(calls(method(mixin, "realRayTrace"), CoremodInPlaceSwaps.GUARD, "arm"), "asks the whole method, the API included");
    }

    @Test
    void anAddedOverrideStaysAnOverrideWhereTheShimHasNoneAndIsLeftAloneWithoutItsOriginal() {
        // the shim class has no body of its own: added as before, its super calls reach the shim's superclass
        ClassNode mixin = CoremodAdditionMixins.mixin(before(), withAddedOverride(), "mcc_coremod/j1/", Set.of(), new HashSet<>(), true, true, m -> false, m -> m, "t");
        assertTrue(calls(method(mixin, RAY), API, "rayTrace"));
        assertFalse(calls(method(mixin, "localRayTrace"), CoremodInPlaceSwaps.GUARD, "arm"));
        // a transformer that adds the override alone: its hook has a place of the run time's (CoremodHookDiscovery.inherited), so nothing is swapped
        ClassNode alone = withAddedOverride();
        alone.methods.removeIf(m -> m.name.equals("superRayTrace") || m.name.equals("localRayTrace"));
        assertTrue(CoremodInPlaceSwaps.find(before(), alone, m -> true, new ArrayList<>()).isEmpty());
    }

    /** The shim's {@code dropItem(boolean)} is no reason to leave out an override of {@code dropItem(ItemStack, boolean, boolean)}. */
    @Test
    void anotherOverloadOfTheShimIsAnotherMethod() {
        var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo("legacyconnector/v1_12_2/" + PLAYER, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        info.methods.put("dropItem(Z)Ljava/lang/Object;", Opcodes.ACC_PUBLIC);
        var index = new org.kylebeep.legacyconnector.loader.shim.ShimIndex(java.util.Map.of(info.name, info));
        var declares = CoremodInPlaceSwaps.declares(index, org.kylebeep.legacyconnector.loader.LegacyVersion.V1_12_2, PLAYER);
        assertTrue(declares.test("func_71040_bB(Z)Lnet/minecraft/entity/item/EntityItem;"));
        assertFalse(declares.test("func_146097_a(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/item/EntityItem;"));
    }

    @Test
    void sitesTakenByASwapAreKeyedApart() {
        CoremodHookScan.Change change = new CoremodHookScan.Change("t", PLAYER, false, before(), after());
        List<CoremodHookDiscovery.Hook> hooks = List.of(
                new CoremodHookDiscovery.Hook(PLAYER + "." + TICK + "()V#0", API, "onUpdate", "(Lapi/player/client/IClientPlayerAPI;)V", List.of(), List.of()),
                new CoremodHookDiscovery.Hook(PLAYER + ".func_70636_d()V#0", "mod/Hooks", "x", "()V", List.of(), List.of()));
        // without a shim index nothing is dropped
        CoremodInPlaceSwaps.useShim(null);
        assertEquals(hooks, CoremodInPlaceSwaps.markSwapped(hooks, List.of(change), "1.7.10"));
        org.kylebeep.legacyconnector.loader.shim.ClassInfo info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(
                "legacyconnector/v1_7_10/" + PLAYER, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        info.methods.put("onUpdate()V", Opcodes.ACC_PUBLIC);
        try {
            CoremodInPlaceSwaps.useShim(new org.kylebeep.legacyconnector.loader.shim.ShimIndex(java.util.Map.of(info.name, info)));
            List<CoremodHookDiscovery.Hook> left = CoremodInPlaceSwaps.markSwapped(hooks, List.of(change), "1.7.10");
            assertEquals(2, left.size());
            // the swapped site's hook stays listed under its own key, which the places keyed by the site do not ask for
            assertEquals(CoremodInPlaceSwaps.SWAPPED + PLAYER + "." + TICK + "()V#0", left.get(0).site());
            assertEquals(API, left.get(0).owner());
            assertEquals(hooks.get(1), left.get(1));
        } finally {
            CoremodInPlaceSwaps.useShim(null);
        }
    }

    @Test
    void preSevenCoremodsSwapTheHostShimsClasses() {
        // a 1.6.4 coremod (Player API 1.6.4) changes the classes its mods run on: the 1.7.10 shim's, which the 1.6.4 shim prefix does not hold
        CoremodHookScan.Change change = new CoremodHookScan.Change("t", PLAYER, false, before(), after());
        List<CoremodHookDiscovery.Hook> hooks = List.of(
                new CoremodHookDiscovery.Hook(PLAYER + "." + TICK + "()V#0", API, "onUpdate", "(Lapi/player/client/IClientPlayerAPI;)V", List.of(), List.of()));
        org.kylebeep.legacyconnector.loader.shim.ClassInfo info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(
                "legacyconnector/v1_7_10/" + PLAYER, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        info.methods.put("onUpdate()V", Opcodes.ACC_PUBLIC);
        var index = new org.kylebeep.legacyconnector.loader.shim.ShimIndex(java.util.Map.of(info.name, info));
        assertEquals("legacyconnector/v1_7_10/" + PLAYER,
                CoremodInPlaceSwaps.shimClass(index, org.kylebeep.legacyconnector.loader.LegacyVersion.V1_6_4, PLAYER));
        try {
            CoremodInPlaceSwaps.useShim(index);
            List<CoremodHookDiscovery.Hook> left = CoremodInPlaceSwaps.markSwapped(hooks, List.of(change), "1.6.4");
            assertEquals(CoremodInPlaceSwaps.SWAPPED + PLAYER + "." + TICK + "()V#0", left.get(0).site());
        } finally {
            CoremodInPlaceSwaps.useShim(null);
        }
    }
}
