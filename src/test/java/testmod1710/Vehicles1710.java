package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartEmpty;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A mod's cart, boat and explosive that add nothing of their own. */
public final class Vehicles1710 {
    private Vehicles1710() {}

    public static class Cart extends EntityMinecartEmpty {
        public Cart(World world) {
            super(world);
        }
    }

    public static class Raft extends EntityBoat {
        public Raft(World world) {
            super(world);
        }
    }

    public static class Charge extends EntityTNTPrimed {
        public Charge(World world) {
            super(world);
        }
    }
}
