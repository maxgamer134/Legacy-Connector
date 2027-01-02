package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What an old mod's inventory reads of an item that came after its game (#751). */
class LaterItems1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aLaterItemStacksAndWearsAsItDoesToday() {
        var crossbow = new ItemStack(Vanilla1122.standIn(Items.CROSSBOW));
        assertEquals(1, crossbow.getMaxStackSize());
        assertEquals(new net.minecraft.world.item.ItemStack(Items.CROSSBOW).getMaxDamage(), crossbow.getMaxDamage());
        assertTrue(crossbow.getItem().getItemEnchantability() > 0);
        assertEquals(0, Vanilla1122.standIn(Items.DIAMOND_HORSE_ARMOR).getItemEnchantability(), "1.12.2's own item keeps its answer");
        assertEquals(64, new ItemStack(Vanilla1122.standIn(Items.COPPER_INGOT)).getMaxStackSize());
        assertEquals(1, new ItemStack(Vanilla1122.standIn(Items.COD_BUCKET)).getMaxStackSize());
    }
}
