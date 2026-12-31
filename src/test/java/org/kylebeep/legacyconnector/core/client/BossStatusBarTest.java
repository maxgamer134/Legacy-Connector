package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import org.junit.jupiter.api.Test;

class BossStatusBarTest {
    private static final class State implements BossStatusBar.Fields, BossStatusBar.Bars {
        String name;
        float health;
        int time;
        Map.Entry<String, Float> game;
        String shown;

        @Override public String name() { return name; }
        @Override public float health() { return health; }
        @Override public int time() { return time; }
        @Override public boolean darkens() { return false; }
        @Override public void set(String n, float h, int t) { name = n; health = h; time = t; }
        @Override public Map.Entry<String, Float> first() { return game; }
        @Override public boolean shows(String n) { return game != null && game.getKey().equals(n); }
        @Override public void show(String n, float h, boolean d) { shown = n; }
        @Override public void hide() { shown = null; }
    }

    @Test
    void whatAModSetsIsShownUntilItsTimeRunsOut() {
        var s = new State();
        var bar = new BossStatusBar(s);
        s.set("Colossus", 0.5F, 100);
        for (int i = 0; i < 34; i++) {
            assertEquals(100 - 3 * i, s.time);
            bar.tick(s);
            assertEquals("Colossus", s.shown);
        }
        assertEquals(0, s.time);
        bar.tick(s);
        assertNull(s.shown);
    }

    @Test
    void theGamesBarIsMirroredAndNotShownTwice() {
        var s = new State();
        var bar = new BossStatusBar(s);
        s.game = Map.entry("Wither", 0.25F);
        bar.tick(s);
        bar.tick(s);
        assertEquals("Wither", s.name);
        assertEquals(0.25F, s.health);
        assertEquals(100, s.time);
        assertNull(s.shown);
        s.set("Wither", 0.2F, 100); // its own renderer sets the same boss
        bar.tick(s);
        assertNull(s.shown);
        s.set("Colossus", 1.0F, 100); // another boss beside it
        bar.tick(s);
        assertEquals("Colossus", s.shown);
        s.game = null;
        s.time = 0;
        bar.tick(s);
        assertNull(s.shown);
        assertEquals(0, s.time);
    }

    @Test
    void theMirrorEndsWithTheBar() {
        var s = new State();
        var bar = new BossStatusBar(s);
        s.game = Map.entry("Wither", 1.0F);
        bar.tick(s);
        s.game = null;
        bar.tick(s);
        assertEquals(0, s.time);
    }

    /** A mod's HUD in place of the game's draws the bar itself and counts its time down in every frame, as 1.7.10's did. */
    @Test
    void aMirroredBarThatIsDrawnStaysAMirror() {
        var s = new State();
        var bar = new BossStatusBar(s);
        s.game = Map.entry("Wither", 1.0F);
        bar.tick(s);
        s.time -= 3;
        s.game = Map.entry("Wither", 0.5F);
        bar.tick(s);
        assertEquals(0.5F, s.health, "the game's health, at once");
        assertEquals(100, s.time);
    }
}
