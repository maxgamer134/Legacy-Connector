package legacyconnector.v1_7_10.net.minecraft.server.management;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's chunk watchers noted a changed block at any height; a chunk holder of today throws outside the world, here -64..320. */
class MarkOutsideWorld1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static final int[] OUTSIDE = {-100, -65, 320, 1000}, INSIDE = {-64, 70, 319};

    private static List<BlockPos> inside(int x, int z) {
        var out = new ArrayList<BlockPos>();
        for (int y : INSIDE) out.add(new BlockPos(x, y, z));
        return out;
    }

    /** Records what a loaded chunk's holder is told. */
    private static final class Holder extends ChunkHolder {
        List<BlockPos> told;

        private Holder() {
            super(null, 0, null, null, null, null);
        }

        @Override
        public void blockChanged(BlockPos pos) {
            told.add(pos.immutable());
        }
    }

    @Test
    void theManagerMarksNothingOutsideTheWorld() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var manager = new PlayerManager(level);
        for (int y : OUTSIDE) manager.markBlockForUpdate(3, y, -5);
        assertEquals(List.of(), level.told);
        for (int y : INSIDE) manager.markBlockForUpdate(3, y, -5);
        assertEquals(inside(3, -5), level.told);
    }

    @Test
    void aChunkWatcherFlagsNothingOutsideTheWorld() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var holder = Allocated.of(Holder.class);
        holder.told = new ArrayList<>();
        level.holder = holder;
        var watcher = new PlayerManager(level).getOrCreateChunkWatcher(0, -1, false);
        for (int y : OUTSIDE) watcher.flagChunkForUpdate(3, y, 11);
        assertEquals(List.of(), holder.told);
        for (int y : INSIDE) watcher.flagChunkForUpdate(3, y, 11);
        assertEquals(inside(3, -5), holder.told);
    }
}
