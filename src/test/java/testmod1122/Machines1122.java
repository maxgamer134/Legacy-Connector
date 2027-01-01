package testmod1122;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A machine of many blocks. When the chunk of one of its parts goes, the others wait here until the next tick, look at what is still there and join again. */
public final class Machines1122 {
    private Machines1122() {}

    public static final class Part extends TileEntity {
        /** The machine it belongs to. A part joins when it is placed or loaded, or from the list of those without one. */
        public Object machine;
    }

    /** One that is not found any more is forgotten: if it is loaded again, it joins then. */
    public static void join(Set<Part> alone, World world) {
        for (Part part : new HashSet<>(alone)) {
            alone.remove(part);
            var chunk = world.getChunkProvider().getLoadedChunk(part.getPos().getX() >> 4, part.getPos().getZ() >> 4);
            if (chunk == null || !chunk.isLoaded() || part.isInvalid()) continue;
            if (world.getTileEntity(part.getPos()) != part) continue;
            part.machine = new Object();
        }
    }
}
