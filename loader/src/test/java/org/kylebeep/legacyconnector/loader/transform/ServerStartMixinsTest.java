package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A 1.16.5 mixin that registers dimensions at the head of {@code MinecraftServer.loadLevel()} (Structure Gel 1.7.8's, shaped as the loader sees it) moves
 * onto the layer's stand-in, and every other mixin of the server stays there.
 */
class ServerStartMixinsTest {
    private static final String SERVER = "net/minecraft/server/MinecraftServer";
    private static final String STAND_IN = "org/kylebeep/legacyconnector/v1_16_5/world/ServerStart1165";
    private static final String CI = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
    private static final String SETTINGS = "net/minecraft/world/level/levelgen/WorldGenSettings";
    private static final String REGISTRY = "Lnet/minecraft/core/MappedRegistry;";

    private static MethodNode shadow(String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        return m;
    }

    private static MethodNode hook(String selector, String point, MethodInsnNode dimensions) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "initServer", CI, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "test/ServerMixin", "getWorldData", "()Lnet/minecraft/world/level/storage/WorldData;", false));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_19_2/migrate/RegistryOps1192", "worldGenSettings",
                "(Lnet/minecraft/world/level/storage/WorldData;)L" + SETTINGS + ";", false));
        if (dimensions != null) m.instructions.add(dimensions);
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 1;
        m.maxLocals = 2;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", point));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector)), "at", new ArrayList<>(List.of(at))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        return m;
    }

    private static MethodInsnNode redirected() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_16_5/world/Generators1165", "dimensions", "(L" + SETTINGS + ";)" + REGISTRY, false);
    }

    private static ClassNode mixin(MethodNode hook) {
        ClassNode node = new ClassNode();
        node.name = "test/ServerMixin";
        node.superName = "java/lang/Object";
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(SERVER)))));
        node.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        node.methods.add(hook);
        node.methods.add(shadow("getWorldData", "()Lnet/minecraft/world/level/storage/WorldData;"));
        node.methods.add(shadow("registryAccess", "()Lnet/minecraft/core/RegistryAccess;"));
        return node;
    }

    private static List<String> targetsAfter(ClassNode node, Map<String, String> srg) {
        ServerStartMixins.move(node, new Mixin1201.Stats(), srg);
        return Mixin1201.targetsOf(node);
    }

    @Test
    void aMixinThatOnlyRegistersDimensionsMovesWithItsHookAndShadows() {
        ClassNode node = mixin(hook("loadLevel()V", "HEAD", redirected()));
        MethodNode hook = node.methods.get(0);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(node, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.16.5"), st);
        assertEquals(List.of(STAND_IN), Mixin1201.targetsOf(node));
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertEquals(List.of(), st.dropped);
        assertTrue(node.methods.contains(hook));
        assertEquals(1, hook.visibleAnnotations.size());
        assertEquals(List.of("loadLevel()V"), hook.visibleAnnotations.get(0).values.get(1));
        for (String name : List.of("getWorldData", "registryAccess")) {
            assertTrue(node.methods.stream().anyMatch(m -> m.name.equals(name) && m.visibleAnnotations != null), name + " is still a shadow");
        }
    }

    @Test
    void theOldNamesAndTheUnredirectedCallAreKnownToo() {
        MethodInsnNode old = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, SETTINGS, "func_236224_e_", "()" + REGISTRY, false);
        ClassNode node = mixin(hook("func_240800_l__()V", "HEAD", old));
        node.methods.get(2).name = "func_244267_aX";
        assertEquals(List.of(STAND_IN), targetsAfter(node, Map.of("func_240800_l__", "loadLevel", "func_236224_e_", "dimensions", "func_244267_aX", "registryAccess")));
    }

    @Test
    void everyOtherMixinOfTheServerStays() {
        assertEquals(List.of(SERVER), targetsAfter(mixin(hook("loadLevel()V", "HEAD", null)), Map.of()), "it registers no dimension");
        assertEquals(List.of(SERVER), targetsAfter(mixin(hook("loadLevel()V", "TAIL", redirected())), Map.of()), "the levels are there by then");
        assertEquals(List.of(SERVER), targetsAfter(mixin(hook("createLevels", "HEAD", redirected())), Map.of()), "another method");
        List<Consumer<ClassNode>> needs = List.of(
                n -> n.methods.add(shadow("getPlayerList", "()Lnet/minecraft/server/players/PlayerList;")),
                n -> {
                    FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, "levels", "Ljava/util/Map;", null, null);
                    f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
                    n.fields.add(f);
                },
                n -> n.interfaces = new ArrayList<>(List.of("test/Duck")),
                n -> n.methods.get(0).instructions.insert(new TypeInsnNode(Opcodes.CHECKCAST, SERVER)),
                n -> {
                    MethodNode second = hook("tickServer", "HEAD", null);
                    second.name = "tick";
                    n.methods.add(second);
                });
        for (int i = 0; i < needs.size(); i++) {
            ClassNode node = mixin(hook("loadLevel()V", "HEAD", redirected()));
            needs.get(i).accept(node);
            assertEquals(List.of(SERVER), targetsAfter(node, Map.of()), "it needs the server (case " + i + ")");
        }
    }
}
