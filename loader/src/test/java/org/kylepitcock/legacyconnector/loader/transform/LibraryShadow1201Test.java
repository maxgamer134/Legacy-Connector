package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A @Shadow method whose target's chain leaves the index into a library class (FriendlyByteBuf extends netty's ByteBuf): the library is read by
 * reflection, so a method 1.21.1 removed (Forge's writeItemStack) is proven absent and the injector using it is dropped, not the whole mixin.
 */
class LibraryShadow1201Test {
    private static final String BUF = "net/minecraft/network/FriendlyByteBuf";
    private static final String WRITE = "(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/network/FriendlyByteBuf;";

    @Test
    void libraryMethodsAreKnownByReflection() {
        // Guava is on every classpath the loader runs in; its supers and interfaces are walked too
        assertEquals(Boolean.TRUE, Mixin1201.libraryHasMethod("com/google/common/collect/ImmutableList", "of()Lcom/google/common/collect/ImmutableList;"));
        assertEquals(Boolean.TRUE, Mixin1201.libraryHasMethod("com/google/common/collect/ImmutableList", "size()I"), "declared above, on a JDK interface");
        assertEquals(Boolean.FALSE, Mixin1201.libraryHasMethod("com/google/common/collect/ImmutableList", "writeItemStack" + WRITE));
        assertEquals(null, Mixin1201.libraryHasMethod("no/such/Library", "x()V"), "a class the loader cannot see claims nothing");
    }

    /** The host index reads a library parent too, so an injection into a method the target lost is proven dead instead of silently matching nothing. */
    @Test
    void theHostIndexWalksIntoVisibleLibraries() {
        assertEquals(List.of("()I"), Mixin1201.libraryMethodsNamed("com/google/common/collect/ImmutableList", "size"));
        assumeTrue(Mixin1201.libraryHasMethod("io/netty/buffer/ByteBuf", "writeInt(I)Lio/netty/buffer/ByteBuf;") != null, "netty is on the classpath");
        var lookup = new McHostIndex1201(new Mc1201Hierarchy()).methods(BUF, "writeItemStack");
        assertNotNull(lookup);
        assertTrue(lookup.gone(), lookup.toString());
    }

    @Test
    void anInjectorUsingAGoneShadowIsDroppedAndTheShadowWithIt() {
        assumeTrue(Mixin1201.libraryHasMethod("io/netty/buffer/ByteBuf", "writeInt(I)Lio/netty/buffer/ByteBuf;") != null, "netty is on the classpath");
        ClassNode node = new ClassNode();
        node.name = "mod/mixins/FriendlyByteBufMixin";
        node.superName = "java/lang/Object";
        MethodNode shadow = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "writeItemStack", WRITE, null, null);
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        MethodNode handler = new MethodNode(Opcodes.ACC_PUBLIC, "sendCapsFromCreative",
                "(Lnet/minecraft/world/item/ItemStack;ZLorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", null, null);
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("writeItemStack"))));
        handler.visibleAnnotations = new ArrayList<>(List.of(inject));
        handler.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        handler.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        handler.instructions.add(new InsnNode(Opcodes.ICONST_1));
        handler.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "writeItemStack", WRITE, false));
        handler.instructions.add(new InsnNode(Opcodes.POP));
        handler.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(shadow);
        node.methods.add(handler);
        List<String> notes = new ArrayList<>();
        assertNotNull(McMembers1201.get(BUF));
        int removed = Mixin1201.removeUnusedMissingShadows(node, List.of(BUF), new Mc1201Hierarchy(), notes, Mc1201Tables.forSource("1.19.2"));
        assertEquals(1, removed);
        assertFalse(node.methods.contains(shadow));
        assertFalse(node.methods.contains(handler));
        assertTrue(notes.stream().anyMatch(n -> n.contains("sendCapsFromCreative")), notes.toString());
    }
}
