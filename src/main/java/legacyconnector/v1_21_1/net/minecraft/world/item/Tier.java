package legacyconnector.v1_21_1.net.minecraft.world.item;

import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

/** The tool material of Minecraft 1.21.1 and older. */
public interface Tier {
    int getUses();

    float getSpeed();

    float getAttackDamageBonus();

    TagKey<Block> getIncorrectBlocksForDrops();

    int getEnchantmentValue();

    Ingredient getRepairIngredient();

    default Tool createToolProperties(TagKey<Block> mineable) {
        HolderGetter<Block> blocks = BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK);
        return new Tool(List.of(Tool.Rule.deniesDrops(blocks.getOrThrow(getIncorrectBlocksForDrops())),
                Tool.Rule.minesAndDrops(blocks.getOrThrow(mineable), getSpeed())), 1.0f, 1, true);
    }
}
