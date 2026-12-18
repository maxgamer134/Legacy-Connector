package org.kylepitcock.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * 1.17's {@code RandomPatchConfiguration}: a block (from a state provider) put down {@code tries} times around the position by a block placer, on the
 * blocks the white and black lists allow. 1.18 turned the patch into a placed feature; a 1.17 mod builds and reads this form (its fields are public), so it
 * is a stand-in of forward stage A2, run by {@link RandomPatchFeature1171}.
 */
public class RandomPatchConfiguration1171 implements FeatureConfiguration {
    /** A whitelist entry: a block id (1.17), or a block state as 1.16 wrote it (its block counts). */
    private static final Codec<Block> WHITELIST_ENTRY = Codec.either(BuiltInRegistries.BLOCK.byNameCodec(), BlockState.CODEC)
            .xmap(e -> e.map(b -> b, BlockState::getBlock), com.mojang.datafixers.util.Either::left);

    public static final Codec<RandomPatchConfiguration1171> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("state_provider").forGetter(c -> c.stateProvider),
            BlockPlacer1171.CODEC.fieldOf("block_placer").forGetter(c -> c.blockPlacer),
            WHITELIST_ENTRY.listOf().fieldOf("whitelist").forGetter(c -> new ArrayList<>(c.whitelist)),
            BlockState.CODEC.listOf().fieldOf("blacklist").forGetter(c -> new ArrayList<>(c.blacklist)),
            Codec.INT.fieldOf("tries").orElse(128).forGetter(c -> c.tries),
            Codec.INT.fieldOf("xspread").orElse(7).forGetter(c -> c.xspread),
            Codec.INT.fieldOf("yspread").orElse(3).forGetter(c -> c.yspread),
            Codec.INT.fieldOf("zspread").orElse(7).forGetter(c -> c.zspread),
            Codec.BOOL.fieldOf("can_replace").orElse(false).forGetter(c -> c.canReplace),
            Codec.BOOL.fieldOf("project").orElse(true).forGetter(c -> c.project),
            Codec.BOOL.fieldOf("need_water").orElse(false).forGetter(c -> c.needWater))
            .apply(i, (s, p, w, b, t, x, y, z, r, pr, nw) -> new RandomPatchConfiguration1171(s, p, new HashSet<>(w), new HashSet<>(b), t, x, y, z, r, pr, nw)));

    public final BlockStateProvider stateProvider;
    public final BlockPlacer1171 blockPlacer;
    public final Set<Block> whitelist;
    public final Set<BlockState> blacklist;
    public final int tries;
    public final int xspread;
    public final int yspread;
    public final int zspread;
    public final boolean canReplace;
    public final boolean project;
    public final boolean needWater;

    public RandomPatchConfiguration1171(BlockStateProvider stateProvider, BlockPlacer1171 blockPlacer, Set<Block> whitelist, Set<BlockState> blacklist, int tries,
            int xspread, int yspread, int zspread, boolean canReplace, boolean project, boolean needWater) {
        this.stateProvider = stateProvider;
        this.blockPlacer = blockPlacer;
        this.whitelist = whitelist;
        this.blacklist = blacklist;
        this.tries = tries;
        this.xspread = xspread;
        this.yspread = yspread;
        this.zspread = zspread;
        this.canReplace = canReplace;
        this.project = project;
        this.needWater = needWater;
    }

    /** 1.17's {@code RandomPatchConfiguration.GrassConfigurationBuilder}, with 1.17's defaults. */
    public static class GrassConfigurationBuilder {
        private final BlockStateProvider stateProvider;
        private final BlockPlacer1171 blockPlacer;
        private Set<Block> whitelist = Set.of();
        private Set<BlockState> blacklist = Set.of();
        private int tries = 64;
        private int xspread = 7;
        private int yspread = 3;
        private int zspread = 7;
        private boolean canReplace;
        private boolean project = true;
        private boolean needWater;

        public GrassConfigurationBuilder(BlockStateProvider stateProvider, BlockPlacer1171 blockPlacer) {
            this.stateProvider = stateProvider;
            this.blockPlacer = blockPlacer;
        }

        public GrassConfigurationBuilder whitelist(Set<Block> whitelist) {
            this.whitelist = whitelist;
            return this;
        }

        public GrassConfigurationBuilder blacklist(Set<BlockState> blacklist) {
            this.blacklist = blacklist;
            return this;
        }

        public GrassConfigurationBuilder tries(int tries) {
            this.tries = tries;
            return this;
        }

        public GrassConfigurationBuilder xspread(int xspread) {
            this.xspread = xspread;
            return this;
        }

        public GrassConfigurationBuilder yspread(int yspread) {
            this.yspread = yspread;
            return this;
        }

        public GrassConfigurationBuilder zspread(int zspread) {
            this.zspread = zspread;
            return this;
        }

        public GrassConfigurationBuilder canReplace() {
            this.canReplace = true;
            return this;
        }

        public GrassConfigurationBuilder noProjection() {
            this.project = false;
            return this;
        }

        public GrassConfigurationBuilder needWater() {
            this.needWater = true;
            return this;
        }

        public RandomPatchConfiguration1171 build() {
            return new RandomPatchConfiguration1171(stateProvider, blockPlacer, whitelist, blacklist, tries, xspread, yspread, zspread, canReplace, project, needWater);
        }
    }
}
