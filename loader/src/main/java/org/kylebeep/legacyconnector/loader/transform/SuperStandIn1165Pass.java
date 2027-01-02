package org.kylebeep.legacyconnector.loader.transform;

import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forward stage A1 (1.16.5 to 1.17.1): a mod class extending a game class whose 1.16 constructor 1.17 removed. A table row can turn a
 * {@code new X(...)} into a factory call, but a subclass's {@code super(...)} needs a super class that still has the constructor, so such a class
 * extends the class below that has it (the game's own concrete class, or a layer stand-in): {@code Framebuffer(w, h, useDepth, onMac)} is
 * {@code TextureTarget}'s (1.17 split the concrete framebuffer off the abstract {@code RenderTarget}); {@code RenderState.TextureState()} (a shard
 * binding no texture) is the layer's {@code TextureStateShard1165}. A class that became final is handled the same way: Forge 36's
 * {@code ModFileScanData.AnnotationData} is a final record now, so a subclass extends the layer's {@code AnnotationData1165}. The super calls (constructor and methods) follow. Only a class whose own
 * constructor calls the removed one moves; other uses of the type stay the game's. Names are the host's.
 */
final class SuperStandIn1165Pass {
    static final String ANNOTATION_DATA = "net/neoforged/neoforgespi/language/ModFileScanData$AnnotationData";

    /**
     * A game class, the 1.16 constructor descriptor 1.17 removed (or that of a class that cannot be extended any more), and the class below it that
     * declares that constructor.
     */
    record Rebase(String from, String ctorDesc, String to) {}

    static final Map<String, Rebase> REBASES = rebases(
            "com/mojang/blaze3d/pipeline/RenderTarget",
            new Rebase("com/mojang/blaze3d/pipeline/RenderTarget", "(IIZZ)V", "com/mojang/blaze3d/pipeline/TextureTarget"),
            "net/minecraft/client/renderer/RenderStateShard$TextureStateShard",
            new Rebase("net/minecraft/client/renderer/RenderStateShard$TextureStateShard", "()V",
                    "org/kylebeep/legacyconnector/v1_16_5/client/TextureStateShard1165"),
            // MutableBoundingBox(minX, minZ, maxX, maxZ): a column box of every 1.16 height (a mod's own box class, a chunk region's)
            "net/minecraft/world/level/levelgen/structure/BoundingBox",
            new Rebase("net/minecraft/world/level/levelgen/structure/BoundingBox", "(IIII)V", "org/kylebeep/legacyconnector/v1_16_5/world/BoundingBox1165"),
            // Forge 36's ModFileScanData.AnnotationData, a plain class: a record since Forge 37, final in NeoForge (the constructor is the same, the class
            // cannot be extended any more), so a mod's subclass extends the layer's copy of the old class
            // CauldronBlock(properties): 1.16's cauldron had the level 0..3 in its own states; a mod's cauldron sets it in its constructor
            "net/minecraft/world/level/block/CauldronBlock",
            new Rebase("net/minecraft/world/level/block/CauldronBlock", "(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V",
                    "org/kylebeep/legacyconnector/v1_16_5/migrate/Cauldron1165"),
            // Biome(builder), 1.14/1.15's constructor for a mod's own biome class (1.16 made biomes data)
            "net/minecraft/world/level/biome/Biome",
            new Rebase("net/minecraft/world/level/biome/Biome", "(Lnet/minecraft/world/level/biome/Biome$BiomeBuilder;)V",
                    "org/kylebeep/legacyconnector/v1_15_2/migrate/LegacyBiome1152"),
            // ChunkGenerator(level, biomeSource, settings) and BiomeSource(Set<Biome>), 1.15's constructors: the stand-ins have 1.15's generation steps
            "net/minecraft/world/level/chunk/ChunkGenerator",
            new Rebase("net/minecraft/world/level/chunk/ChunkGenerator", "(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/level/biome/BiomeSource;"
                    + "Lorg/kylebeep/legacyconnector/v1_15_2/world/LegacyGeneratorSettings1152;)V", "org/kylebeep/legacyconnector/v1_15_2/world/LegacyChunkGenerator1152"),
            "net/minecraft/world/level/biome/BiomeSource",
            new Rebase("net/minecraft/world/level/biome/BiomeSource", "(Ljava/util/Set;)V", "org/kylebeep/legacyconnector/v1_15_2/world/LegacyBiomeSource1152"),
            ANNOTATION_DATA,
            new Rebase(ANNOTATION_DATA, "(Lorg/objectweb/asm/Type;Ljava/lang/annotation/ElementType;Lorg/objectweb/asm/Type;Ljava/lang/String;Ljava/util/Map;)V",
                    "org/kylebeep/legacyconnector/v1_16_5/migrate/AnnotationData1165"));

    /** 1.14.4's {@code super()} of a biome source (1.15 took the biomes). Later versions have such a constructor again, so only for a 1.14.4 class. */
    private static final Rebase BIOME_SOURCE_1144 = new Rebase("net/minecraft/world/level/biome/BiomeSource", "()V",
            "org/kylebeep/legacyconnector/v1_15_2/world/LegacyBiomeSource1152");

    private static Map<String, Rebase> rebases(Object... pairs) {
        Map<String, Rebase> map = new java.util.HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Rebase) pairs[i + 1]);
        return Map.copyOf(map);
    }

    /** 1.14.4 to 1.20.1's {@code super(minecraft, width, height, top, bottom, itemHeight)} of a mod's own options list: the same in every one of them. */
    private static final Rebase OPTIONS_LIST = new Rebase("net/minecraft/client/gui/components/OptionsList", "(Lnet/minecraft/client/Minecraft;IIIII)V",
            "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyOptionsList1192");

    private SuperStandIn1165Pass() {}

    /** The rebases whose constructor every version up to 1.20.1 has, for a class of any of them. */
    static int applyAllVersions(ClassNode node) {
        return OPTIONS_LIST.from().equals(node.superName) ? rebase(node, OPTIONS_LIST) : 0;
    }

    static int apply(ClassNode node) {
        return apply(node, false);
    }

    static int apply(ClassNode node, boolean from1144) {
        Rebase r = node.superName == null ? null : from1144 && node.superName.equals(BIOME_SOURCE_1144.from()) ? BIOME_SOURCE_1144 : REBASES.get(node.superName);
        return r == null ? 0 : rebase(node, r);
    }

    private static int rebase(ClassNode node, Rebase r) {
        if (!callsRemovedConstructor(node, r)) return 0;
        node.superName = r.to();
        if (node.signature != null) node.signature = node.signature.replace("L" + r.from() + ";", "L" + r.to() + ";");
        int n = 1;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(r.from())) {
                    call.owner = r.to();
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean callsRemovedConstructor(ClassNode node, Rebase r) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(r.from())
                        && call.name.equals("<init>") && call.desc.equals(r.ctorDesc())) return true;
            }
        }
        return false;
    }
}
