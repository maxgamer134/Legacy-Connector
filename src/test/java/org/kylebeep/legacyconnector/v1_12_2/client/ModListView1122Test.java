package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraftforge.fml.client.GuiModList;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.12.2 mod finds open while the list of mods shows. */
class ModListView1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theListOfModsIsAGuiModList() throws Exception {
        var list = Allocated.of(ModListScreen.class);
        var view = assertInstanceOf(GuiModList.class, ModernScreens1122.viewOf(list));
        assertSame(list, assertInstanceOf(ScreenEvents1122.Modern.class, view).mcc$modern());
    }
}
