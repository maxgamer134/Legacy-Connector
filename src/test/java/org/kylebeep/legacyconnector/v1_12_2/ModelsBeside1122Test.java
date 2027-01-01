package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.Models1122;

/**
 * A model registered for a metadata value the item never lists is baked under its own name. The item's own model may ask for it while it draws; answered with
 * the item's model, it drew itself without end.
 */
class ModelsBeside1122Test {
    private static OpenItemRegistry items;
    private static final Item TOOL = new Item();

    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        TOOL.setRegistryName("testmod", "beside_tool");
        var modern = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("testmod", "beside_tool"),
                new Legacy1122Item(TOOL, 0, new net.minecraft.world.item.Item.Properties()));
        variants().put(TOOL, Map.of(0, modern));
        ModelLoader.setCustomModelResourceLocation(TOOL, 0, new ModelResourceLocation("testmod:beside_tool", "inventory"));
        ModelLoader.setCustomModelResourceLocation(TOOL, 1, new ModelResourceLocation("testmod:beside_tool_background", "inventory"));
    }

    @SuppressWarnings("unchecked")
    private static Map<Item, Map<Integer, net.minecraft.world.item.Item>> variants() throws Exception {
        var field = ItemBridge1122.class.getDeclaredField("VARIANTS");
        field.setAccessible(true);
        return (Map<Item, Map<Integer, net.minecraft.world.item.Item>>) field.get(null);
    }

    @AfterAll
    static void close() throws Exception {
        var modern = variants().remove(TOOL).get(0);
        OpenItemRegistry.forget(modern);
        if (items != null) items.restore();
    }

    @Test
    void itIsBakedByItsName() {
        assertEquals(List.of("testmod:beside_tool_background#inventory"), ModelLoader.mcc$modelsBeside(TOOL).stream().map(Object::toString).toList());
        assertTrue(ModelLoader.mcc$allItemVariantModels().keySet().stream().anyMatch(name -> name.contains("beside_tool_background")));
    }

    @Test
    void itIsNotTheItemsOwn() {
        var found = Models1122.modernLocations(new ModelResourceLocation("testmod:beside_tool_background", "inventory"));
        assertFalse(found.isEmpty());
        assertTrue(found.stream().noneMatch(l -> l.id().getPath().equals("beside_tool")), found.toString());
    }
}
