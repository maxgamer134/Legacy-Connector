package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.world.Explosion;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** An explosion that says itself who is behind it. */
public final class Blast1122 extends Explosion {
    public EntityLivingBase by;

    public Blast1122(World world, float size) {
        super(world, null, 1, 2, 3, size, false, true);
    }

    @Override
    public EntityLivingBase getExplosivePlacedBy() {
        return by;
    }
}
