package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * super.getCapability of a mod class whose ancestors up to Minecraft declare none: an interface the layer added on the way (the migration's
 * LegacyLeashSource) must not make the answer unknown, or the super call stays and fails with NoSuchMethodError.
 */
class SuperCapabilityLayerInterface1201Test {
    private static final String DESC = "(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;Lnet/minecraft/core/Direction;)"
            + "Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;";

    private static ClassNode node(String name, String superName, List<String> interfaces, int access) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = access;
        n.name = name;
        n.superName = superName;
        n.interfaces.addAll(interfaces);
        return n;
    }

    @Test
    void aLayerInterfaceOnTheWayIsNoDeclaration() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node("test/Base", "net/minecraft/world/entity/PathfinderMob",
                List.of("org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyLeashSource"), ACC_PUBLIC | ACC_ABSTRACT));
        h.add(node("test/Middle", "test/Base", List.of(), ACC_PUBLIC | ACC_ABSTRACT));
        assertTrue(Forge1201Transformer.noCapabilityAbove(h, ShimIndex.empty(), "test/Middle", DESC, new java.util.HashSet<>()));
    }

    @Test
    void aModDeclarationOrAnUnknownClassStillCounts() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        ClassNode declares = node("test/Declares", "net/minecraft/world/entity/PathfinderMob", List.of(), ACC_PUBLIC);
        declares.methods.add(new MethodNode(ACC_PUBLIC, "getCapability", DESC, null, null));
        h.add(declares);
        h.add(node("test/Child", "test/Declares", List.of(), ACC_PUBLIC));
        h.add(node("test/OtherMod", "other/mod/UnknownBase", List.of(), ACC_PUBLIC));
        h.add(node("test/ShimInterface", "java/lang/Object", List.of("legacyconnector/v1_20_1/test/NotInIndex"), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT));
        assertFalse(Forge1201Transformer.noCapabilityAbove(h, ShimIndex.empty(), "test/Child", DESC, new java.util.HashSet<>()));
        assertFalse(Forge1201Transformer.noCapabilityAbove(h, ShimIndex.empty(), "test/OtherMod", DESC, new java.util.HashSet<>()));
        // a shim class the index does not know is no answer either
        assertFalse(Forge1201Transformer.noCapabilityAbove(h, new ShimIndex(Map.of()), "test/ShimInterface", DESC, new java.util.HashSet<>()));
    }
}
