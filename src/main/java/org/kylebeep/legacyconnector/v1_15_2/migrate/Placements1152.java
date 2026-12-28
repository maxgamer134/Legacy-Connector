package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The placements of 1.13 to 1.15's decorators that no 1.21.1 placement modifier makes ({@link LegacyDecorator1152} puts them together with the game's). */
public final class Placements1152 {
    private Placements1152() {}

    public static final PlacementModifierType<Headroom> HEADROOM = () -> Headroom.CODEC;
    public static final PlacementModifierType<DarkOakSpots> DARK_OAK_SPOTS = () -> DarkOakSpots.CODEC;

    public static void register(DeferredRegister<PlacementModifierType<?>> types) {
        types.register("headroom_1152", () -> HEADROOM);
        types.register("dark_oak_spots_1152", () -> DARK_OAK_SPOTS);
    }

    /**
     * {@code y = nextInt(height * factor + above)}, the height being the heightmap's: {@code _DOUBLE} is factor 2, {@code _32} is 32 above. Most tries end
     * in the ground or in the air, which is how the old game (and a mod that chose its count for it) made such plants rare; at a height of 64 one try in
     * 128 or in 96 hits the surface.
     * <p>The old world started at 0 and so did the draw. It still does over ground above 0; ground at 0 or below (a flat world of today, a deep hole),
     * which the old game never had, is counted from the world's bottom, so a flat world gets the old flat world's draw. A column without ground has the
     * height of the bottom and gives none for {@code _DOUBLE}, as before.
     */
    public static final class Headroom extends PlacementModifier {
        static final MapCodec<Headroom> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Heightmap.Types.CODEC.fieldOf("heightmap").forGetter(h -> h.heightmap),
                Codec.INT.fieldOf("factor").forGetter(h -> h.factor),
                Codec.INT.fieldOf("above").forGetter(h -> h.above)).apply(i, Headroom::new));
        private final Heightmap.Types heightmap;
        private final int factor;
        private final int above;

        public Headroom(Heightmap.Types heightmap, int factor, int above) {
            this.heightmap = heightmap;
            this.factor = factor;
            this.above = above;
        }

        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            int bottom = context.getLevel().getMinY(), height = context.getHeight(heightmap, pos.getX(), pos.getZ());
            int from = from(height, bottom), bound = bound(height, from);
            return bound <= 0 ? Stream.empty() : Stream.of(pos.atY(from + random.nextInt(bound)));
        }

        /** The height the draw starts at. */
        public static int from(int height, int bottom) {
            return height > 0 && bottom <= 0 ? 0 : bottom;
        }

        /** How many heights it draws from; none when 0 or less. */
        int bound(int height, int from) {
            return (height - from) * factor + above;
        }

        @Override
        public PlacementModifierType<?> type() {
            return HEADROOM;
        }
    }

    /** {@code DARK_OAK_TREE}: one spot in each of the chunk's sixteen squares of 4x4, {@code square * 4 + 1 + nextInt(3)} along both axes. */
    public static final class DarkOakSpots extends PlacementModifier {
        public static final DarkOakSpots INSTANCE = new DarkOakSpots();
        static final MapCodec<DarkOakSpots> CODEC = MapCodec.unit(() -> INSTANCE);

        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            return spots(random, pos).stream();
        }

        static List<BlockPos> spots(RandomSource random, BlockPos pos) {
            List<BlockPos> out = new ArrayList<>(16);
            for (int i = 0; i < 16; i++) {
                int x = i / 4 * 4 + 1 + random.nextInt(3), z = i % 4 * 4 + 1 + random.nextInt(3);
                out.add(pos.offset(x, 0, z));
            }
            return out;
        }

        @Override
        public PlacementModifierType<?> type() {
            return DARK_OAK_SPOTS;
        }
    }
}
