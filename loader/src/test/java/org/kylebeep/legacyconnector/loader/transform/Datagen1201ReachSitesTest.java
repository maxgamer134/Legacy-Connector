package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class Datagen1201ReachSitesTest {
    private static ClassNode calling(String cls, String method, int opcode, String name, String desc) {
        ClassNode node = new ClassNode();
        node.name = cls;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, method, "()V", null, null);
        m.instructions.add(new MethodInsnNode(opcode, "m/Provider", name, desc, false));
        node.methods.add(m);
        return node;
    }

    private final List<ClassNode> nodes = List.of(
            calling("m/Gather", "gather", Opcodes.INVOKESPECIAL, "<init>", "()V"),
            calling("m/Play", "tick", Opcodes.INVOKEVIRTUAL, "table", "()V"),
            calling("m/Play", "load", Opcodes.INVOKESTATIC, "helper", "()V"));

    @Test
    void constructionsAreTakenPerClassOfTheJar() {
        ClassNode provider = new ClassNode();
        provider.name = "m/Provider";
        var all = new java.util.ArrayList<>(nodes);
        all.add(provider);
        assertEquals(java.util.Map.of("m/Provider", Set.of("m/Gather.gather()V")), Datagen1201.constructions(all));
    }

    @Test
    void aConstructorIsReachedByWhatConstructs() {
        assertEquals(Set.of("m/Gather.gather()V"), Datagen1201.reachSites(nodes, "m/Provider", "<init>", null, false));
    }

    @Test
    void anInstanceMethodIsReachedByItsCallsAndByWhatConstructsItsClass() {
        assertEquals(Set.of("m/Gather.gather()V", "m/Play.tick()V"), Datagen1201.reachSites(nodes, "m/Provider", "table", "()V", false));
        assertEquals(Set.of("m/Gather.gather()V"), Datagen1201.reachSites(nodes, "m/Provider", "onlyTheGameCalls", "()V", false));
    }

    @Test
    void aStaticMethodIsReachedByItsCallsAndNothingTheJarDoesNotShowIsJudged() {
        assertEquals(Set.of("m/Play.load()V"), Datagen1201.reachSites(nodes, "m/Provider", "helper", "()V", true));
        assertEquals(Set.of(), Datagen1201.reachSites(nodes, "m/Provider", "unused", "()V", true));
        assertEquals(Set.of(), Datagen1201.reachSites(nodes.subList(1, 3), "m/Provider", "table", "()V", false));
    }
}
