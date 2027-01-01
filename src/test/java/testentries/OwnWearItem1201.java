package testentries;

import java.util.function.Consumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A Forge item that keeps its own durability: it says itself that it broke, to the entity's callback, takes its stack away, and takes no wear of the game's. */
public class OwnWearItem1201 extends Item {
    public OwnWearItem1201() {
        super(new Properties());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<Item> onBroken) {
        ((Consumer) onBroken).accept(entity);
        if (amount > 1) stack.shrink(1);
        return 0;
    }
}
