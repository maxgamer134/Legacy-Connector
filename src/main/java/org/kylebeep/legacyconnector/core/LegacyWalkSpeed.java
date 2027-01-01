package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;

/**
 * A legacy mod's write of a player's walking speed. From 1.6 to 1.12 the server set the movement speed attribute's base to the abilities'
 * walking speed every tick, so the write made the player walk faster or slower; 1.21 only takes the field of view from it.
 */
public final class LegacyWalkSpeed {
    private LegacyWalkSpeed() {}

    /** {@code player} null: a set of abilities of a mod's own. */
    public static void set(Abilities abilities, Player player, float speed) {
        abilities.setWalkingSpeed(speed);
        if (player == null || player.level().isClientSide) return;
        var attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) ModBaseValues.set(attribute, speed);
    }
}
