package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Which methods of a mod's class are marked as places the game should reach. */
class GapHooks1201Test {
    private static final GapHooks1201.Classes GAME = new GapHooks1201.Classes() {
        private final Map<String, Set<String>> methods = Map.of("net/minecraft/world/item/Item", Set.of("use()V", "fixed()V", "toString()Ljava/lang/String;"));

        @Override
        public List<String> supers(String name) {
            if (name.equals("mod/OfLibrary")) return List.of("net/minecraft/world/item/Item", "lib/Ticking");
            if (name.equals("mod/OfLayer")) return List.of("net/minecraft/world/item/Item", "org/kylebeep/legacyconnector/Ticking");
            return name.startsWith("mod/") ? List.of("net/minecraft/world/item/Item") : List.of();
        }

        @Override
        public Set<String> gameMethods(String name) {
            return methods.get(name);
        }

        @Override
        public boolean sealed(String owner, String nameAndDesc) {
            return nameAndDesc.startsWith("fixed");
        }
    };

    private static MethodNode method(ClassNode c, int access, String name, String desc) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(m);
        return m;
    }

    private static ClassNode cls(int version) {
        ClassNode c = new ClassNode();
        c.version = version;
        c.name = "mod/Wand";
        c.superName = "net/minecraft/world/item/Item";
        return c;
    }

    @Test
    void overridesAndStaleHooksAreMarkedAndNothingElse() {
        ClassNode c = cls(Opcodes.V1_8);
        MethodNode use = method(c, Opcodes.ACC_PUBLIC, "use", "()V");
        MethodNode old = method(c, Opcodes.ACC_PUBLIC, "useOn", "(I)V");
        MethodNode own = method(c, Opcodes.ACC_PUBLIC, "helper", "()V");
        MethodNode fixed = method(c, Opcodes.ACC_PUBLIC, "fixed", "()V");
        MethodNode hidden = method(c, Opcodes.ACC_PRIVATE, "tick", "()V");
        GapHooks1201 hooks = new GapHooks1201(GAME, "m", List.of(c));
        hooks.apply(c);
        assertTrue(use.instructions.getFirst() instanceof InvokeDynamicInsnNode);
        assertTrue(old.instructions.getFirst() instanceof InvokeDynamicInsnNode);
        for (MethodNode m : List.of(own, fixed, hidden)) assertEquals(1, m.instructions.size(), m.name);
        assertEquals("mod/Wand\tuse\t()V\toverride\tnet/minecraft/world/item/Item\tm\nmod/Wand\tuseOn\t(I)V\tstale\tnet/minecraft/world/item/Item\tm\n",
                hooks.manifest());
    }

    @Test
    void anUnreadableLibraryTypeMayBeTheCallerButTheLayersOwnTypesHideNothing() {
        for (var expected : Map.of("mod/OfLibrary", false, "mod/OfLayer", true).entrySet()) {
            ClassNode c = cls(Opcodes.V1_8);
            c.name = expected.getKey();
            method(c, Opcodes.ACC_PUBLIC, "useOn", "()V");
            GapHooks1201 hooks = new GapHooks1201(GAME, "m", List.of(c));
            hooks.apply(c);
            assertEquals(expected.getValue(), hooks.manifest() != null, c.name);
        }
    }

    @Test
    void anOldClassFileKeepsItsMethods() {
        ClassNode c = cls(Opcodes.V1_6);
        method(c, Opcodes.ACC_PUBLIC, "use", "()V");
        GapHooks1201 hooks = new GapHooks1201(GAME, "m", List.of(c));
        hooks.apply(c);
        assertNull(hooks.manifest());
    }
}
