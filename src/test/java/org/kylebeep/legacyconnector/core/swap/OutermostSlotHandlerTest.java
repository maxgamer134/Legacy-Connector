package org.kylebeep.legacyconnector.core.swap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A slot's handler has to sit at the outermost method the game calls. The super call of a mod's override starts at that method again; a handler that sits only
 * in a superclass's method lets what the player class adds around it run twice (the exhaustion of a jump, the distance statistics of a move).
 */
class OutermostSlotHandlerTest {
    /** The mixins with the handlers of players, by the class each is applied to. */
    private static final Map<String, String> MIXINS = new LinkedHashMap<>(Map.of(
            "net/minecraft/world/entity/Entity", "PlayerSwapEntityMixin",
            "net/minecraft/world/entity/LivingEntity", "PlayerSwapLivingMixin",
            "net/minecraft/world/entity/player/Player", "PlayerSwapPlayerMixin",
            "net/minecraft/server/level/ServerPlayer", "PlayerSwapServerMixin",
            "net/minecraft/client/player/LocalPlayer", "PlayerSwapLocalMixin",
            "net/minecraft/client/player/RemotePlayer", "PlayerSwapRemoteMixin"));

    private static ClassNode read(String name) throws IOException {
        try (var in = OutermostSlotHandlerTest.class.getResourceAsStream("/" + name + ".class")) {
            var node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    /** The methods ({@code name} or {@code name+desc}) with a handler at the start that can take the method's place. */
    private static Set<String> handled(String mixin) throws IOException {
        Set<String> out = new TreeSet<>();
        for (MethodNode m : read("org/kylebeep/legacyconnector/mixin/" + mixin).methods) {
            if (m.visibleAnnotations == null) continue;
            for (AnnotationNode a : m.visibleAnnotations) {
                if (!a.desc.endsWith("/Inject;") || !a.values.contains("cancellable")) continue;
                for (Object target : (List<?>) a.values.get(a.values.indexOf("method") + 1)) out.add((String) target);
            }
        }
        return out;
    }

    private static boolean has(Set<String> handled, MethodNode m) {
        return handled.contains(m.name) || handled.contains(m.name + m.desc);
    }

    @Test
    void everyPlayerMethodThatAddsToAHandledOneHasAHandlerOfItsOwn() throws IOException {
        List<String> below = new ArrayList<>();
        int seen = 0;
        for (String name : MIXINS.keySet()) {
            ClassNode game = read(name);
            Set<String> own = handled(MIXINS.get(name));
            for (MethodNode m : game.methods) {
                boolean inherited = false;
                for (String above = game.superName; above != null && above.startsWith("net/minecraft/"); above = read(above).superName) {
                    if (MIXINS.containsKey(above) && has(handled(MIXINS.get(above)), m)) inherited = true;
                }
                if (!inherited) continue;
                boolean callsSuper = false;
                for (var insn : m.instructions) {
                    if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals(m.name) && call.desc.equals(m.desc)) callsSuper = true;
                }
                if (!callsSuper) continue;
                seen++;
                if (!has(own, m)) below.add(game.name.substring(game.name.lastIndexOf('/') + 1) + "." + m.name);
            }
        }
        assertTrue(seen > 8, "read the game's player classes: " + seen);
        assertEquals(List.of(), below);
    }
}
