package legacyconnector.v1_7_10.net.minecraft.stats;

import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;

/** A statistic counted per item (crafted, used, broken, mined). */
public class StatCrafting extends StatBase {
    private final Item field_150960_a;

    public StatCrafting(String id, IChatComponent name, Item item) {
        super(id, name);
        this.field_150960_a = item;
    }

    /** With a name made when it is asked for: there is one per block and item of the pack. */
    StatCrafting(String id, java.util.function.Supplier<IChatComponent> name, Item item) {
        this(id, (IChatComponent) null, item);
        this.mcc$name = name;
    }

    private java.util.function.Supplier<IChatComponent> mcc$name;

    @Override
    protected IChatComponent mcc$plainName() {
        return mcc$name == null ? super.mcc$plainName() : mcc$name.get();
    }

    public Item func_150959_a() {
        return field_150960_a;
    }
}
