package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CrosshairHooks1201;

/** The crosshair's cuts of the old icon sheet and the sprites they are now. */
class CrosshairHooks1201Test {
    private static Identifier sprite(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    @Test
    void eachSpriteKnowsItsOldPlace() {
        assertArrayEquals(new int[] {0, 0}, place("hud/crosshair"));
        assertArrayEquals(new int[] {68, 94}, place("hud/crosshair_attack_indicator_full"));
        assertArrayEquals(new int[] {36, 94}, place("hud/crosshair_attack_indicator_background"));
    }

    private static int[] place(String path) {
        return new int[] {CrosshairHooks1201.u(sprite(path)), CrosshairHooks1201.v(sprite(path))};
    }

    @Test
    void drawingTheOldCutDrawsTheSprite() {
        List<Object> drawn = new ArrayList<>();
        Identifier crosshair = sprite("hud/crosshair");
        CrosshairHooks1201.blit(a -> {
            drawn.addAll(List.of(a[1], a[2], a[3], a[4], a[5]));
            return null;
        }, crosshair).call(null, CrosshairHooks1201.sheet(crosshair), 10, 20, 0, 0, 15, 15);
        assertEquals(List.of(crosshair, 10, 20, 15, 15), drawn);
    }
}
