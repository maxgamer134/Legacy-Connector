package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The hooks for old mods' leaves, refused neighbour events and fluid sources, and for a step up beside a mod's slope, stand on calls the game's classes have, each once. */
class AskedPlaces1122MixinTest {
    private static int calls(ClassNode target, String method, String call) {
        int found = 0;
        for (var m : target.methods) {
            if (!m.name.equals(method)) continue;
            for (var in : m.instructions) if (in instanceof MethodInsnNode c && ("L" + c.owner + ";" + c.name + c.desc).equals(call)) found++;
        }
        return found;
    }

    private static int check(String mixin, String target) throws IOException {
        ClassNode hooks = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes("org/kylebeep/legacyconnector/mixin/" + mixin));
        ClassNode game = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes(target));
        assertEquals(List.of(target), InjectorTargetsKeepThisTest.targets(hooks).stream().map(t -> t.replace('.', '/')).toList());
        int checked = 0;
        for (var m : hooks.methods) {
            for (AnnotationNode a : InjectorTargetsKeepThisTest.annotations(m)) {
                Object method = InjectorTargetsKeepThisTest.value(a, "method");
                if (method == null) continue;
                String name = InjectorTargetsKeepThisTest.strings(method).get(0);
                assertTrue(game.methods.stream().anyMatch(g -> g.name.equals(name)), name);
                Object at = InjectorTargetsKeepThisTest.value(a, "at");
                if (at != null) {
                    var point = (AnnotationNode) (at instanceof List<?> l ? l.get(0) : at);
                    String call = (String) InjectorTargetsKeepThisTest.value(point, "target");
                    if (call != null) assertEquals(1, calls(game, name, call), call);
                }
                checked++;
            }
        }
        return checked;
    }

    /** What a mixin asks of the shapes with rules of their own. */
    private static List<String> ownBoxes(String mixin) throws IOException {
        ClassNode hooks = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes("org/kylebeep/legacyconnector/mixin/" + mixin));
        return hooks.methods.stream().flatMap(m -> java.util.Arrays.stream(m.instructions.toArray()))
                .filter(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals("org/kylebeep/legacyconnector/core/OwnBoxShape"))
                .map(i -> ((org.objectweb.asm.tree.MethodInsnNode) i).name).sorted().toList();
    }

    @Test
    void theCallsAreThere() throws IOException {
        assertEquals(1, check("LevelChunkFelledTreeMixin", "net/minecraft/world/level/chunk/LevelChunk"));
        assertEquals(1, check("EntityOwnBoxStepMixin", "net/minecraft/world/entity/Entity"));
        // the server's look at a player's move and the room for a pose, where a slope's bounds are no wall
        assertEquals(List.of("room", "touching"), ownBoxes("ServerMoveCollisions1122Mixin"));
        assertEquals(List.of("room"), ownBoxes("PlayerCollisions1122Mixin"));
        assertEquals(4, check("ClientPacketListenerToldPlacesMixin", "net/minecraft/client/multiplayer/ClientPacketListener"));
        assertEquals(1, check("FlowingFluidGap1122Mixin", "net/minecraft/world/level/material/FlowingFluid"));
    }
}
