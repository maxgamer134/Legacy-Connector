package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.client.ReloadableIdSearchTree1182;

/**
 * The creative search trees as 1.16 to 1.18.2 gave them out: mods cast {@code getSearchTree(CREATIVE_NAMES)} to {@code ReloadableIdSearchTree} and add
 * stacks to it (Pixelmon 9's poke balls and cards; the cast failed on the game's own tree and the client dropped the connection).
 */
class LegacySearchRegistryCreativeTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        MigrateContextResetTest.bootstrapMinecraft();
    }

    @Test
    void theRecipeTreeCanReplaceItsEntries() {
        var registry = new LegacySearchRegistry();
        var search = registry.getTree(LegacySearchRegistry.RECIPE_COLLECTIONS);
        var recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.NETHER_STAR),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.STICK)));
        var collection = new RecipeCollection(RegistryAccess.EMPTY, List.of(new RecipeHolder<>(Identifier.parse("test:star"), recipe)));
        org.kylebeep.legacyconnector.v1_18_2.client.SearchTrees1182.clear(search);
        org.kylebeep.legacyconnector.v1_18_2.client.SearchTrees1182.add(search, collection);
        LegacySearchRegistry.refresh(search);
        assertEquals(List.of(collection), search.search("nether star"));
        assertEquals(List.of(collection), search.search("minecraft:nether_st"));
        org.kylebeep.legacyconnector.v1_18_2.client.SearchTrees1182.clear(search);
        LegacySearchRegistry.refresh(search);
        assertEquals(List.of(), search.search("nether star"));
    }

    @Test
    void theCreativeTreeTakesStacksAndFindsThemAfterARefresh() {
        var tree = LegacySearchRegistry.getSearchTree(null, LegacySearchRegistry.CREATIVE_NAMES);
        ReloadableIdSearchTree1182<ItemStack> own = assertInstanceOf(ReloadableIdSearchTree1182.class, tree);
        assertSame(tree, LegacySearchRegistry.getSearchTree(null, LegacySearchRegistry.CREATIVE_NAMES), "one tree per key");
        ItemStack gear = new ItemStack(Items.NETHER_STAR);
        own.add(gear);
        own.refresh();
        for (String query : List.of("nether star", "minecraft:nether_st")) { // the names: by text, and with a namespace also by id
            List<ItemStack> found = own.search(query);
            assertEquals(1, found.size(), query);
            assertSame(gear, found.get(0));
        }
    }

    /** The added stacks reach the creative screen's own search: search-only entries of a tab that lists their item, and of no other tab. */
    @Test
    void addedStacksBecomeSearchEntriesOfTheTabListingTheirItem() {
        @SuppressWarnings("unchecked")
        ReloadableIdSearchTree1182<ItemStack> own = (ReloadableIdSearchTree1182<ItemStack>) (Object) LegacySearchRegistry.getSearchTree(null,
                LegacySearchRegistry.CREATIVE_TAGS);
        ItemStack named = new ItemStack(Items.DIAMOND);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("added"));
        own.add(named);
        try {
            var listing = event();
            listing.accept(new ItemStack(Items.DIAMOND), net.minecraft.world.item.CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
            LegacySearchRegistry.addSearchEntries(listing);
            assertEquals(1, listing.getSearchEntries().stream().filter(st -> ItemStack.isSameItemSameComponents(st, named)).count());
            assertEquals(1, listing.getParentEntries().size(), "search only: the tab itself is unchanged");
            var other = event();
            other.accept(new ItemStack(Items.STICK), net.minecraft.world.item.CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
            LegacySearchRegistry.addSearchEntries(other);
            assertEquals(0, other.getSearchEntries().stream().filter(st -> ItemStack.isSameItemSameComponents(st, named)).count());
        } finally {
            // the registry is the client's one: leave it as it was
            own.contents.remove(named);
            own.orderT.removeInt(named);
            own.refresh();
        }
    }

    @SuppressWarnings("unchecked")
    private static net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event() {
        var strategy = (it.unimi.dsi.fastutil.Hash.Strategy<ItemStack>) net.minecraft.world.item.ItemStackLinkedSet.TYPE_AND_TAG;
        return new net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent(null, null, null,
                new net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<>(strategy),
                new net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<>(strategy));
    }
}
