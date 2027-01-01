package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.Explosion;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** An explosion that says itself who is behind it. */
public final class Blast1710 extends Explosion {
    public EntityLivingBase by;

    public Blast1710(World world, float size) {
        super(world, null, 1, 2, 3, size);
    }

    @Override
    public EntityLivingBase getExplosivePlacedBy() {
        return by;
    }
}
