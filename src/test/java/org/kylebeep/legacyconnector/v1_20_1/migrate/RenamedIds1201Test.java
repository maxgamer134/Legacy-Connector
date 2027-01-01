package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What an old save or a mod's data names by an id that was renamed since (an alias in the registry) is found under its name of today. */
class RenamedIds1201Test {
    private static final ResourceLocation OLD_ITEM = ResourceLocation.parse("renamedtest:old_stick"), OLD_POTION = ResourceLocation.parse("renamedtest:old_swiftness");
    private Map<ResourceLocation, ResourceLocation> items, potions;

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, ResourceLocation> aliases(Registry<?> registry) throws ReflectiveOperationException {
        var f = Class.forName("net.neoforged.neoforge.registries.BaseMappedRegistry").getDeclaredField("aliases");
        f.setAccessible(true);
        return (Map<ResourceLocation, ResourceLocation>) f.get(registry);
    }

    @BeforeEach
    void rename() throws ReflectiveOperationException {
        GameForTests.boot();
        items = aliases(BuiltInRegistries.ITEM);
        potions = aliases(BuiltInRegistries.POTION);
        items.put(OLD_ITEM, ResourceLocation.parse("minecraft:stick"));
        potions.put(OLD_POTION, ResourceLocation.parse("minecraft:swiftness"));
    }

    @AfterEach
    void putBack() {
        items.remove(OLD_ITEM);
        potions.remove(OLD_POTION);
    }

    private static CompoundTag stack(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putByte("Count", (byte) 5);
        return tag;
    }

    @Test
    void aSavedStackKeepsItsItem() {
        ItemStack read = ItemStackNbt.of(stack(OLD_ITEM.toString()));
        assertSame(Items.STICK, read.getItem());
        assertEquals(5, read.getCount());
        CompoundTag named = stack(OLD_ITEM.toString());
        CompoundTag data = new CompoundTag();
        data.putInt("own", 7);
        named.put("tag", data);
        assertEquals(7, ItemStackNbt.getTag(ItemStackNbt.of(named)).getInt("own"));
        assertTrue(ItemStackNbt.of(stack("renamedtest:nothing")).isEmpty());
    }

    @Test
    void aSavedPotionKeepsItsEffect() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Potion", OLD_POTION.toString());
        assertSame(Potions.SWIFTNESS.value(), LegacyPotionUtils.getPotion(tag));
        tag.putString("Potion", "renamedtest:nothing");
        assertSame(LegacyPotionUtils.empty(), LegacyPotionUtils.getPotion(tag));
    }

    @Test
    void theForgeRegistryAnswersTheEntryAndStillNoneForAnUnknownId() {
        var forge = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ITEMS;
        assertSame(Items.STICK, ((legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<?>) forge).getRaw(OLD_ITEM));
        assertNull(((legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<?>) forge).getRaw(ResourceLocation.parse("renamedtest:nothing")));
    }

    @Test
    void aRegistryKnowsBothNames() {
        assertTrue(org.kylebeep.legacyconnector.core.host.HostRegistries.has(BuiltInRegistries.ITEM, OLD_ITEM));
        assertTrue(org.kylebeep.legacyconnector.core.host.HostRegistries.has(BuiltInRegistries.ITEM, ResourceLocation.parse("minecraft:stick")));
        assertFalse(org.kylebeep.legacyconnector.core.host.HostRegistries.has(BuiltInRegistries.ITEM, ResourceLocation.parse("renamedtest:nothing")));
        assertFalse(org.kylebeep.legacyconnector.core.host.HostRegistries.has(BuiltInRegistries.ITEM, null));
    }
}
