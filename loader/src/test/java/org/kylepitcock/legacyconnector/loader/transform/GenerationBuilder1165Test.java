package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.16.5 to 1.18.2's {@code BiomeGenerationSettingsBuilder} extended the game's {@code BiomeGenerationSettings.Builder} (Thermal Foundation hands
 * {@code event.getGeneration()} to its own {@code withApatiteOre(Builder)}); NeoForge's class of that name does not. The Forge class becomes the
 * layer's {@code GenerationSettingsBuilder1182}, a {@code Builder}, and the call rows of both owners still reach their helpers.
 */
class GenerationBuilder1165Test {
    private static final String FORGE = "net/minecraftforge/common/world/BiomeGenerationSettingsBuilder";
    private static final String LAYER = "org/kylepitcock/legacyconnector/v1_18_2/world/GenerationSettingsBuilder1182";
    private static final String BUILDER = "net/minecraft/world/level/biome/BiomeGenerationSettings$Builder";
    private static final String PLAIN = "net/minecraft/world/level/biome/BiomeGenerationSettings$PlainBuilder";
    private static final String STEP = "Lnet/minecraft/world/level/levelgen/GenerationStep$Decoration;";
    private static final String CONFIGURED = "Lnet/minecraft/world/level/levelgen/feature/ConfiguredFeature;";

    @Test
    void theForgeBuilderBecomesAGameBuilderForJarsBefore119() {
        for (String v : List.of("1.16.5", "1.17.1", "1.18.2")) assertEquals(LAYER, Forge1201Transformer.forgeClasses(v).get(FORGE), v);
        // Forge 1.19.2's builder is the biome modifier's own, which NeoForge keeps
        assertNull(Forge1201Transformer.forgeClasses("1.19.2").get(FORGE));
        List<String> ancestors = new Mc1201Hierarchy().minecraftAncestors(LAYER);
        assertTrue(ancestors.contains(BUILDER), ancestors.toString());
        assertTrue(ancestors.contains(PLAIN), ancestors.toString());
    }

    @Test
    void callsOnTheForgeBuilderAndTheGameBuilderReachTheHelpers() {
        MethodInsnNode onForge = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, LAYER, "addFeature", "(" + STEP + CONFIGURED + ")L" + BUILDER + ";", false);
        MethodInsnNode onGame = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, BUILDER, "addFeature", "(" + STEP + CONFIGURED + ")L" + BUILDER + ";", false);
        MethodInsnNode byIndexOnForge = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, LAYER, "addFeature", "(ILjava/util/function/Supplier;)L" + BUILDER + ";", false);
        MethodInsnNode byIndexOnGame = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, BUILDER, "addFeature", "(ILjava/util/function/Supplier;)L" + BUILDER + ";", false);
        MethodInsnNode structures = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, LAYER, "getStructures", "()Ljava/util/List;", false);
        // Forge 36/37's getFeatures listed Supplier<ConfiguredFeature>s: a 1.16/1.17 call reads the supplier view (1.18.2 jars, which skip stage A2, keep the call)
        MethodInsnNode features = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, LAYER, "getFeatures", "(" + STEP + ")Ljava/util/List;", false);
        // a 1.18.2 jar's call by holder: the rule of the game Builder applies to the layer class (its super)
        MethodInsnNode byHolder = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, LAYER, "addFeature", "(" + STEP + "Lnet/minecraft/core/Holder;)L" + BUILDER + ";", false);
        ClassNode node = new ClassNode();
        node.name = "x/Y";
        node.superName = "java/lang/Object";
        node.version = Opcodes.V17;
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()V", null, null);
        for (MethodInsnNode c : List.of(onForge, onGame, byIndexOnForge, byIndexOnGame, structures, features, byHolder)) m.instructions.add(c);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.16.5"));
        List<String> calls = new ArrayList<>();
        for (var insn : m.instructions) if (insn instanceof MethodInsnNode c) calls.add((c.getOpcode() == Opcodes.INVOKESTATIC ? "static " : "") + c.owner + "." + c.name + c.desc);
        String features1171 = "static org/kylepitcock/legacyconnector/v1_17_1/world/Features1171.addFeature";
        assertEquals(features1171 + "(L" + PLAIN + ";" + STEP + CONFIGURED + ")L" + BUILDER + ";", calls.get(0));
        assertEquals(calls.get(0), calls.get(1));
        assertEquals(features1171 + "(L" + PLAIN + ";ILjava/util/function/Supplier;)L" + BUILDER + ";", calls.get(2));
        assertEquals(calls.get(2), calls.get(3));
        assertEquals("static org/kylepitcock/legacyconnector/v1_17_1/world/structure/Structures1171.structures(L" + PLAIN + ";)Ljava/util/List;", calls.get(4));
        assertEquals("static " + LAYER + ".legacyFeatures(L" + LAYER + ";" + STEP + ")Ljava/util/List;", calls.get(5));
        assertEquals("static org/kylepitcock/legacyconnector/v1_19_2/migrate/Worldgen1192.addFeature(L" + BUILDER + ";" + STEP + "Lnet/minecraft/core/Holder;)L" + BUILDER + ";", calls.get(6));
    }
}
