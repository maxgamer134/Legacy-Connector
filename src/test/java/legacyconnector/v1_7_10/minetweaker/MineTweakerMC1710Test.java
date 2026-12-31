package legacyconnector.v1_7_10.minetweaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.minetweaker.api.item.IIngredient;
import legacyconnector.v1_7_10.minetweaker.api.item.IItemStack;
import legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC;
import legacyconnector.v1_7_10.minetweaker.api.player.IPlayer;
import legacyconnector.v1_7_10.minetweaker.mc1710.item.MCItemStack;
import legacyconnector.v1_7_10.minetweaker.mc1710.oredict.MCOreDictEntry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What add-ons ask of MineTweaker 3's conversions; the player of a real command needs a running server. */
class MineTweakerMC1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theBlockOfAnItem() {
        assertSame(Blocks.stone, MineTweakerMC.getBlock(MineTweakerMC.getIItemStack(new ItemStack(Blocks.stone, 1, 0))));
        Block none = MineTweakerMC.getBlock(MineTweakerMC.getIItemStack(new ItemStack(Items.stick, 1, 0)));
        assertSame(Blocks.air, none, "an item that places nothing gives air");
        assertThrows(NullPointerException.class, () -> MineTweakerMC.getBlock(null));
    }

    private static IItemStack of(ItemStack stack) {
        return MineTweakerMC.getIItemStack(stack);
    }

    @Test
    void aStackIsCopiedInAndHandedOutItself() {
        ItemStack mine = new ItemStack(Items.stick, 3, 0);
        IItemStack item = new MCItemStack(mine);
        mine.mcc$setCount(1);
        assertEquals(3, item.getAmount());
        assertSame(item.getInternal(), MineTweakerMC.getItemStack(item));
        assertEquals("item.stick", item.getName());
        assertNotSame(ItemStack.mcc$toModern(MineTweakerMC.getItemStack(item)), MineTweakerMC.toModern(item));
    }

    @Test
    void matchingAsksForItemAmountAndDamage() {
        IItemStack three = of(new ItemStack(Items.stick, 3, 0));
        assertTrue(three.matches(of(new ItemStack(Items.stick, 4, 0))));
        assertFalse(three.matches(of(new ItemStack(Items.stick, 2, 0))));
        assertTrue(three.anyAmount().matches(of(new ItemStack(Items.stick, 1, 0))));
        assertFalse(three.matches((IItemStack) null));
        IItemStack coal = of(new ItemStack(Items.coal, 1, 0)), charcoal = of(new ItemStack(Items.coal, 1, 1));
        assertFalse(coal.matches(charcoal));
        IItemStack any = of(new ItemStack(Items.coal, 1, OreDictionary.WILDCARD_VALUE));
        assertTrue(any.matches(charcoal));
        assertFalse(charcoal.matches(any), "the wildcard of the asked stack is no wildcard");
        assertTrue(charcoal.matchesExact(any));
        ItemStack named = new ItemStack(Items.stick, 3, 0);
        named.setStackDisplayName("Named");
        assertFalse(three.matchesExact(of(named)));
        assertTrue(three.matches(of(named)));
    }

    @Test
    void conditionsAndTransformersAreKept() {
        IItemStack stick = of(new ItemStack(Items.stick, 1, 0));
        IIngredient made = stick.only(i -> i.getAmount() > 1).transform((i, player) -> i.withAmount(i.getAmount() - 1)).marked("tool");
        assertFalse(made.matches(stick));
        assertTrue(made.matches(stick.withAmount(2)));
        assertTrue(made.hasTransformers());
        assertFalse(stick.hasTransformers());
        assertEquals(1, made.applyTransform(stick.withAmount(2), null).getAmount());
        assertEquals("tool", made.getMark());
        IIngredient either = stick.or(of(new ItemStack(Items.coal, 1, 0)));
        assertTrue(either.matches(of(new ItemStack(Items.coal, 1, 0))));
        assertEquals(2, either.getItems().size());
    }

    @Test
    void anOreEntryChangesAndIsPutBack() {
        MCOreDictEntry entry = new MCOreDictEntry("oreMineTweakerMC1710Test");
        assertTrue(entry.isEmpty());
        entry.add(of(new ItemStack(Items.stick, 1, 0)));
        entry.add(of(new ItemStack(Items.coal, 1, 1)));
        assertTrue(entry.contains(of(new ItemStack(Items.coal, 5, 1))));
        assertFalse(entry.contains(of(new ItemStack(Items.coal, 1, 0))));
        entry.remove(of(new ItemStack(Items.stick, 1, 0)));
        assertEquals(1, entry.getItems().size());
        MCOreDictEntry copy = new MCOreDictEntry("oreMineTweakerMC1710TestCopy");
        copy.mirror(entry);
        assertTrue(copy.matches(of(new ItemStack(Items.coal, 1, 1))));
        assertEquals(entry, MineTweakerMC.getOreDict("oreMineTweakerMC1710Test"));
    }

    @Test
    void theLoggerIsThere() {
        assertNotNull(MineTweakerAPI.getLogger());
        MineTweakerAPI.getLogger().logError("written by a test", new IllegalStateException("written by a test"));
    }

    @Test
    void onlyThePlayersOfTheGameHaveOne() {
        assertNull(MineTweakerMC.getPlayer(null));
        IPlayer foreign = (IPlayer) java.lang.reflect.Proxy.newProxyInstance(IPlayer.class.getClassLoader(), new Class<?>[] {IPlayer.class}, (p, m, a) -> m.getName().equals("toString") ? "foreign" : null);
        assertThrows(ClassCastException.class, () -> MineTweakerMC.getPlayer(foreign));
    }
}
