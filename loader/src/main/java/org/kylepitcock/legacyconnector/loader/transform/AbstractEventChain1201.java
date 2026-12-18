package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge's event bus took an abstract event class below a concrete one (a library's concrete base event, a mod's abstract event with concrete
 * {@code Pre}/{@code Post} subclasses). NeoForge's bus refuses it when the event or a subclass is posted ("Abstract event class ... has a non-abstract
 * superclass ... The superclass must be made abstract"). Such a mod event class is made concrete: NeoForge then treats it as Forge did (listeners on
 * it receive its subclasses). The base class is left as it is (code may construct it). A class that declares an abstract method keeps its flag.
 */
final class AbstractEventChain1201 {
    static final String EVENT = "net/neoforged/bus/api/Event";

    private AbstractEventChain1201() {}

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        if ((node.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != Opcodes.ACC_ABSTRACT) return 0;
        for (MethodNode m : node.methods) if ((m.access & Opcodes.ACC_ABSTRACT) != 0) return 0;
        if (!h.isSubclassOf(node.name, EVENT) || !h.concreteModAncestor(node.name)) return 0;
        node.access &= ~Opcodes.ACC_ABSTRACT;
        return 1;
    }
}
