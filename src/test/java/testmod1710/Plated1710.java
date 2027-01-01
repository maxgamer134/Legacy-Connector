package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A mod's mob with armour of its own, which it wears itself. */
public class Plated1710 extends EntityCreature {
    public final List<Float> worn = new ArrayList<>();

    public Plated1710() {
        super((World) null);
    }

    @Override
    protected void damageArmor(float damage) {
        worn.add(damage);
    }

    @Override
    public int getTotalArmorValue() {
        return 10;
    }
}
