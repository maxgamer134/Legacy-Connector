package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Redirects147;
import org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147;

/** 1.4.7's {@code RenderSnowball(int)} was given an icon's place in the item sheet and drew that icon; the number was taken for an item id. */
class RenderSnowballIcon147Test {
    @Test
    void theIconAtTheIndexIsDrawn() {
        IIcon icon = Redirects147.itemsIcon(14);
        assertNotNull(icon);
        assertEquals(14, SpriteSheets147.indexOf(icon, false), "the same place in the sheet comes back");
        assertSame(icon, new RenderSnowball(icon).mcc$drawn());
    }

    @Test
    void withoutAnItemNothingIsDrawn() {
        assertNull(new RenderSnowball((Item) null).mcc$drawn());
    }
}
