package legacyconnector.v1_12_2.net.minecraftforge.server.permission.context;

import com.google.common.base.Preconditions;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A context of a world without a player. */
public class WorldContext extends Context {
    private final World world;

    public WorldContext(World w) {
        this.world = Preconditions.checkNotNull(w, "World can't be null in WorldContext!");
    }

    @Override
    public World getWorld() {
        return world;
    }
}
