package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.nbt.JsonToNBT;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemTooltipEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code ItemStack.getTooltip}, which mods ask for their own screens: 1.12.2's lines in its order, and the event at the end. */
class ItemStackTooltip1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static final class Listener {
        int posted;

        @SubscribeEvent
        public void lines(ItemTooltipEvent event) {
            posted++;
            assertNull(event.getEntityPlayer());
            event.getToolTip().add("from the event");
        }
    }

    private static List<String> tooltip(ItemStack stack, boolean advanced) {
        return stack.getTooltip(null, advanced ? ITooltipFlag.TooltipFlags.ADVANCED : ITooltipFlag.TooltipFlags.NORMAL);
    }

    private static ItemStack with(Item item, String tag) throws Exception {
        ItemStack stack = new ItemStack(item);
        stack.setTagCompound(JsonToNBT.getTagFromJson(tag));
        return stack;
    }

    @Test
    void theEventIsPostedOnceAndItsLineIsLast() throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var lines = tooltip(with(Items.STICK, "{display:{Lore:[\"old\"]}}"), true);
            assertEquals(1, listener.posted);
            assertEquals("from the event", lines.get(lines.size() - 1));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertFalse(tooltip(new ItemStack(Items.STICK), true).contains("from the event"));
    }

    @Test
    void theStacksOwnLines() throws Exception {
        var lines = tooltip(with(Items.STICK, "{Unbreakable:1b,display:{Lore:[\"first\",\"second\"]},CanDestroy:[\"minecraft:stone\"],CanPlaceOn:[\"minecraft:dirt\",\"no:block\"]}"), false);
        int lore = lines.indexOf("\u00a75\u00a7ofirst");
        assertTrue(lore > 0, lines::toString);
        assertEquals("\u00a75\u00a7osecond", lines.get(lore + 1));
        assertEquals("\u00a79Unbreakable", lines.get(lore + 2));
        assertEquals("", lines.get(lore + 3));
        assertEquals("\u00a77Can break:", lines.get(lore + 4));
        assertTrue(lines.get(lore + 5).startsWith("\u00a78"));
        assertEquals("", lines.get(lore + 6));
        assertEquals("\u00a77Can be placed on:", lines.get(lore + 7));
        assertEquals("\u00a78missingno", lines.get(lore + 9));
        assertEquals(lore + 10, lines.size());
    }

    @Test
    void whatTheTagHides() throws Exception {
        var lines = tooltip(with(Items.DIAMOND_SWORD, "{HideFlags:63,Unbreakable:1b,CanDestroy:[\"minecraft:stone\"]}"), false);
        assertEquals(1, lines.size(), lines::toString);
    }

    @Test
    void theAttributesOfASword() {
        var lines = tooltip(new ItemStack(Items.DIAMOND_SWORD), false);
        assertEquals("", lines.get(1), lines::toString);
        assertEquals("when in main hand:", lines.get(2).toLowerCase(java.util.Locale.ROOT));
        assertTrue(lines.stream().anyMatch(l -> l.contains("Attack Damage")), lines::toString);
        assertTrue(lines.stream().anyMatch(l -> l.contains("Attack Speed")), lines::toString);
    }

    @Test
    void theAdvancedLines() throws Exception {
        ItemStack stack = with(Items.DIAMOND_SWORD, "{a:1b,b:2b}");
        stack.setItemDamage(11);
        var lines = tooltip(stack, true);
        assertTrue(lines.get(0).endsWith("\u00a7r (#0276)"), lines.get(0));
        int at = lines.indexOf("Durability: " + (stack.getMaxDamage() - 11) + " / " + stack.getMaxDamage());
        assertTrue(at > 0, lines::toString);
        assertEquals("\u00a78minecraft:diamond_sword", lines.get(at + 1));
        assertEquals("\u00a78NBT: " + stack.getTagCompound().getKeySet().size() + " tag(s)", lines.get(at + 2));
        assertTrue(tooltip(new ItemStack(Items.DYE, 1, 4), true).get(0).endsWith("\u00a7r (#0351/4)"));
    }
}
