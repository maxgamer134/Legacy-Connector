package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class Shapes120PassTest {
    private static final String TAG = "Lnet/minecraft/nbt/Tag;";
    private static final String PROVIDER = "Lnet/minecraft/core/HolderLookup$Provider;";

    private static ClassNode type(String superName, String... methods) {
        var node = new ClassNode();
        node.name = "example/Mod";
        node.superName = superName;
        for (String m : methods) {
            int at = m.indexOf('(');
            node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, m.substring(0, at), m.substring(at), null, null));
        }
        return node;
    }

    private static boolean has(ClassNode node, String method) {
        return node.methods.stream().anyMatch(m -> (m.name + m.desc).equals(method));
    }

    @Test
    void playerVariablesBecomeTheFacadeAndCallsThroughNeoForgesNameGoToTheHelper() {
        var node = type("java/lang/Object", "save()V");
        node.interfaces.add(Shapes120Pass.NEO_SERIALIZABLE);
        node.methods.getFirst().instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, Shapes120Pass.NEO_SERIALIZABLE, "serializeNBT", "()" + TAG, true));
        assertEquals(2, Shapes120Pass.apply(node, null, true));
        assertEquals(List.of(Shapes120Pass.FACADE), node.interfaces);
        assertEquals("serializeNbt", ((MethodInsnNode) node.methods.getFirst().instructions.getFirst()).name);
    }

    @Test
    void attachmentSerializersCodecsAndArrowsGetTodaysMethods() {
        var serializer = type("java/lang/Object", "write(Ljava/lang/Object;)" + TAG, "read(" + TAG + ")Ljava/lang/Object;");
        serializer.interfaces.add("net/neoforged/neoforge/attachment/IAttachmentSerializer");
        assertEquals(2, Shapes120Pass.apply(serializer, null, true));
        assertTrue(has(serializer, "write(Ljava/lang/Object;" + PROVIDER + ")" + TAG));
        assertTrue(has(serializer, "read(Lnet/neoforged/neoforge/attachment/IAttachmentHolder;" + TAG + PROVIDER + ")Ljava/lang/Object;"));

        var recipes = type("java/lang/Object", "codec()Lcom/mojang/serialization/Codec;");
        recipes.interfaces.add("net/minecraft/world/item/crafting/RecipeSerializer");
        assertEquals(2, Shapes120Pass.apply(recipes, null, false));
        assertTrue(has(recipes, "codec()Lcom/mojang/serialization/MapCodec;"));
        assertTrue(has(recipes, "streamCodec()Lnet/minecraft/network/codec/StreamCodec;"));

        var arrow = type("net/minecraft/world/entity/projectile/AbstractArrow");
        assertEquals(1, Shapes120Pass.apply(arrow, null, true));
        assertEquals(0, Shapes120Pass.apply(arrow, null, true));
        assertEquals(0, Shapes120Pass.apply(type("net/minecraft/world/entity/projectile/AbstractArrow", "getPickupItem()Lnet/minecraft/world/item/ItemStack;"), null, true));
    }

    @Test
    void anOverriddenHandlerSaveIsWhatNeoForgeCalls() {
        var compound = "Lnet/minecraft/nbt/CompoundTag;";
        var node = type(ClassShape1201.ITEM_HANDLER, "serializeNBT()" + compound);
        node.methods.getFirst().instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ForgeApiRewrites1201.HELPERS, "superItemHandlerSerialize",
                "(L" + ClassShape1201.ITEM_HANDLER + ";)" + compound, false));
        assertEquals(2, Shapes120Pass.apply(node, null, true));
        assertTrue(has(node, "serializeNBT(" + PROVIDER + ")" + compound));
        var superCall = (MethodInsnNode) node.methods.getFirst().instructions.getLast();
        assertEquals(Opcodes.INVOKESPECIAL, superCall.getOpcode());
        assertEquals("(" + PROVIDER + ")" + compound, superCall.desc);
    }
}
