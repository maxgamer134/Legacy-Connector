package legacyconnector.v1_6_4.facade.net.minecraftforge.client;

import static legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.ENTITY;
import static legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED;
import static legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import org.junit.jupiter.api.Test;

/**
 * Which held form an item's renderer is asked for in the first person. Forge 1.4.7 knew EQUIPPED alone; 1.5.2's ItemRenderer.renderItem asked again with
 * EQUIPPED where nobody took the first person's; 1.6.4 and 1.7.10 did not.
 */
class HeldForms147Test {
    private record Takes(Set<ItemRenderType> types) implements IItemRenderer {
        @Override public boolean handleRenderType(ItemStack stack, ItemRenderType type) { return types.contains(type); }
        @Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) { return false; }
        @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {}
    }

    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @SuppressWarnings("unchecked")
    @Test
    void aModOf164WroteTheDepthOfASeeThroughBlock() throws ReflectiveOperationException {
        var field = legacyconnector.v1_6_4.net.minecraft.util.Ids.class.getDeclaredField("LOADER_VERSION");
        field.setAccessible(true);
        var versions = (java.util.Map<Object, String>) field.get(null);
        Object mods = getClass().getClassLoader();
        String before = versions.get(mods);
        try {
            versions.remove(mods);
            assertEquals(false, legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore17(new Object[0].getClass()), "no such mod");
            versions.put(mods, "1.6.4");
            assertEquals(true, legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore17(new Takes(Set.of())));
        } finally {
            if (before == null) versions.remove(mods);
            else versions.put(mods, before);
        }
    }

    @Test
    void theFirstPersonAsksAsTheRenderersForgeDid() {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        IItemRenderer one = new Takes(Set.of(EQUIPPED)), both = new Takes(Set.of(EQUIPPED, EQUIPPED_FIRST_PERSON)), dropped = new Takes(Set.of(ENTITY));
        assertEquals(EQUIPPED, form(both, true, false), "1.4.7");
        assertEquals(EQUIPPED, form(one, false, true), "1.5.2, declined");
        assertEquals(EQUIPPED_FIRST_PERSON, form(both, false, true), "1.5.2, taken");
        assertEquals(EQUIPPED_FIRST_PERSON, form(one, false, false), "1.6.4 and later");
        assertEquals(EQUIPPED, form(dropped, false, true), "asked again, declined again");
    }

    private static ItemRenderType form(IItemRenderer renderer, boolean one, boolean fallsBack) {
        Item item = new Item();
        ItemStack stack = new ItemStack(item, 1, 0);
        try {
            MinecraftForgeClient.registerItemRenderer(item, renderer);
            MinecraftForgeClient.mcc$heldForms(item, one, fallsBack);
            assertSame(renderer, MinecraftForgeClient.mcc$renderer(item), "a mod gets its own object back");
            assertEquals(ENTITY, MinecraftForgeClient.mcc$form(stack, ENTITY));
            ItemRenderType form = MinecraftForgeClient.mcc$form(stack, EQUIPPED_FIRST_PERSON);
            MinecraftForgeClient.registerItemRenderer(item, renderer);
            assertEquals(EQUIPPED_FIRST_PERSON, MinecraftForgeClient.mcc$form(stack, EQUIPPED_FIRST_PERSON), "a later registration starts anew");
            return form;
        } finally {
            MinecraftForgeClient.registerItemRenderer(item, null);
        }
    }
}
