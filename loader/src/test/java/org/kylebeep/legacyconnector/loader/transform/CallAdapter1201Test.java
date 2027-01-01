package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A call (or field access) written against a library's or Minecraft's 1.20.1 signature is reconnected to the member of the same name that took its place
 * in 1.21.1, with its arguments and result converted, instead of getting a stand-in. The end-to-end cases run the rewritten code.
 */
class CallAdapter1201Test implements Opcodes {
    private static final String LAZY = CallAdapter1201.LAZY;

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    /** A lookup over a fixed table: owner -> candidate descriptors (static ones start with '!'), and subtype pairs. */
    private static CallAdapter1201.Lookup lookup(Map<String, List<String>> methods, Set<String> subtypes) {
        return new CallAdapter1201.Lookup() {
            @Override
            public Collection<String> candidates(String owner, String name) {
                return methods.getOrDefault(owner + "." + name, List.of());
            }

            @Override
            public boolean assignable(String from, String to) {
                return from.equals(to) || subtypes.contains(from + ">" + to);
            }
        };
    }

    private static MethodInsnNode call(int op, String owner, String name, String desc) {
        return new MethodInsnNode(op, owner, name, desc, false);
    }

    @Test
    void aResultThatBecameTheValueItselfIsWrappedInTheLazyOptionalTheModExpects() {
        var l = lookup(Map.of("lib/Caps.getMana", List.of("!(Lnet/minecraft/world/entity/LivingEntity;)Llib/IMana;")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKESTATIC, "lib/Caps", "getMana", "(Lnet/minecraft/world/entity/LivingEntity;)L" + LAZY + ";"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.WRAP_LAZY, p.ret());
    }

    @Test
    void theTagOfAProcessorRuleBecomesTheChangeThatAddsIt() {
        String rule = "net/minecraft/world/level/levelgen/structure/templatesystem/ProcessorRule", state = "Lnet/minecraft/world/level/block/state/BlockState;";
        String modifier = "net/minecraft/world/level/levelgen/structure/templatesystem/rule/blockentity/RuleBlockEntityModifier";
        String now = "(" + state + "L" + modifier + ";)V";
        var l = lookup(Map.of(rule + ".<init>", List.of(now)), Set.of());
        // a subclass's super(...) call: only the argument can be converted
        MethodInsnNode call = call(INVOKESPECIAL, rule, "<init>", "(" + state + "Ljava/util/Optional;)V");
        var p = CallAdapter1201.plan(call, l);
        assertNotNull(p);
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        m.instructions.add(call);
        CallAdapter1201.apply(m, call, p);
        assertEquals(now, call.desc);
        boolean helper = false;
        for (var i : m.instructions) {
            helper |= i instanceof MethodInsnNode c && c.name.equals("tagModifier");
            if (i.getOpcode() == CHECKCAST) throw new AssertionError("the tag is cast to the change");
        }
        assertEquals(true, helper);
    }

    @Test
    void aFieldThatBecameAHolderIsReadThroughItsGet() {
        var l = lookup(Map.of(), Set.of("net/neoforged/neoforge/registries/DeferredHolder>java/util/function/Supplier"));
        assertEquals(CallAdapter1201.Conv.UNWRAP_SUPPLIER, CallAdapter1201.fieldConv(org.objectweb.asm.Type.getType("Lnet/minecraft/advancements/critereon/PlayerTrigger;"),
                org.objectweb.asm.Type.getType("Lnet/neoforged/neoforge/registries/DeferredHolder;"), true, l));
        assertNull(CallAdapter1201.fieldConv(org.objectweb.asm.Type.getType("Lnet/minecraft/advancements/critereon/PlayerTrigger;"),
                org.objectweb.asm.Type.getType("Lnet/neoforged/neoforge/registries/DeferredHolder;"), false, l), "a write cannot put a value into a holder");
    }

    @Test
    void theRegistryProviderIsPassedWhereItWasAdded() {
        var l = lookup(Map.of("lib/Ritual.write", List.of("(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/HolderLookup$Provider;)V")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKEVIRTUAL, "lib/Ritual", "write", "(Lnet/minecraft/nbt/CompoundTag;)V"), l);
        assertNotNull(p);
        assertEquals(List.of(new CallAdapter1201.Arg(0, CallAdapter1201.Conv.SAME), new CallAdapter1201.Arg(-1, CallAdapter1201.Conv.PROVIDER)), p.args());
    }

    @Test
    void aBuilderThatNoLongerAnswersItselfKeepsTheReceiverAsResult() {
        var l = lookup(Map.of("lib/Spell.add", List.of("(Llib/Part;)V")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKEVIRTUAL, "lib/Spell", "add", "(Llib/Part;)Llib/Spell;"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.FLUENT, p.ret());
    }

    @Test
    void oneDroppedParameterIsLeftOutOnlyWhenNoOtherCanGo() {
        var l = lookup(Map.of("lib/Recipe.<init>", List.of("(Ljava/util/List;Llib/Ingredient;)V")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKESPECIAL, "lib/Recipe", "<init>", "(Lnet/minecraft/resources/ResourceLocation;Ljava/util/List;Llib/Ingredient;)V"), l);
        assertNotNull(p);
        assertEquals(List.of(new CallAdapter1201.Arg(1, CallAdapter1201.Conv.SAME), new CallAdapter1201.Arg(2, CallAdapter1201.Conv.SAME)), p.args());
        // two parameters of the same type: which one went cannot be told
        var same = lookup(Map.of("lib/Pair.of", List.of("!(Llib/A;)V")), Set.of());
        assertNull(CallAdapter1201.plan(call(INVOKESTATIC, "lib/Pair", "of", "(Llib/A;Llib/A;)V"), same));
        // no other type is left out, however clear it is which one has no place
        var hoe = lookup(Map.of("lib/Hoe.<init>", List.of("(Llib/Tier;)V")), Set.of());
        assertNull(CallAdapter1201.plan(call(INVOKESPECIAL, "lib/Hoe", "<init>", "(Llib/Tier;F)V"), hoe));
        // a target taking nothing would drop everything the call said
        var none = lookup(Map.of("lib/Tree.<init>", List.of("()V")), Set.of());
        assertNull(CallAdapter1201.plan(call(INVOKESPECIAL, "lib/Tree", "<init>", "(Lnet/minecraft/resources/ResourceKey;)V"), none));
    }

    @Test
    void twoEquallyGoodTargetsAreNotGuessed() {
        var l = lookup(Map.of("lib/Net.send", List.of("!(Ljava/lang/Object;J)V", "!(Ljava/lang/Object;F)V")), Set.of());
        assertNull(CallAdapter1201.plan(call(INVOKESTATIC, "lib/Net", "send", "(Ljava/lang/Object;I)V"), l));
    }

    @Test
    void staticAndInstanceMethodsAreNeverMixed() {
        var l = lookup(Map.of("lib/Util.get", List.of("(Llib/A;)Llib/B;")), Set.of());
        assertNull(CallAdapter1201.plan(call(INVOKESTATIC, "lib/Util", "get", "(Llib/A;)Ljava/util/Optional;"), l));
    }

    // ---- end to end: translated code runs -------------------------------------------------------------------------------------------

    private static byte[] nativeApi() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        cw.visit(V17, ACC_PUBLIC, "lib/Api", null, "java/lang/Object", null);
        cw.visitField(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "NAME", "Ljava/lang/String;", null, "native").visitEnd();
        // 1.20.1 answered Optional<Integer>; 1.21.1 answers the Integer
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "mana", "(Ljava/lang/String;)Ljava/lang/Integer;", null, null);
        mv.visitCode();
        mv.visitVarInsn(ALOAD, 0);
        mv.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "length", "()I", false);
        mv.visitMethodInsn(INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false);
        mv.visitInsn(ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        // 1.20.1 took an int; 1.21.1 takes a long
        mv = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "twice", "(J)J", null, null);
        mv.visitCode();
        mv.visitVarInsn(LLOAD, 0);
        mv.visitLdcInsn(2L);
        mv.visitInsn(LMUL);
        mv.visitInsn(LRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        // a private method of the same name is never a target
        mv = cw.visitMethod(ACC_PRIVATE | ACC_STATIC, "twice", "(D)J", null, null);
        mv.visitCode();
        mv.visitLdcInsn(-1L);
        mv.visitInsn(LRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static Path nativeJar(Path dir, byte[] api) throws IOException {
        Path jar = dir.resolve("native-lib.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry("lib/Api.class"));
            z.write(api);
            z.closeEntry();
        }
        return jar;
    }

    /** {@code static Object run(String s)}: mana(s).get() + "/" + twice(21) + "/" + NAME, written against the old signatures. */
    private static ClassNode addon() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "addon/User";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "lib/Api", "mana", "(Ljava/lang/String;)Ljava/util/Optional;", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/util/Optional", "get", "()Ljava/lang/Object;", false));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "java/lang/String", "valueOf", "(Ljava/lang/Object;)Ljava/lang/String;", false));
        m.instructions.add(new LdcInsnNode(21));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "lib/Api", "twice", "(I)J", false));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "java/lang/String", "valueOf", "(J)Ljava/lang/String;", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false));
        m.instructions.add(new FieldInsnNode(GETSTATIC, "lib/Api", "NAME", "Ljava/lang/Object;"));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "java/lang/String", "valueOf", "(Ljava/lang/Object;)Ljava/lang/String;", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 4;
        m.maxLocals = 1;
        n.methods.add(m);
        return n;
    }

    @Test
    void reconnectedCallsAndFieldsRunAgainstTheNativeBuild(@TempDir Path dir) throws Exception {
        byte[] api = nativeApi();
        NativeClasses1201.setJars(List.of(nativeJar(dir, api)));
        ClassNode c = addon();
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        SoftLink1201 s = new SoftLink1201(List.of(c), h);
        assertTrue(s.apply(c) > 0);
        assertTrue(s.stats.missingMethods.isEmpty(), "nothing stood in for: " + s.stats.missingMethods);
        assertTrue(s.stats.missingFields.isEmpty(), "nothing stood in for: " + s.stats.missingFields);
        assertEquals(3, s.stats.adapted.size(), String.valueOf(s.stats.adapted));

        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(cw);
        Map<String, byte[]> classes = new HashMap<>(Map.of("lib.Api", api, "addon.User", cw.toByteArray()));
        ClassLoader loader = new ClassLoader(CallAdapter1201Test.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = classes.get(name);
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        Method run = loader.loadClass("addon.User").getMethod("run", String.class);
        // mana("abcd") = 4, twice(21) = 42, NAME = native; the private twice(double) is not taken
        assertEquals("442native", run.invoke(null, "abcd"));
    }

    /**
     * A native library class with a JDK supertype (Ars Nouveau 5's {@code AbstractSpellPart implements Comparable}): a mod subclass's call of a method the
     * native build dropped still gets its stand-in, and a method the JDK type declares still links.
     */
    @Test
    void jdkSupertypeOfANativeClassIsJudged(@TempDir Path dir) throws Exception {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_PUBLIC | ACC_ABSTRACT, "lib/Part", null, "java/lang/Object", new String[] {"java/lang/Comparable"});
        cw.visitEnd();
        Path jar = dir.resolve("native-part.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry("lib/Part.class"));
            z.write(cw.toByteArray());
            z.closeEntry();
        }
        NativeClasses1201.setJars(List.of(jar));
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | ACC_ABSTRACT;
        c.name = "addon/Glyph";
        c.superName = "lib/Part";
        MethodNode m = new MethodNode(ACC_PUBLIC, "build", "()V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new LdcInsnNode(5));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "addon/Glyph", "addOldConfig", "(I)V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "addon/Glyph", "compareTo", "(Ljava/lang/Object;)I", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        SoftLink1201 s = new SoftLink1201(List.of(c), h);
        s.apply(c);
        assertTrue(s.stats.missingMethods.stream().anyMatch(x -> x.contains("addOldConfig")), String.valueOf(s.stats.missingMethods));
        assertTrue(s.stats.missingMethods.stream().noneMatch(x -> x.contains("compareTo")), String.valueOf(s.stats.missingMethods));
    }

    private static final String EFFECT = "Lnet/minecraft/world/effect/MobEffect;";
    private static final String HOLDER = "Lnet/minecraft/core/Holder;";

    @Test
    void aRegistryValueThatBecameItsHolderIsWrapped() {
        var l = lookup(Map.of("net/neoforged/Event.<init>", List.of("(Lnet/minecraft/world/entity/LivingEntity;" + HOLDER + ")V")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKESPECIAL, "net/neoforged/Event", "<init>", "(Lnet/minecraft/world/entity/LivingEntity;" + EFFECT + ")V"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.TO_HOLDER, p.args().get(1).conv());
    }

    @Test
    void aFieldThatBecameAHolderIsUnwrappedOnReadAndWrappedOnWrite() {
        var l = lookup(Map.of(), Set.of());
        var old = org.objectweb.asm.Type.getType(EFFECT);
        var now = org.objectweb.asm.Type.getType(HOLDER);
        assertEquals(CallAdapter1201.Conv.UNWRAP_HOLDER, CallAdapter1201.fieldConv(old, now, true, l));
        assertEquals(CallAdapter1201.Conv.TO_HOLDER, CallAdapter1201.fieldConv(old, now, false, l));
    }

    /** A record's {@code Supplier<Attribute> attribute()} that answers the holder now: the mod calls get() on it, so the bare value fails the cast. */
    @Test
    void aSupplierThatBecameAHolderIsASupplierAgain() {
        var l = lookup(Map.of("lib/Container.attribute", List.of("()" + HOLDER), "lib/Container.use", List.of("(Ljava/util/function/Supplier;)V")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKEVIRTUAL, "lib/Container", "attribute", "()Ljava/util/function/Supplier;"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.HOLDER_SUPPLIER, p.ret());
        p = CallAdapter1201.plan(call(INVOKEVIRTUAL, "lib/Container", "use", "(" + HOLDER + ")V"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.HOLDER_SUPPLIER, p.args().get(0).conv());
    }

    @Test
    void aNameOrKeyIsNeverWrappedIntoAHolder() {
        var l = lookup(Map.of("net/minecraft/Foo.m", List.of("(" + HOLDER + ")V")), Set.of());
        assertNull(CallAdapter1201.plan(call(INVOKEVIRTUAL, "net/minecraft/Foo", "m", "(Lnet/minecraft/resources/ResourceLocation;)V"), l));
        assertNull(CallAdapter1201.plan(call(INVOKEVIRTUAL, "net/minecraft/Foo", "m", "(Ljava/lang/String;)V"), l));
    }

    @Test
    void aPlainBufferIsSeenAsTheRegistryAwareOne() {
        var l = lookup(Map.of("net/neoforged/Factory.create", List.of("(ILnet/minecraft/network/RegistryFriendlyByteBuf;)Ljava/lang/Object;")),
                Set.of("net/minecraft/network/RegistryFriendlyByteBuf>net/minecraft/network/FriendlyByteBuf"));
        var p = CallAdapter1201.plan(call(INVOKEINTERFACE, "net/neoforged/Factory", "create", "(ILnet/minecraft/network/FriendlyByteBuf;)Ljava/lang/Object;"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.REGISTRY_BUF, p.args().get(1).conv(), "wrapped, not cast: a plain buffer would fail the cast");
    }

    @Test
    void aBooleanHookThatBecameVoidAnswersFalseButANumberDoesNot() {
        var l = lookup(Map.of("net/neoforged/Hooks.post", List.of("!(Lnet/minecraft/world/level/Level;Z)V"),
                "net/neoforged/Hooks.count", List.of("!(Lnet/minecraft/world/level/Level;)V")), Set.of());
        var p = CallAdapter1201.plan(call(INVOKESTATIC, "net/neoforged/Hooks", "post", "(Lnet/minecraft/world/level/Level;Z)Z"), l);
        assertNotNull(p);
        assertEquals(CallAdapter1201.Conv.FALSE_RESULT, p.ret());
        assertTrue(p.change().contains("answers false"));
        assertNull(CallAdapter1201.plan(call(INVOKESTATIC, "net/neoforged/Hooks", "count", "(Lnet/minecraft/world/level/Level;)I"), l));
    }

    /** A getter of a class that became a record is called under the record's accessor name; a getter whose name is still there is never renamed. */
    @Test
    void aGetterOfARecordIsCalledUnderItsAccessorName() {
        String pkt = "net/minecraft/network/MapPacket";
        var l = lookup(Map.of(pkt + ".scale", List.of("()B"), pkt + ".locked", List.of("()Z"), pkt + ".count", List.of("()J")), Set.of());
        MethodInsnNode get = call(INVOKEVIRTUAL, pkt, "getScale", "()B");
        var p = CallAdapter1201.plan(get, l);
        assertNotNull(p);
        assertEquals("scale", p.name());
        assertEquals("locked", CallAdapter1201.plan(call(INVOKEVIRTUAL, pkt, "isLocked", "()Z"), l).name());
        assertNull(CallAdapter1201.plan(call(INVOKEVIRTUAL, pkt, "getCount", "()I"), l), "a long result is never narrowed to the int the call expects");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + pkt + ";)B", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(get);
        m.instructions.add(new InsnNode(IRETURN));
        CallAdapter1201.apply(m, get, p);
        assertEquals("scale", get.name);
        assertEquals("()B", get.desc);
        assertNull(CallAdapter1201.accessorName("get"));
        assertNull(CallAdapter1201.accessorName("getter"));
        assertNull(CallAdapter1201.accessorName("isolate"));
        assertEquals("mapId", CallAdapter1201.accessorName("getMapId"));
        assertNull(CallAdapter1201.plan(call(INVOKEVIRTUAL, pkt, "getScale", "(I)B"), l), "only a getter without arguments");
    }

    /**
     * A boolean call reconnected to the void method that took its place answers false: each calling method is reported once as a loss
     * ("Loss: caller calls callee ..."), so a mod that may branch differently than in 1.20.1 shows in its report.
     */
    @Test
    void aBooleanCallThatBecameVoidIsReportedAsALossOfItsCaller(@TempDir Path dir) throws Exception {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        cw.visit(V17, ACC_PUBLIC, "lib/Api", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "post", "()V", null, null);
        mv.visitCode();
        mv.visitInsn(RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        NativeClasses1201.setJars(List.of(nativeJar(dir, cw.toByteArray())));
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "addon/Piston";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "push", "()Z", null, null);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "lib/Api", "post", "()Z", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "lib/Api", "post", "()Z", false));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack = 2;
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        SoftLink1201 s = new SoftLink1201(List.of(c), h);
        s.apply(c);
        assertTrue(s.stats.missingMethods.isEmpty(), String.valueOf(s.stats.missingMethods));
        assertEquals(1, s.stats.losses.size(), String.valueOf(s.stats.losses));
        assertTrue(s.stats.losses.iterator().next().startsWith("addon/Piston.push()Z calls lib/Api.post()Z"), String.valueOf(s.stats.losses));
        assertTrue(s.stats.lines().stream().anyMatch(l -> l.startsWith("Loss: addon.Piston.push")), String.valueOf(s.stats.lines()));
    }

    /** A native animation library: {@code Registry.get(String)} answers the interface {@code Playable} where 1.20.1's answered its one class {@code Keyframes}. */
    private static Map<String, byte[]> animationLibrary() {
        ClassWriter playable = new ClassWriter(0);
        playable.visit(V17, ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE, "anim/Playable", null, "java/lang/Object", null);
        playable.visitEnd();
        ClassWriter frames = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        frames.visit(V17, ACC_PUBLIC, "anim/Keyframes", null, "java/lang/Object", new String[] {"anim/Playable"});
        MethodVisitor mv = frames.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(ALOAD, 0);
        mv.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        mv.visitInsn(RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        mv = frames.visitMethod(ACC_PUBLIC, "length", "()I", null, null);
        mv.visitCode();
        mv.visitIntInsn(BIPUSH, 24);
        mv.visitInsn(IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        frames.visitEnd();
        ClassWriter registry = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        registry.visit(V17, ACC_PUBLIC | ACC_FINAL, "anim/Registry", null, "java/lang/Object", null);
        mv = registry.visitMethod(ACC_PUBLIC | ACC_STATIC, "get", "(Ljava/lang/String;)Lanim/Playable;", null, null);
        mv.visitCode();
        mv.visitTypeInsn(NEW, "anim/Keyframes");
        mv.visitInsn(DUP);
        mv.visitMethodInsn(INVOKESPECIAL, "anim/Keyframes", "<init>", "()V", false);
        mv.visitInsn(ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        registry.visitEnd();
        return Map.of("anim.Playable", playable.toByteArray(), "anim.Keyframes", frames.toByteArray(), "anim.Registry", registry.toByteArray());
    }

    /** playerAnimator's {@code PlayerAnimationRegistry.getAnimation} (1.20.1: the keyframes, 1.21.1: any playable), as five 1.20.1 mods call it. */
    @Test
    void aResultThatIsNowOnlyItsInterfaceIsTheClassAgain(@TempDir Path dir) throws Exception {
        Map<String, byte[]> library = animationLibrary();
        Path jar = dir.resolve("anim.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            for (var e : library.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey().replace('.', '/') + ".class"));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        NativeClasses1201.setJars(List.of(jar));
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "addon/Dance";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "()I", null, null);
        m.instructions.add(new LdcInsnNode("wave"));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "anim/Registry", "get", "(Ljava/lang/String;)Lanim/Keyframes;", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "anim/Keyframes", "length", "()I", false));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack = 1;
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        SoftLink1201 s = new SoftLink1201(List.of(c), h);
        assertTrue(s.apply(c) > 0);
        assertTrue(s.stats.missingMethods.isEmpty(), "nothing stood in for: " + s.stats.missingMethods);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(cw);
        Map<String, byte[]> classes = new HashMap<>(library);
        classes.put("addon.Dance", cw.toByteArray());
        ClassLoader loader = new ClassLoader(CallAdapter1201Test.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = classes.get(name);
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        assertEquals(24, loader.loadClass("addon.Dance").getMethod("run").invoke(null));
    }
}
