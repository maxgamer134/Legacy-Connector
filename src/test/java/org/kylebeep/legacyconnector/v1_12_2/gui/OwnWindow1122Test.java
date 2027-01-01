package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Machine1122;

/** displayGUIChest made {@code createContainer}'s answer the open container; the GUI id only chose the screen. */
class OwnWindow1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Real extends Player {
        Real() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 6), "Somebody"));
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    private static final class Viewer extends EntityPlayer {
        Viewer(Player modern) {
            super(modern);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    @Test
    void whoseContainerIsReadNotMade() {
        var own = new Machine1122.OwnBox();
        assertTrue(OwnWindow1122.makes(own));
        assertTrue(OwnWindow1122.makes(new Machine1122.LaterBox()), "from the class above");
        assertTrue(OwnWindow1122.makes(new Machine1122.HelpedBox()), "a helper makes it");
        assertFalse(OwnWindow1122.makes(new Machine1122.GameBox()), "the game's container has its modern window");
        assertEquals(0, own.made, "asking must not open the inventory");
    }

    @Test
    void theModsContainerIsTheOpenOne() throws Exception {
        var modern = new Real();
        var player = new Viewer(modern);
        var box = new Machine1122.OwnBox();
        var menu = OwnWindow1122.provider(player, box, Component.literal("box")).createMenu(5, modern.getInventory(), modern);
        var legacy = assertInstanceOf(LegacyMenu1122.class, menu).legacy();
        assertSame(box, assertInstanceOf(Machine1122.OwnContainer.class, legacy).box);
        assertEquals(5, legacy.windowId);
        assertEquals(1, box.made);
    }
}
