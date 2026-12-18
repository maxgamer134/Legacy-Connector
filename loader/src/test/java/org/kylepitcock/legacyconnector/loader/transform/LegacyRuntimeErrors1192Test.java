package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Runtime failures of 1.19.2 mods in a pack run, fixed by translation rules (stage D tables and passes). */
class LegacyRuntimeErrors1192Test implements Opcodes {
    private static ClassNode modClass(String name) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static MethodInsnNode only(MethodNode m) {
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) return c;
        throw new AssertionError("no call");
    }

    @Test
    void aSupplierCastOfAForgeHolderGoesThroughTheHelper() {
        ClassNode n = modClass("test/Potato");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f", "(Ljava/lang/Object;)Z", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new TypeInsnNode(CHECKCAST, "java/util/function/Supplier"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new TypeInsnNode(INSTANCEOF, "java/util/function/Supplier"));
        m.instructions.add(new InsnNode(IRETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.19.2"));
        List<String> calls = new java.util.ArrayList<>();
        for (var in : m.instructions) {
            assertTrue(!(in instanceof TypeInsnNode), "the cast and the instanceof are gone");
            if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        }
        assertEquals(List.of("org/kylepitcock/legacyconnector/v1_20_1/migrate/HolderCompat.supplier(Ljava/lang/Object;)Ljava/util/function/Supplier;",
                "org/kylepitcock/legacyconnector/v1_20_1/migrate/HolderCompat.isSupplier(Ljava/lang/Object;)Z"), calls);
    }

    @Test
    void optionalFieldOfIsTheLenientOneOfDfu6() {
        for (String owner : List.of("com/mojang/serialization/Codec", "com/mojang/serialization/codecs/PrimitiveCodec")) {
            ClassNode n = modClass("test/ItemAdapter");
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f", "(L" + owner + ";)Ljava/lang/Object;", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new LdcInsnNode("nbt"));
            m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, owner, "optionalFieldOf", "(Ljava/lang/String;)Lcom/mojang/serialization/MapCodec;", true));
            m.instructions.add(new InsnNode(ARETURN));
            n.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(n);
            Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.19.2"));
            MethodInsnNode call = only(m);
            assertEquals(owner + ".lenientOptionalFieldOf(Ljava/lang/String;)Lcom/mojang/serialization/MapCodec;", call.owner + "." + call.name + call.desc);
            assertTrue(call.itf);
        }
    }

    @Test
    void reflectiveReadOfAGameFieldGoesThroughTheVirtualFieldViews() {
        ClassNode n = modClass("test/CommonProxy");
        String desc = "(Ljava/lang/Class;Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        m.instructions.add(new LdcInsnNode(Type.getObjectType("net/minecraft/world/item/crafting/RecipeManager")));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new LdcInsnNode("recipes"));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/neoforged/fml/util/ObfuscationReflectionHelper", "getPrivateValue", desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.19.2"));
        MethodInsnNode call = only(m);
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/ReflectiveFields1201.getPrivateValue" + desc, call.owner + "." + call.name + call.desc);
    }

    @Test
    void anAbstractEventBelowAConcreteModEventIsMadeConcrete() {
        ClassNode base = modClass("test/lib/BaseEvent");
        base.superName = AbstractEventChain1201.EVENT;
        ClassNode reload = modClass("test/mod/ReloadEvent");
        reload.access = ACC_PUBLIC | ACC_ABSTRACT;
        reload.superName = base.name;
        ClassNode keeps = modClass("test/mod/AbstractOnly");
        keeps.access = ACC_PUBLIC | ACC_ABSTRACT;
        keeps.superName = base.name;
        keeps.methods.add(new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "x", "()V", null, null));
        ClassNode plain = modClass("test/mod/PlainAbstract");
        plain.access = ACC_PUBLIC | ACC_ABSTRACT;
        plain.superName = AbstractEventChain1201.EVENT;
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode c : List.of(base, reload, keeps, plain)) h.add(c);
        assertEquals(1, AbstractEventChain1201.apply(reload, h));
        assertEquals(0, reload.access & ACC_ABSTRACT);
        assertEquals(0, AbstractEventChain1201.apply(keeps, h), "an abstract method keeps the class abstract");
        assertEquals(0, AbstractEventChain1201.apply(plain, h), "directly below NeoForge's Event: nothing to fix");
        assertEquals(0, AbstractEventChain1201.apply(base, h));
    }

    @Test
    void aTagLoaderMixinReadsTheLegacyDirectorySpelling() {
        ClassNode n = modClass("test/mixin/TagLoaderMixin");
        n.invisibleAnnotations = new java.util.ArrayList<>();
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new java.util.ArrayList<>(List.of("value", List.of(Type.getObjectType("net/minecraft/tags/TagLoader"))));
        n.invisibleAnnotations.add(mixin);
        MethodNode m = new MethodNode(ACC_PRIVATE, "onBuild", "()Z", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, n.name, "directory", "Ljava/lang/String;"));
        m.instructions.add(new LdcInsnNode("tags/items"));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        m.instructions.add(new InsnNode(IRETURN));
        n.methods.add(m);
        assertEquals(1, ShadowFieldValues1201.apply(n));
        MethodInsnNode helper = (MethodInsnNode) m.instructions.get(2);
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/PackPaths1201.legacyTagDirectory(Ljava/lang/String;)Ljava/lang/String;",
                helper.owner + "." + helper.name + helper.desc);
        assertEquals(0, ShadowFieldValues1201.apply(modClass("test/NotAMixin")));
    }
}
