package org.kylebeep.legacyconnector.core.client;

/**
 * A sound that runs, unheard, while the game's master volume is zero. The game does not start one then and ends those that play; a source of the old sound
 * library ran on at volume zero, and mods ask it whether it still plays.
 */
public interface PlaysWhenMuted {
}
