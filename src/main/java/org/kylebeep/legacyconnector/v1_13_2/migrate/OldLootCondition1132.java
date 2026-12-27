package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.Random;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Loot1152;

/**
 * A 1.13.2 {@code LootCondition} written as a lambda: the interface had {@code testCondition(random, context)} alone (forward/1.13.2/lib-lambdas.tsv makes the
 * lambda an instance of this one). Asked for its type, which happens when a table is written, it answers as a condition class of a mod does: 1.13.2 could not
 * write a condition without a serializer either.
 */
public interface OldLootCondition1132 extends LootItemCondition {
    boolean func_186618_a(Random random, LootContext context);

    @Override
    default boolean test(LootContext context) {
        return func_186618_a(Calls1132.random(context), context);
    }

    @Override
    default LootItemConditionType getType() {
        return Loot1152.conditionType(this);
    }
}
