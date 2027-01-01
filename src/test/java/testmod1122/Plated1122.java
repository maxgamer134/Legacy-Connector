package testmod1122;

import java.util.ArrayList;
import java.util.List;

/** A mod's mob with armour of its own, which it wears itself. */
public class Plated1122 extends Guard1122 {
    public final List<Float> worn = new ArrayList<>();

    @Override
    protected void damageArmor(float damage) {
        worn.add(damage);
    }
}
