package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** Forge 1.7.10's item registry finds the item of every mod by its name. */
@ExtendWith(NumberTablesReset.class)
class ModernItemNames1710Test {
    private RegistryAsItWas items;

    @BeforeEach
    void open() throws Exception {
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        items.restore();
    }

    @Test
    void theNameFindsWhatAStackHolds() {
        var modern = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.parse("modernitemnames1710:gear"),
                new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()));
        Item byName = GameRegistry.findItem("modernitemnames1710", "gear");
        assertNotNull(byName);
        assertSame(byName, Item.itemRegistry.getObject("modernitemnames1710:gear"));
        assertSame(byName, ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(modern)).getItem());
    }
}
