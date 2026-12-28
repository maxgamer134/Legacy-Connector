package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * 1.17's {@code BlockPlacer}: how a random patch puts its block down (one block, a double plant, a column). 1.18 replaced it by the patch's own feature.
 * Stand-in of forward stage A2; the game's three placers encode by name, a mod's own placer by the name of the type it registered
 * ({@link BlockPlacerType1171}; one of no registered type works in code only).
 */
public abstract class BlockPlacer1171 {
    public static final Codec<BlockPlacer1171> CODEC = Codec.STRING.dispatch("type", BlockPlacer1171::typeName, BlockPlacer1171::codecOf);

    public abstract void place(LevelAccessor level, BlockPos pos, BlockState state, Random random);

    /** 1.16/1.17's {@code type()}: a mod's placer answers the type it registered; the game's three answer none (they encode by name). */
    protected BlockPlacerType1171<?> type() {
        return null;
    }

    String typeName() {
        net.minecraft.resources.Identifier key = BlockPlacerType1171.key(type());
        return key != null ? key.toString() : getClass().getName();
    }

    private static MapCodec<? extends BlockPlacer1171> codecOf(String type) {
        // data names the game's placers with their namespace (1.16/1.17 registered them under minecraft:)
        return switch (type.startsWith("minecraft:") ? type.substring("minecraft:".length()) : type) {
            case "simple_block_placer" -> MapCodec.unit(() -> SimpleBlockPlacer1171.INSTANCE);
            case "double_plant_placer" -> MapCodec.unit(() -> DoublePlantPlacer1171.INSTANCE);
            case "column_placer" -> RecordCodecBuilder.<ColumnPlacer1171>mapCodec(i -> i.group(IntProvider.NON_NEGATIVE_CODEC.fieldOf("size").forGetter(p -> p.size))
                    .apply(i, ColumnPlacer1171::new));
            default -> {
                BlockPlacerType1171<?> registered = BlockPlacerType1171.byName(type);
                if (registered != null) yield MapCodec.assumeMapUnsafe(registered.codec());
                yield MapCodec.<BlockPlacer1171>unit(() -> {
                    throw new IllegalStateException("1.17 block placer " + type + " (a mod's own, of no registered type) cannot be read from data");
                });
            }
        };
    }
}
