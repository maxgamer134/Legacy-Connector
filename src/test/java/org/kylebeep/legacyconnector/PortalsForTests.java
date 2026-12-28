package org.kylebeep.legacyconnector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.util.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.PortalForcer;

/** A nether of blocks with a list of its portals and a builder that puts one where the test says. */
public final class PortalsForTests {
    private PortalsForTests() {}

    public static BlocksLevel nether() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level, Level.class, "dimension", Level.NETHER);
        var places = Allocated.of(Places.class);
        places.portals = new ArrayList<>();
        level.places = places;
        level.builder = new Builder(level);
        return level;
    }

    /** A portal two wide and three high in its frame, whose lowest corner is the position; the game's list knows it. */
    public static void portal(BlocksLevel level, BlockPos corner, Direction.Axis axis) {
        frame(level, corner, axis);
        for (int i = 0; i < 2; i++) for (int j = 0; j < 3; j++) places(level).portals.add(corner.relative(axis, i).above(j));
    }

    static void frame(BlocksLevel level, BlockPos corner, Direction.Axis axis) {
        for (int i = -1; i < 3; i++) {
            for (int j = -1; j < 4; j++) {
                boolean inside = i >= 0 && i < 2 && j >= 0 && j < 3;
                level.put(corner.relative(axis, i).above(j), inside ? Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis)
                        : Blocks.OBSIDIAN.defaultBlockState());
            }
        }
    }

    public static Places places(BlocksLevel level) {
        return (Places) level.places;
    }

    public static Builder builder(BlocksLevel level) {
        return (Builder) level.builder;
    }

    public static final class Places extends PoiManager {
        public List<BlockPos> portals;
        public int searches;

        private Places() {
            super(null, null, null, false, null, null, null);
        }

        @Override
        public void ensureLoadedAndValid(LevelReader level, BlockPos pos, int radius) {}

        @Override
        public Stream<PoiRecord> getInSquare(Predicate<Holder<PoiType>> wanted, BlockPos pos, int distance, Occupancy status) {
            searches++;
            var type = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolderOrThrow(PoiTypes.NETHER_PORTAL);
            if (!wanted.test(type)) return Stream.empty();
            return portals.stream().filter(p -> Math.abs(p.getX() - pos.getX()) <= distance && Math.abs(p.getZ() - pos.getZ()) <= distance)
                    .map(p -> new PoiRecord(p, type, () -> {}));
        }
    }

    public static final class Builder extends PortalForcer {
        private final BlocksLevel in;
        /** Where the next one goes; null: there is no room. */
        public BlockPos next = new BlockPos(3, 70, 3);
        public int built;

        Builder(BlocksLevel level) {
            super(level);
            in = level;
        }

        /** As in the game, the list does not know the new portal yet. */
        @Override
        public Optional<BlockUtil.FoundRectangle> createPortal(BlockPos pos, Direction.Axis axis) {
            if (next == null) return Optional.empty();
            built++;
            frame(in, next, axis);
            return Optional.of(new BlockUtil.FoundRectangle(next, 2, 3));
        }
    }
}
