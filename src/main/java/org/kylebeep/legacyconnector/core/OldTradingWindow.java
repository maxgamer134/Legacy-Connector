package org.kylebeep.legacyconnector.core;

/**
 * Where the trading window of 1.7.10 to 1.12.2 had its slots (176 wide, one trade at a time; the same in both). The game's own window is wider and has them
 * further to the right, so an old screen drawn over the game's menu moves them while it is open.
 */
public final class OldTradingWindow {
    private static final int[] TRADE_X = {36, 62, 120};
    /** Two payments, the result, then the player's 36. */
    public static final int SLOTS = 39;

    private OldTradingWindow() {}

    public static int x(int slot) {
        return slot < 3 ? TRADE_X[slot] : 8 + (slot - 3) % 9 * 18;
    }

    public static int y(int slot) {
        return slot < 3 ? 53 : slot < 30 ? 84 + (slot - 3) / 9 * 18 : 142;
    }
}
