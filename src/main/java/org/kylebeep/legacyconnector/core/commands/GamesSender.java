package org.kylebeep.legacyconnector.core.commands;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.BaseCommandBlock;
import net.minecraft.world.level.GameRules;

/** A sender the layer made for a source of the game that is no entity: the console, a remote console, a command block, a function. What it is told, the game shows. */
public interface GamesSender {
    CommandSourceStack source();

    /** Whether it hears of a success, by the old rule: a command block by its own setting, the server always, the others by the game rule. */
    default boolean told(GameRules rules) {
        var to = source().source;
        return to instanceof BaseCommandBlock block ? block.isTrackOutput() : to instanceof MinecraftServer || rules.getBoolean(GameRules.RULE_SENDCOMMANDFEEDBACK);
    }
}
