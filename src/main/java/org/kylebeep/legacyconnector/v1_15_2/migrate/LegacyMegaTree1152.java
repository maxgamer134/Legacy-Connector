package org.kylebeep.legacyconnector.v1_15_2.migrate;

/** 1.15's {@code MegaTreeConfiguration} (MCP {@code HugeTreeFeatureConfig}): two by two trunks; {@link TreeParts1152.Shape} gives it the shape of the feature that grows it. */
public class LegacyMegaTree1152 extends LegacySmallTree1152 {
    public final int heightInterval;
    public final int crownHeight;

    LegacyMegaTree1152(LegacyMegaTreeBuilder1152 b) {
        super(b);
        heightInterval = b.heightInterval;
        crownHeight = b.crownHeight;
    }

    /** 1.15's {@code deserialize(dynamic)} of the two by two trees; as {@link LegacySmallTree1152#deserialize} they are never read as data. */
    public static LegacyMegaTree1152 deserialize(com.mojang.serialization.Dynamic<?> data) {
        throw new IllegalArgumentException("a 1.15 tree configuration cannot be read from data");
    }

    /** Forge 31's {@code deserializeDarkOak(dynamic)}. */
    public static LegacyMegaTree1152 deserializeDarkOak(com.mojang.serialization.Dynamic<?> data) {
        return deserialize(data);
    }

    /** Forge 31's {@code deserializeSpruce(dynamic)}. */
    public static LegacyMegaTree1152 deserializeSpruce(com.mojang.serialization.Dynamic<?> data) {
        return deserialize(data);
    }

    /** Forge 31's {@code deserializeJungle(dynamic)}. */
    public static LegacyMegaTree1152 deserializeJungle(com.mojang.serialization.Dynamic<?> data) {
        return deserialize(data);
    }
}
