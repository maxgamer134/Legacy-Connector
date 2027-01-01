package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * Minecraft 1.18.2's {@code JigsawConfiguration} (start pool and depth of a jigsaw structure; 1.19 moved both into {@code JigsawStructure}). A class,
 * not a record, as in 1.18.2: mods extend it.
 */
public class JigsawConfiguration1182 implements FeatureConfiguration {
    /**
     * 1.16 to 1.18 allowed 0 to 7 in a data file only. A structure a mod registered in code was never read from one and may go deeper, and the layer hands it to
     * 1.21.1 as data: the depth is written and read as the mod gave it.
     */
    static final Codec<Integer> DEPTH = net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT;

    public static final Codec<JigsawConfiguration1182> CODEC = RecordCodecBuilder.create(i -> i.group(
            StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(JigsawConfiguration1182::startPool),
            DEPTH.fieldOf("size").forGetter(JigsawConfiguration1182::maxDepth)
    ).apply(i, JigsawConfiguration1182::new));

    private volatile Holder<StructureTemplatePool> startPool;
    /** 1.16's start pool supplier, read on first use as 1.16 read it at placement (the pool may be registered after the configuration is made). */
    private final java.util.function.Supplier<StructureTemplatePool> pending;
    private final int maxDepth;

    public JigsawConfiguration1182(Holder<StructureTemplatePool> startPool, int maxDepth) {
        this.startPool = startPool;
        this.pending = null;
        this.maxDepth = maxDepth;
    }

    /**
     * 1.16's {@code VillageConfig(Supplier<JigsawPattern>, int)}, which 1.16 mods' own configurations call as their super constructor (Pixelmon 9's
     * gym, shrine and den configurations). Without it their structure class could not initialize.
     */
    public JigsawConfiguration1182(java.util.function.Supplier<StructureTemplatePool> startPool, int maxDepth) {
        this.startPool = null;
        this.pending = startPool;
        this.maxDepth = maxDepth;
    }

    public int maxDepth() {
        return maxDepth;
    }

    public Holder<StructureTemplatePool> startPool() {
        Holder<StructureTemplatePool> h = startPool;
        if (h == null && pending != null) startPool = h = org.kylebeep.legacyconnector.v1_16_5.world.RegistrySuppliers1165.holder(pending);
        return h;
    }
}
