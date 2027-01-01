package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.commands.arguments.blocks.BlockPredicateArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemPredicateArgument;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldItemArguments1201;

/**
 * 1.18.2's command argument factories that took no arguments; 1.19 gave them a {@code CommandBuildContext} (item and block arguments read tags and
 * registries through it). The context is the one of the command registration in progress ({@link Commands1192}), else the running server's.
 */
public final class ContextArguments1182 {
    private ContextArguments1182() {}

    /** {@code ItemArgument.item()}. */
    public static ItemArgument item() {
        return OldItemArguments1201.item(Commands1192.context());
    }

    /** {@code ItemPredicateArgument.itemPredicate()}. */
    public static ItemPredicateArgument itemPredicate() {
        return OldItemArguments1201.itemPredicate(Commands1192.context());
    }

    /** {@code BlockStateArgument.block()}. */
    public static BlockStateArgument block() {
        return BlockStateArgument.block(Commands1192.context());
    }

    /** {@code BlockPredicateArgument.blockPredicate()}. */
    public static BlockPredicateArgument blockPredicate() {
        return BlockPredicateArgument.blockPredicate(Commands1192.context());
    }
}
