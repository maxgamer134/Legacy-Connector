package legacyconnector.v1_12_2.net.minecraft.world;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.kylebeep.legacyconnector.Allocated;

/** A 1.12.2 world that is only a table of block states: air where nothing was put. */
public class MapWorld1122 extends World {
    public Map<BlockPos, IBlockState> states;

    private MapWorld1122() {
        super((net.minecraft.world.level.Level) null);
    }

    public static MapWorld1122 empty() throws ReflectiveOperationException {
        var world = Allocated.of(MapWorld1122.class);
        world.states = new HashMap<>();
        return world;
    }

    public MapWorld1122 put(BlockPos pos, IBlockState state) {
        states.put(pos, state);
        return this;
    }

    @Override
    public IBlockState getBlockState(BlockPos pos) {
        IBlockState state = states.get(pos);
        return state == null ? Blocks.AIR.getDefaultState() : state;
    }

    @Override
    public boolean setBlockToAir(BlockPos pos) {
        return states.remove(pos) != null;
    }
}
