package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's {@code DyeableLeatherItem.dyeArmor}: an item that implements the interface is dyed although it is outside 1.21.1's {@code minecraft:dyeable}
 * tag (a mod's coloured lens listed in its creative tab), with 1.20.1's colour mix; other items keep 1.21.1's answer.
 */
class LegacyDyeableLeatherItemTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    static class Lens extends Item implements LegacyDyeableLeatherItem {
        Lens() {
            super(new Item.Properties());
        }
    }

    /** An item outside registration: the item registry is open only for the constructor call. */
    private static Item lens() throws Exception {
        Field frozen = MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        Field intrusive = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        boolean wasFrozen = frozen.getBoolean(BuiltInRegistries.ITEM);
        Object before = intrusive.get(BuiltInRegistries.ITEM);
        frozen.setBoolean(BuiltInRegistries.ITEM, false);
        intrusive.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
        try {
            return new Lens();
        } finally {
            intrusive.set(BuiltInRegistries.ITEM, before);
            frozen.setBoolean(BuiltInRegistries.ITEM, wasFrozen);
        }
    }

    @Test
    void itemsOfAnOldInterfaceJoinTheTagBesideItsOwn() {
        var tag = net.minecraft.tags.ItemTags.DYEABLE;
        var tags = new java.util.HashMap<net.minecraft.resources.ResourceLocation, List<net.minecraft.tags.TagLoader.EntryWithSource>>();
        LegacyDyeableLeatherItem.addToTag(tags);
        // none of the game's items is a legacy one; items that another test registered do not count
        assertTrue(tags.values().stream().flatMap(List::stream).noneMatch(e -> e.entry().getId().getNamespace().equals("minecraft")));
        tags.clear();
        FoodMeat1201.addItems(tags, tag, item -> item == Items.LEATHER_BOOTS);
        FoodMeat1201.addItems(tags, tag, item -> item == Items.STICK);
        assertEquals(List.of("minecraft:leather_boots", "minecraft:stick"), tags.get(tag.location()).stream().map(e -> e.entry().getId().toString()).toList());
    }

    @Test
    void aLegacyDyeableItemIsDyedOutsideTheDyeableTag() throws Exception {
        ItemStack lens = new ItemStack(lens(), 3);
        ItemStack red = LegacyDyeableLeatherItem.dyeArmor(lens, List.of(DyeItem.byColor(DyeColor.RED)));
        assertFalse(red.isEmpty(), "1.20.1 dyed it; 1.21.1's applyDyes answered an empty stack");
        assertEquals(1, red.getCount());
        assertEquals(DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF, red.get(DataComponents.DYED_COLOR).rgb());
        ItemStack mixed = LegacyDyeableLeatherItem.dyeArmor(red, List.of(DyeItem.byColor(DyeColor.BLUE)));
        int r1 = DyeColor.RED.getTextureDiffuseColor(), b1 = DyeColor.BLUE.getTextureDiffuseColor();
        int[] sum = {(r1 >> 16 & 255) + (b1 >> 16 & 255), (r1 >> 8 & 255) + (b1 >> 8 & 255), (r1 & 255) + (b1 & 255)};
        int brightest = Math.max(r1 >> 16 & 255, Math.max(r1 >> 8 & 255, r1 & 255)) + Math.max(b1 >> 16 & 255, Math.max(b1 >> 8 & 255, b1 & 255));
        float max = Math.max(sum[0] / 2, Math.max(sum[1] / 2, sum[2] / 2));
        int expected = ((int) (sum[0] / 2 * (brightest / 2f) / max) << 16) + ((int) (sum[1] / 2 * (brightest / 2f) / max) << 8) + (int) (sum[2] / 2 * (brightest / 2f) / max);
        assertEquals(expected, mixed.get(DataComponents.DYED_COLOR).rgb(), "1.20.1's mix of the old colour and the new dye");
        assertTrue(LegacyDyeableLeatherItem.dyeArmor(new ItemStack(Items.STICK), List.of(DyeItem.byColor(DyeColor.RED))).isEmpty(), "other items: 1.21.1's answer");
    }
}
