package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@link Random1182Pass}: 1.18.2's java.util.Random at the boundary to 1.21.1's RandomSource, decided by the host's own members. */
class Random1182PassTest {
    private static final String R = Random1182Pass.RANDOM;
    private static final String S = Random1182Pass.SOURCE;
    private static final String H = Random1182Pass.HELPER;

    private static void needIndex() {
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
    }

    private static ClassNode cls(String name, String superName) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = name;
        n.superName = superName;
        return n;
    }

    private static List<AbstractInsnNode> code(MethodNode m) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() >= 0) out.add(i);
        return out;
    }

    private static int apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        return Random1182Pass.apply(n, h);
    }

    @Test
    void mthCallWithTheRandomFirstParksTheArguments() {
        needIndex();
        ClassNode n = cls("x/A", "java/lang/Object");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(" + R + ")I", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.ICONST_5));
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/util/Mth", "nextInt", "(" + R + "II)I", false);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxLocals = 1;
        m.maxStack = 3;
        n.methods.add(m);
        assertEquals(1, apply(n));
        assertEquals("(" + S + "II)I", call.desc);
        // the converter runs on the Random after it is pushed back below the two ints
        boolean converted = false;
        for (AbstractInsnNode i : code(m)) if (i instanceof MethodInsnNode c && c.owner.equals(H) && c.name.equals("source")) converted = true;
        assertTrue(converted);
        n.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));   // well formed
    }

    @Test
    void entityRandomFieldIsReadAsRandomSource() {
        needIndex();
        ClassNode n = cls("x/Mob", "net/minecraft/world/entity/Entity");
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "f", "()" + R, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        FieldInsnNode get = new FieldInsnNode(Opcodes.GETFIELD, "x/Mob", "random", R);
        m.instructions.add(get);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(m);
        assertEquals(1, apply(n));
        assertEquals(S, get.desc);
        MethodInsnNode back = (MethodInsnNode) get.getNext();
        assertEquals(H + ".random" + "(" + S + ")" + R, back.owner + "." + back.name + back.desc);
    }

    @Test
    void injectHandlerIntoMinecraftTakesTheRandomSource() {
        needIndex();
        ClassNode n = cls("x/StructureTemplateMixin", "java/lang/Object");
        org.objectweb.asm.tree.AnnotationNode mixin = new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(org.objectweb.asm.Type.getObjectType(
                "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate")))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "onPlace", "(Lnet/minecraft/core/BlockPos;" + R + "I" + cir + ")V", null, null);
        org.objectweb.asm.tree.AnnotationNode inject = new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("placeInWorld(Lnet/minecraft/core/BlockPos;" + R + "I)Z"))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxLocals = 5;
        n.methods.add(m);
        assertEquals(1, Random1182Pass.injectHandlers(n, new Mc1201Hierarchy()));
        assertEquals("(Lnet/minecraft/core/BlockPos;" + S + "I" + cir + ")V", m.desc);
        assertEquals("placeInWorld(Lnet/minecraft/core/BlockPos;" + S + "I)Z", ((List<?>) inject.values.get(1)).get(0));
        List<AbstractInsnNode> c = code(m);
        assertEquals(2, ((VarInsnNode) c.get(0)).var);
        assertEquals(H, ((MethodInsnNode) c.get(1)).owner);
        assertEquals(Opcodes.ASTORE, c.get(2).getOpcode());
    }

    @Test
    void injectHandlerIntoAModClassKeepsItsSignature() {
        ClassNode n = cls("x/OtherModMixin", "java/lang/Object");
        org.objectweb.asm.tree.AnnotationNode mixin = new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("targets", new ArrayList<>(List.of("other.mod.Generator"))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "h", "(" + R + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;")));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(0, Random1182Pass.injectHandlers(n, new Mc1201Hierarchy()));
        assertTrue(m.desc.contains(R));
    }

    @Test
    void ownFieldNamedRandomStays() {
        needIndex();
        ClassNode n = cls("x/Mob2", "net/minecraft/world/entity/Entity");
        n.fields.add(new org.objectweb.asm.tree.FieldNode(Opcodes.ACC_PRIVATE, "random", R, null, null));
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "f", "()" + R, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        FieldInsnNode get = new FieldInsnNode(Opcodes.GETFIELD, "x/Mob2", "random", R);
        m.instructions.add(get);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(m);
        assertEquals(0, apply(n));
        assertEquals(R, get.desc);
    }

    @Test
    void blockOverrideGetsTheHostShapedBridge() {
        needIndex();
        String state = "Lnet/minecraft/world/level/block/state/BlockState;";
        String level = "Lnet/minecraft/world/level/Level;";
        String pos = "Lnet/minecraft/core/BlockPos;";
        String old = "(" + state + level + pos + R + ")V";
        ClassNode n = cls("x/MyBlock", "net/minecraft/world/level/block/Block");
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "animateTick", old, null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(1, apply(n));
        MethodNode bridge = null;
        for (MethodNode b : n.methods) if (b.name.equals("animateTick") && b.desc.equals(old.replace(R, S))) bridge = b;
        assertNotNull(bridge);
        MethodInsnNode inner = null;
        for (AbstractInsnNode i : code(bridge)) if (i instanceof MethodInsnNode c && c.name.equals("animateTick")) inner = c;
        assertNotNull(inner);
        assertEquals(old, inner.desc);
        assertEquals("x/MyBlock", inner.owner);
        assertEquals(0, apply(n), "a second run adds nothing");
    }

    @Test
    void methodsTheHostDoesNotHaveStay() {
        needIndex();
        ClassNode n = cls("x/B", "java/lang/Object");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(" + R + ")V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, "x/Lib", "use", "(" + R + ")V", false);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        assertEquals(0, apply(n));
        assertEquals("(" + R + ")V", call.desc);
    }

    @Test
    void aFormOnlyACallTableRewritesIsReachedToo() {
        needIndex();
        // ItemStack.hurt(int, RandomSource, ServerPlayer) is gone from 1.21.1, but stage D's call table rewrites it: the 1.18.2 call is converted to
        // that form so the row applies; without the row it stays
        String old = "(I" + R + "Lnet/minecraft/server/level/ServerPlayer;)Z";
        java.util.function.Supplier<ClassNode> make = () -> {
            ClassNode n = cls("x/C", "java/lang/Object");
            MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(Lnet/minecraft/world/item/ItemStack;" + R + ")Z", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new InsnNode(Opcodes.ICONST_1));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/item/ItemStack", "hurt", old, false));
            m.instructions.add(new InsnNode(Opcodes.IRETURN));
            n.methods.add(m);
            return n;
        };
        ClassNode plain = make.get();
        assertEquals(0, apply(plain));
        ClassNode viaTable = make.get();
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(viaTable);
        String converted = old.replace(R, S);
        assertEquals(1, Random1182Pass.apply(viaTable, h, java.util.Set.of("net/minecraft/world/item/ItemStack.hurt" + converted)));
        MethodInsnNode call = null;
        for (AbstractInsnNode i : code(viaTable.methods.get(0))) if (i instanceof MethodInsnNode c && c.name.equals("hurt")) call = c;
        assertNotNull(call);
        assertEquals(converted, call.desc);
    }

    private static final String PRED = "net/minecraft/world/entity/SpawnPlacements$SpawnPredicate";
    private static final String PRED_OLD = "(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/core/BlockPos;" + R + ")Z";
    private static final Handle METAFACTORY = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    private static InvokeDynamicInsnNode spawnPredicate(ClassNode n, Handle impl) {
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "init", "()V", null, null);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("test", "()L" + PRED + ";", METAFACTORY,
                Type.getMethodType(PRED_OLD), impl, Type.getMethodType(PRED_OLD));
        m.instructions.add(indy);
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        return indy;
    }

    @Test
    void aHostMethodReferenceIntoAHostInterfaceTakesTheRandomSourceForms() {
        needIndex();
        ClassNode n = cls("x/Mod", "java/lang/Object");
        String old = "(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/core/BlockPos;" + R + ")Z";
        InvokeDynamicInsnNode indy = spawnPredicate(n, new Handle(Opcodes.H_INVOKESTATIC, "net/minecraft/world/entity/animal/Animal", "checkAnimalSpawnRules", old, false));
        assertEquals(1, apply(n));
        assertEquals(old.replace(R, S), ((Handle) indy.bsmArgs[1]).getDesc());
        assertEquals(PRED_OLD.replace(R, S), ((Type) indy.bsmArgs[0]).getDescriptor());
        assertEquals(1, n.methods.size()); // types line up: no method in between
    }

    @Test
    void aModLambdaWithRandomIntoAHostInterfaceGetsAConvertingMethod() {
        needIndex();
        ClassNode n = cls("x/Mod", "java/lang/Object");
        MethodNode own = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "lambda$init$0", PRED_OLD, null, null);
        own.instructions.add(new InsnNode(Opcodes.ICONST_1));
        own.instructions.add(new InsnNode(Opcodes.IRETURN));
        n.methods.add(own);
        InvokeDynamicInsnNode indy = spawnPredicate(n, new Handle(Opcodes.H_INVOKESTATIC, "x/Mod", "lambda$init$0", PRED_OLD, false));
        assertEquals(1, apply(n));
        Handle impl = (Handle) indy.bsmArgs[1];
        assertEquals("x/Mod", impl.getOwner());
        assertTrue(impl.getName().startsWith("lambda$random1182$"), impl.getName());
        assertEquals(PRED_OLD.replace(R, S), impl.getDesc());
        assertEquals(PRED_OLD.replace(R, S), ((Type) indy.bsmArgs[2]).getDescriptor());
        MethodNode between = n.methods.stream().filter(x -> x.name.equals(impl.getName())).findFirst().orElseThrow();
        boolean converts = false, calls = false;
        for (AbstractInsnNode i : code(between)) {
            if (i instanceof MethodInsnNode c && c.owner.equals(H) && c.name.equals("random")) converts = true;
            if (i instanceof MethodInsnNode c && c.name.equals("lambda$init$0") && c.desc.equals(PRED_OLD)) calls = true;
        }
        assertTrue(converts && calls);
        n.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));
    }
}
