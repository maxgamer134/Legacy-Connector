package org.kylepitcock.legacyconnector.v1_17_1.world;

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
 * Stand-in of forward stage A2; the game's three placers encode by name, a mod's own placer does not encode (its patch works in code only).
 */
public abstract class BlockPlacer1171 {
    public static final Codec<BlockPlacer1171> CODEC = Codec.STRING.dispatch("type", BlockPlacer1171::typeName, BlockPlacer1171::codecOf);

    public abstract void place(LevelAccessor level, BlockPos pos, BlockState state, Random random);

    String typeName() {
        return getClass().getName();
    }

    private static MapCodec<? extends BlockPlacer1171> codecOf(String type) {
        // data names the game's placers with their namespace (1.16/1.17 registered them under minecraft:)
        return switch (type.startsWith("minecraft:") ? type.substring("minecraft:".length()) : type) {
            case "simple_block_placer" -> MapCodec.unit(() -> SimpleBlockPlacer1171.INSTANCE);
            case "double_plant_placer" -> MapCodec.unit(() -> DoublePlantPlacer1171.INSTANCE);
            case "column_placer" -> RecordCodecBuilder.<ColumnPlacer1171>mapCodec(i -> i.group(IntProvider.NON_NEGATIVE_CODEC.fieldOf("size").forGetter(p -> p.size))
                    .apply(i, ColumnPlacer1171::new));
            default -> MapCodec.<BlockPlacer1171>unit(() -> {
                throw new IllegalStateException("1.17 block placer " + type + " (a mod's own) cannot be read from data");
            });
        };
    }
}
