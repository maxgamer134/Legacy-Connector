package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * 1.14's and 1.15's {@code VillageConfiguration}: the pool a village starts from, by name, and its depth. 1.16 replaced it by the jigsaw configuration,
 * which holds the pool itself. Mods configure the vanilla village with it, and their own jigsaw structures.
 */
public class VillageConfiguration1152 implements FeatureConfiguration {
    public static final Codec<VillageConfiguration1152> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("start_pool").orElse("").forGetter(c -> c.startPool.toString()),
            Codec.INT.fieldOf("size").orElse(6).forGetter(c -> c.size)
    ).apply(i, VillageConfiguration1152::new));

    public final Identifier startPool;
    public final int size;

    public VillageConfiguration1152(String startPool, int size) {
        this.startPool = Identifier.parse(startPool);
        this.size = size;
    }

    public static VillageConfiguration1152 deserialize(Dynamic<?> dynamic) {
        return CODEC.parse(dynamic).getOrThrow(IllegalArgumentException::new);
    }
}
