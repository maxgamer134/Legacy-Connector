package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemProperties;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.fabric.v1_16_5.LegacyKeyBinding;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A 1.16.5 Fabric mod's item model predicates, a lambda and a class of its own, translated and run against the game's registry. */
class FabricModelPredicate1165Test {
    private static final String REGISTRY = "net/fabricmc/fabric/api/object/builder/v1/client/model/FabricModelPredicateProviderRegistry";
    private static final String FUNCTION = "net/minecraft/client/renderer/item/ItemPropertyFunction";
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/world/entity/LivingEntity;";
    private static final String OLD = "(" + STACK + ")F";
    private static final String ID = "Lnet/minecraft/resources/ResourceLocation;";
    private static final Handle METAFACTORY = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                    + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        n.methods.add(m);
        return m;
    }

    private static MethodNode answer(ClassNode n, int access, String name, float value) {
        MethodNode m = method(n, access, name, OLD);
        m.instructions.add(new LdcInsnNode(value));
        m.instructions.add(new InsnNode(Opcodes.FRETURN));
        return m;
    }

    private static byte[] translated(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("fabric-1.16.5"));
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(w);
        return w.toByteArray();
    }

    @Test
    void aLambdaAndAClassAreRegisteredAndAnswer() throws Exception {
        ClassNode prop = new ClassNode();
        prop.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/Prop", null, "java/lang/Object", new String[] {FUNCTION});
        MethodNode init = method(prop, Opcodes.ACC_PUBLIC, "<init>", "()V");
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        answer(prop, Opcodes.ACC_PUBLIC, "call", 7F);

        ClassNode mod = new ClassNode();
        mod.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/Client", null, "java/lang/Object", null);
        answer(mod, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "use", 5F);
        MethodNode go = method(mod, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "go", "(Lnet/minecraft/world/item/Item;" + ID + ID + ")V");
        go.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        go.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        go.instructions.add(new InvokeDynamicInsnNode("call", "()L" + FUNCTION + ";", METAFACTORY, Type.getMethodType(OLD),
                new Handle(Opcodes.H_INVOKESTATIC, mod.name, "use", OLD, false), Type.getMethodType(OLD)));
        go.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, REGISTRY, "register",
                "(Lnet/minecraft/world/item/Item;" + ID + "L" + FUNCTION + ";)V", false));
        go.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        go.instructions.add(new TypeInsnNode(Opcodes.NEW, prop.name));
        go.instructions.add(new InsnNode(Opcodes.DUP));
        go.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, prop.name, "<init>", "()V", false));
        go.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, REGISTRY, "register", "(" + ID + "L" + FUNCTION + ";)V", false));
        go.instructions.add(new InsnNode(Opcodes.RETURN));

        Map<String, byte[]> classes = Map.of("my.mod.Client", translated(mod), "my.mod.Prop", translated(prop));
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = classes.get(name);
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        Identifier own = Identifier.fromNamespaceAndPath("my", "own");
        Identifier generic = Identifier.fromNamespaceAndPath("my", "generic");
        loader.loadClass("my.mod.Client").getMethod("go", Item.class, Identifier.class, Identifier.class).invoke(null, Items.STICK, own, generic);

        ItemStack stick = new ItemStack(Items.STICK);
        ItemPropertyFunction lambda = ItemProperties.getProperty(stick, own);
        assertNotNull(lambda);
        assertEquals(5F, lambda.call(stick, null, null, 0)); // not clamped, as in 1.16.5
        assertEquals(7F, ItemProperties.getProperty(stick, generic).call(stick, null, null, 0));
    }

    @Test
    void aKeyBindingIsNamedAfterItsId() {
        LegacyKeyBinding key = LegacyKeyBinding.Builder.create(Identifier.fromNamespaceAndPath("my", "open"), InputConstants.Type.KEYSYM, 66, "key.categories.gameplay").build();
        assertEquals("key.my.open", key.getName());
    }
}
