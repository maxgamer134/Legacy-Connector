package legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.RandomValueRange;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;

/** 1.12.2 loot function: sets the stack size to a random value of the range. */
public class SetCount extends LootFunction {
    private final RandomValueRange countRange;

    public SetCount(LootCondition[] conditions, RandomValueRange countRange) {
        super(conditions);
        this.countRange = countRange;
    }

    /** What the game wrote of it into a table's JSON. */
    public void mcc$write(com.google.gson.JsonObject json, com.google.gson.JsonSerializationContext context) {
        json.add("count", context.serialize(countRange));
    }

    @Override
    public ItemStack apply(ItemStack stack, Random rand, LootContext context) {
        stack.setCount(countRange.generateInt(rand));
        return stack;
    }
}
