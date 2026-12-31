package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.transform.TranslatedForTests;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code super.use(...)} in an old mod's mixin: the code ends up in the game's class, and the parent it means is that class's. The mixin goes through the
 * loader's pass and then through the real Mixin.
 */
class SuperCallsInMixinTest implements Opcodes {
    private static final String TRAPDOOR = "net/minecraft/world/level/block/TrapDoorBlock", COPPER = "net/minecraft/world/level/block/WeatheringCopperTrapDoorBlock",
            PROJECTILE = "net/minecraft/world/entity/projectile/";
    private static final String USE = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;";
    private static final String CLONE = "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)"
            + "Lnet/minecraft/world/item/ItemStack;";

    private static ClassNode cls(String name, String parent) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = parent;
        return n;
    }

    private static void into(ClassNode mixin, String target) {
        mixin.access |= ACC_ABSTRACT;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        at.values = List.of("value", List.of(Type.getObjectType(target)));
        mixin.invisibleAnnotations = new java.util.ArrayList<>(List.of(at));
    }

    private static MethodNode callsSuper(ClassNode in, String name, String parents, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, in.superName, parents, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxStack = m.maxLocals = slot;
        in.methods.add(m);
        return m;
    }

    @Test
    void aMixinsSuperCallIsTheTargetsParent(@TempDir Path dir) throws Exception {
        ClassNode mixin = cls("testmod/mixins/PressMixin", TRAPDOOR);
        into(mixin, COPPER);
        ClassNode falls = cls("testmod/mixins/FallMixin", PROJECTILE + "ThrowableProjectile");
        into(falls, PROJECTILE + "ThrowableItemProjectile");
        callsSuper(falls, "getGravity", "getGravity", "()F");
        callsSuper(mixin, "use", "use", USE);
        callsSuper(mixin, "getCloneItemStack", "getCloneItemStack", CLONE);
        callsSuper(mixin, "testmod$press", "use", USE);
        ClassNode own = cls("testmod/OwnTrapdoor", COPPER);
        callsSuper(own, "use", "use", USE);
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        for (ClassNode n : List.of(mixin, falls, own)) {
            Path file = root.resolve(n.name + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, TranslatedForTests.bytes("1.20.1", n));
        }
        Files.writeString(root.resolve("testmod.json"), "{\"package\":\"testmod.mixins\",\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[\"PressMixin\",\"FallMixin\"]}");
        Path service = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(service.getParent());
        Files.writeString(service, FixtureMixinService.Properties.class.getName());
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dfixture.run=supers.MixedClicks\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, HurtRun.class.getName(), "testmod.json")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> hits = new TreeMap<>();
        for (Matcher h = Pattern.compile("HIT ([^=]+)=(.*)").matcher(out); h.find();) hits.put(h.group(1), h.group(2).trim());
        assertEquals(new TreeMap<>(Map.of("game1", "CONSUME true", "game2", "CONSUME false", "own1", "CONSUME true", "own2", "CONSUME false",
                "pick", "minecraft:copper_trapdoor", "press", "true", "fall", "0.03")), hits, out);
    }
}
