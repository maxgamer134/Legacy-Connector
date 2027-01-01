package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The places in the game where 1.12.2 mods are asked, with the real Mixin: the method of the game calls the layer's. */
class AskedInTheGame1122MixinTest {
    @TempDir
    Path dir;

    private ClassNode applied(String mixin, String target) throws Exception {
        return applied("legacyconnector.mixins.json", "org.kylebeep.legacyconnector.mixin", mixin, target);
    }

    private ClassNode applied(String config, String folder, String mixin, String target) throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve(mixin + ".class");
        try (var in = FixtureMixinService.class.getResourceAsStream("/" + config)) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains('"' + mixin + '"'), mixin + " is not listed");
        }
        Files.writeString(root.resolve("asked.json"), "{\"package\":\"" + folder + "\",\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[\"" + mixin + "\"]}");
        FakePlayers1201MixinTest.run(dir, "apply-" + mixin, root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                made.toString(), "asked.json", target);
        var node = new ClassNode();
        new ClassReader(Files.readAllBytes(made)).accept(node, 0);
        return node;
    }

    private static long calls(ClassNode node, String method) {
        return node.methods.stream().filter(m -> m.name.equals(method)).flatMap(m -> java.util.stream.StreamSupport.stream(m.instructions.spliterator(), false))
                .filter(i -> i instanceof MethodInsnNode call && call.name.contains("legacyconnector$")).count();
    }

    @Test
    void thePotionWhoseNameAModTook() throws Exception {
        var potion = applied("PotionEffectsTaken1122Mixin", "net.minecraft.world.item.alchemy.Potion");
        assertEquals(1, calls(potion, "getEffects"));
        assertEquals(1, calls(potion, "hasInstantEffects"));
    }

    @Test
    void theNeighbourOfAFluid() throws Exception {
        assertEquals(1, calls(applied("LiquidFaceAsked1122Mixin", "net.minecraft.client.renderer.block.LiquidBlockRenderer"), "isFaceOccludedByNeighbor"));
    }

    /** The looks a mod's provider of the Overworld, the Nether or the End answers for. */
    @Test
    void theLooksOfAReplacedProvider() throws Exception {
        assertEquals(1, calls(applied("ProviderFogMixin", "net.minecraft.client.renderer.FogRenderer"), "setupColor"));
        assertEquals(1, calls(applied("ProviderFogPlacesMixin", "net.minecraft.client.renderer.LevelRenderer"), "renderLevel"));
        var effects = applied("ProviderSkyEffectsMixin", "net.minecraft.client.renderer.DimensionSpecialEffects");
        assertEquals(1, calls(effects, "getCloudHeight"));
        assertEquals(2, calls(effects, "getSunriseColor"));
    }

    /** The method as Embeddium 1.0.15 has it, in a class of its name. */
    @Test
    void theNeighbourOfAFluidUnderEmbeddium() throws Exception {
        String name = "org/embeddedt/embeddium/impl/render/chunk/compile/pipeline/FluidRenderer";
        var w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V21, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        var m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PRIVATE, "isSideExposed",
                "(Lnet/minecraft/world/level/BlockAndTintGetter;IIILnet/minecraft/core/Direction;F)Z", null, null);
        m.visitCode();
        m.visitInsn(org.objectweb.asm.Opcodes.ICONST_1);
        m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
        m.visitMaxs(1, 7);
        m.visitEnd();
        w.visitEnd();
        Path file = FakePlayers1201MixinTest.root(dir).resolve(name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, w.toByteArray());
        assertEquals(1, calls(applied("legacyconnector.embeddium.mixins.json", "org.kylebeep.legacyconnector.mixin.embeddium", "EmbeddiumFluidAskedMixin",
                name.replace('/', '.')), "isSideExposed"));
    }
}
