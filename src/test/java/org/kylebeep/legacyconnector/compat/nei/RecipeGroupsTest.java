package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.data.CompatComponents;

/** Which recipes share a page of the recipe viewer, and that every other one keeps its own. */
class RecipeGroupsTest {
    private static List<Item> BOOTS;

    @BeforeAll
    static void bootstrap() throws Exception {
        NeiRecipeIdsTest.bootstrap();
        BOOTS = List.of(Items.LEATHER_BOOTS, Items.IRON_BOOTS, Items.GOLDEN_BOOTS, Items.DIAMOND_BOOTS);
    }

    @Test
    void theSameUpgradeForEveryItemIsOnePage() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item b : BOOTS) recipes.add(h.upgrade(b, "jump"));
        var pages = RecipeGroups.group(recipes, null);
        assertEquals(1, pages.size());
        var page = pages.get(0);
        assertNotNull(page.variants());
        assertEquals(recipes, page.variants().members());
        assertEquals(BOOTS, items(page.inputs().get(page.variants().inputs().get(0))));
        assertEquals(BOOTS, items(page.outputs().get(page.variants().output())));
        for (ItemStack out : page.outputs().get(0).stacks()) assertTrue(out.get(DataComponents.CUSTOM_DATA).copyTag().getBooleanOr("jump", false));
        // the slots that are the same in all are the first recipe's, in their places
        assertEquals(recipes.get(0).inputs().get(0), page.inputs().get(0));
        assertEquals(recipes.get(0).inputs().get(2), page.inputs().get(2));
        assertEquals(recipes.get(0).id(), page.id());
    }

    @Test
    void oneItemFindsItsOwnRecipe() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item b : BOOTS) recipes.add(h.upgrade(b, "jump"));
        var v = RecipeGroups.group(recipes, null).get(0).variants();
        for (int i = 0; i < BOOTS.size(); i++) {
            assertEquals(i, v.indexOf(new ItemStack(BOOTS.get(i))));
            assertEquals(i, v.indexOf(tagged(BOOTS.get(i), "jump")));
            var worn = new ItemStack(BOOTS.get(i));
            worn.setDamageValue(5);
            assertEquals(i, v.indexOf(worn));
        }
        assertEquals(-1, v.indexOf(new ItemStack(Items.FEATHER)));
        assertEquals(-1, v.indexOf(new ItemStack(Items.NETHERITE_BOOTS)));
        assertEquals(-1, v.indexOf(ItemStack.EMPTY));
        assertEquals(-1, v.indexOf(null));
    }

    @Test
    void orderIsKeptAndNothingDisappears() {
        var h = new Pages();
        var a = h.plain(Items.STICK, Items.TORCH);
        var b = h.plain(Items.COAL, Items.DIAMOND);
        var c = h.plain(Items.FEATHER, Items.ARROW);
        var u0 = h.upgrade(BOOTS.get(0), "jump");
        var u1 = h.upgrade(BOOTS.get(1), "jump");
        var u2 = h.upgrade(BOOTS.get(2), "jump");
        var pages = RecipeGroups.group(List.of(a, u0, b, u1, u2, c), null);
        assertEquals(4, pages.size());
        assertSame(a, pages.get(0));
        assertEquals(List.of(u0, u1, u2), pages.get(1).variants().members());
        assertSame(b, pages.get(2));
        assertSame(c, pages.get(3));
    }

    @Test
    void twoAlikeStayTwoPages() {
        var h = new Pages();
        var recipes = List.of(h.upgrade(BOOTS.get(0), "jump"), h.upgrade(BOOTS.get(1), "jump"));
        assertSame(recipes, RecipeGroups.group(recipes, null));
    }

    @Test
    void anyOtherDifferenceKeepsRecipesApart() {
        apart((h, b) -> h.recipe(b, b, "other", Items.FEATHER, 1, 1, 30, 0, 5));
        apart((h, b) -> h.recipe(b, b, "jump", Items.STRING, 1, 1, 30, 0, 5));
        apart((h, b) -> h.recipe(b, b, "jump", Items.FEATHER, 2, 1, 30, 0, 5));
        apart((h, b) -> h.recipe(b, b, "jump", Items.FEATHER, 1, 2, 30, 0, 5));
        apart((h, b) -> h.recipe(b, b, "jump", Items.FEATHER, 1, 1, 31, 0, 5));
        apart((h, b) -> h.recipe(b, b, "jump", Items.FEATHER, 1, 1, 30, 1, 5)); // another subtype comes out
        apart((h, b) -> h.recipe(b, b, "jump", Items.FEATHER, 1, 1, 30, 0, 6)); // the page says another cost
        apart((h, b) -> h.recipe(b, Items.CHAINMAIL_BOOTS, "jump", Items.FEATHER, 1, 1, 30, 0, 5)); // another item comes out
        apart((h, b) -> new Pages2().recipe(b, b, "jump", Items.FEATHER, 1, 1, 30, 0, 5)); // another handler
    }

    private interface Odd {
        NeiBridge.Recipe of(Pages h, Item boots);
    }

    /** Three alike and one that differs in one point: a page of three, and the fourth unchanged. */
    private static void apart(Odd odd) {
        var h = new Pages();
        var other = odd.of(h, BOOTS.get(3));
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (int i = 0; i < 3; i++) recipes.add(h.upgrade(BOOTS.get(i), "jump"));
        recipes.add(other);
        var pages = RecipeGroups.group(recipes, null);
        assertEquals(2, pages.size());
        assertEquals(3, pages.get(0).variants().members().size());
        assertSame(other, pages.get(1));
    }

    @Test
    void recipesThatMakeSomethingElseAreNeverMerged() {
        var h = new Pages();
        var recipes = List.of(h.plain(Items.OAK_LOG, Items.CHARCOAL), h.plain(Items.BIRCH_LOG, Items.CHARCOAL), h.plain(Items.SPRUCE_LOG, Items.CHARCOAL),
                h.plain(Items.RAW_IRON, Items.IRON_INGOT), h.plain(Items.RAW_GOLD, Items.GOLD_INGOT), h.plain(Items.RAW_COPPER, Items.COPPER_INGOT));
        assertSame(recipes, RecipeGroups.group(recipes, null));
    }

    @Test
    void aSlotWithSeveralItemsIsNotTheOneThatVaries() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item b : BOOTS) {
            var r = h.upgrade(b, "jump");
            var inputs = new ArrayList<>(r.inputs());
            inputs.set(1, new NeiBridge.Slot(30, 20, List.of(new ItemStack(b), new ItemStack(Items.STICK))));
            recipes.add(new NeiBridge.Recipe(inputs, r.outputs(), r.others(), r.handler(), r.index(), r.id()));
        }
        assertSame(recipes, RecipeGroups.group(recipes, null));
    }

    @Test
    void aRepeatedRecipeKeepsItsPage() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (int i = 0; i < 3; i++) recipes.add(h.upgrade(BOOTS.get(i), "jump"));
        recipes.add(h.upgrade(BOOTS.get(0), "jump"));
        var pages = RecipeGroups.group(recipes, null);
        assertEquals(2, pages.size());
        assertSame(recipes.get(3), pages.get(1));
        // and does not make two into three
        assertEquals(3, RecipeGroups.group(List.of(recipes.get(0), recipes.get(1), recipes.get(3)), null).size());
    }

    @Test
    void anItemTheViewerLeavesOutStaysByItself() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item b : BOOTS) recipes.add(h.upgrade(b, "jump"));
        var pages = RecipeGroups.group(recipes, s -> s.is(BOOTS.get(1)));
        assertEquals(2, pages.size());
        assertEquals(3, pages.get(0).variants().members().size());
        assertSame(recipes.get(1), pages.get(1));
    }

    @Test
    void subtypesOfOneItemAreItemsOfTheirOwn() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (int meta = 0; meta < 3; meta++) recipes.add(h.recipe(meta(Items.PAPER, meta), meta(tagged(Items.PAPER, "jump"), meta), Items.FEATHER, 1, 30, 5));
        var v = RecipeGroups.group(recipes, null).get(0).variants();
        assertEquals(3, v.members().size());
        for (int meta = 0; meta < 3; meta++) assertEquals(meta, v.indexOf(meta(Items.PAPER, meta)));
    }

    @Test
    void aTagTheItemCameWithDoesNotCountAsAdded() {
        var bare = RecipeGroups.added(new ItemStack(Items.IRON_BOOTS), tagged(Items.IRON_BOOTS, "jump"));
        var had = tagged(Items.IRON_BOOTS, "own");
        var both = had.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, both, t -> t.putBoolean("jump", true));
        assertEquals(bare, RecipeGroups.added(had, both));
        assertTrue(!bare.equals(RecipeGroups.added(had, tagged(Items.IRON_BOOTS, "jump")))); // lost its own tag
    }

    /** The same upgrade of the same item from any of several materials: the material's slot steps, the result is one. */
    @Test
    void theSameUpgradeFromSeveralMaterialsIsOnePage() {
        var h = new Pages();
        var materials = List.of(Items.COPPER_INGOT, Items.IRON_INGOT, Items.GOLD_INGOT);
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item m : materials) recipes.add(h.recipe(Items.DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE, "fast", m, 1, 1, 30, 0, 5));
        var pages = RecipeGroups.group(recipes, null);
        assertEquals(1, pages.size());
        var v = pages.get(0).variants();
        assertEquals(List.of(2), v.inputs());
        assertEquals(-1, v.output());
        assertEquals(materials, items(pages.get(0).inputs().get(2)));
        assertEquals(recipes.get(0).outputs(), pages.get(0).outputs());
        assertEquals(1, v.indexOf(new ItemStack(Items.IRON_INGOT)));
        assertEquals(-1, v.indexOf(new ItemStack(Items.DIAMOND_PICKAXE)));
    }

    @Test
    void aMaterialInSeveralSlotsStepsInAllOfThem() {
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item m : List.of(Items.COPPER_INGOT, Items.IRON_INGOT, Items.GOLD_INGOT)) {
            var r = h.recipe(Items.DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE, "fast", m, 1, 1, 30, 0, 5);
            var inputs = new ArrayList<>(r.inputs());
            inputs.set(0, new NeiBridge.Slot(30, 0, List.of(new ItemStack(m))));
            recipes.add(new NeiBridge.Recipe(inputs, r.outputs(), r.others(), r.handler(), r.index(), r.id()));
        }
        var page = RecipeGroups.group(recipes, null).get(0);
        assertEquals(List.of(0, 2), page.variants().inputs());
        assertEquals(items(page.inputs().get(0)), items(page.inputs().get(2)));
        assertEquals(3, page.inputs().get(0).stacks().size());
    }

    @Test
    void materialsThatGiveDifferentResultsStayApart() {
        var h = new Pages();
        var recipes = List.of(h.recipe(Items.DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE, "fast", Items.REDSTONE, 1, 1, 30, 0, 5),
                h.recipe(Items.DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE, "lucky", Items.LAPIS_LAZULI, 1, 1, 30, 0, 5),
                h.recipe(Items.DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE, "sharp", Items.QUARTZ, 1, 1, 30, 0, 5));
        assertSame(recipes, RecipeGroups.group(recipes, null));
    }

    /** Each recipe is in exactly one page, whatever the mix. */
    @Test
    void everyRecipeIsShownExactlyOnce() {
        var h = new Pages();
        var random = new java.util.Random(7);
        List<Item> all = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).limit(60).toList();
        for (int round = 0; round < 40; round++) {
            var recipes = new ArrayList<NeiBridge.Recipe>();
            for (int i = 0; i < 80; i++) {
                Item item = all.get(random.nextInt(all.size()));
                recipes.add(random.nextInt(4) == 0 ? h.plain(item, all.get(random.nextInt(all.size())))
                        : h.recipe(item, item, random.nextBoolean() ? "jump" : "glide", random.nextBoolean() ? Items.FEATHER : Items.STRING, 1, 1, 30, 0, 5));
            }
            var shown = Collections.newSetFromMap(new IdentityHashMap<NeiBridge.Recipe, Boolean>());
            for (var page : RecipeGroups.group(recipes, null)) {
                if (page.variants() == null) assertTrue(shown.add(page));
                else for (int i = 0; i < page.variants().members().size(); i++) {
                    var member = page.variants().members().get(i);
                    assertTrue(shown.add(member));
                    // the page's two slots show this recipe's item and result at the same step
                    assertSame(member.inputs().get(page.variants().inputs().get(0)).stacks().get(0), page.inputs().get(page.variants().inputs().get(0)).stacks().get(i));
                    if (page.variants().output() >= 0) assertSame(member.outputs().get(page.variants().output()).stacks().get(0),
                            page.outputs().get(page.variants().output()).stacks().get(i));
                    else assertTrue(ItemStack.matches(member.outputs().get(0).stacks().get(0), page.outputs().get(0).stacks().get(0)));
                }
            }
            assertEquals(recipes.size(), shown.size());
        }
    }

    @Test
    void aGroupNoTagNamesIsCalledByItsItems() {
        // tags are not bound here
        var h = new Pages();
        var recipes = new ArrayList<NeiBridge.Recipe>();
        for (Item b : BOOTS) recipes.add(h.upgrade(b, "jump"));
        var name = RecipeGroupName.of(RecipeGroups.group(recipes, null).get(0).variants());
        assertNull(name.tag());
        assertNull(name.part());
        assertEquals("Foot Armor", RecipeGroupName.spelled("foot_armor"));
        assertEquals("Boots", RecipeGroupName.spelled("armors/boots"));
    }

    /** JEI names a tag only when the slot has its items in the tag's own order: the page's own line is there for all of a tag too. */
    @Test
    void theTooltipNamesTheGroupWithAllOrPartOfATag() {
        var tag = net.minecraft.resources.Identifier.withDefaultNamespace("foot_armor");
        var title = net.minecraft.network.chat.Component.literal("Boots");
        var whole = new RecipeGroupName(title, tag, true, 7, 7).lines();
        assertEquals(java.util.List.of("Boots"), whole.stream().map(net.minecraft.network.chat.Component::getString).toList());
        assertEquals(2, new RecipeGroupName(title, tag, false, 5, 7).lines().size());
        assertEquals(1, new RecipeGroupName(title, null, false, 5, 0).lines().size());
    }

    /** The game's tag of all boots is "foot_armor": players call them boots. */
    @Test
    void armourIsCalledWhatPlayersCallIt() throws Exception {
        var texts = new java.util.HashMap<String, String>();
        try (var in = java.nio.file.Files.newInputStream(java.nio.file.Path.of("src/main/resources/assets/legacyconnector/lang/en_us.json"))) {
            net.minecraft.locale.Language.loadFromJson(in, texts::put);
        }
        var before = net.minecraft.locale.Language.getInstance();
        net.minecraft.locale.Language.inject(new net.minecraft.locale.Language() {
            @Override public String getOrDefault(String key, String fallback) { return texts.getOrDefault(key, before.getOrDefault(key, fallback)); }
            @Override public boolean has(String key) { return texts.containsKey(key) || before.has(key); }
            @Override public boolean isDefaultRightToLeft() { return false; }
            @Override public net.minecraft.util.FormattedCharSequence getVisualOrder(net.minecraft.network.chat.FormattedText text) { return before.getVisualOrder(text); }
        });
        try {
            for (var e : java.util.Map.of("foot_armor", "Boots", "enchantable/foot_armor", "Boots", "head_armor", "Helmets", "chest_armor", "Chestplates",
                    "leg_armor", "Leggings", "beacon_payment_items", "Beacon Payment Items").entrySet()) {
                assertEquals(e.getValue(), RecipeGroupName.title(net.minecraft.resources.Identifier.withDefaultNamespace(e.getKey())).getString());
            }
            assertEquals("Foot Armor", RecipeGroupName.title(net.minecraft.resources.Identifier.fromNamespaceAndPath("othermod", "foot_armor")).getString());
        } finally {
            net.minecraft.locale.Language.inject(before);
        }
    }

    /** A handler that lays its recipes out for a shared page: each listed recipe is moved back into its own box, so they can share one here too. */
    @Test
    void aHandlersPageStepIsTakenOffItsListedRecipes() {
        var handler = new Stepped();
        var recipes = NeiBridge.recipes(handler);
        assertEquals(4, recipes.size());
        NeiBridge.measurePageStep(handler, recipes);
        assertEquals(List.of(0, 40, 0, 40), recipes.stream().map(NeiBridge::pageShift).toList());
        assertEquals(1, RecipeGroups.group(recipes, null).size());
        for (var page : RecipeGroups.group(recipes, null)) assertEquals(4, page.variants().members().size());
    }

    private static List<Item> items(NeiBridge.Slot s) {
        return s.stacks().stream().map(ItemStack::getItem).toList();
    }

    private static ItemStack tagged(Item item, String key) {
        var tag = new CompoundTag();
        tag.putBoolean(key, true);
        var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static ItemStack meta(Item item, int meta) {
        return meta(new ItemStack(item), meta);
    }

    private static ItemStack meta(ItemStack stack, int meta) {
        if (meta != 0) stack.set(CompatComponents.legacyMeta(), meta);
        return stack;
    }

    /** Pearl, item between two feathers -> the item with a tag; the page also keeps a cost. */
    public static class Pages extends TemplateRecipeHandler {
        @Override public String getRecipeName() { return "Pages"; }
        @Override public String getGuiTexture() { return null; }

        NeiBridge.Recipe upgrade(Item item, String key) {
            return recipe(item, item, key, Items.FEATHER, 1, 1, 30, 0, 5);
        }

        NeiBridge.Recipe recipe(Item in, Item out, String key, Item side, int taken, int made, int x, int meta, int cost) {
            var result = meta(tagged(out, key), meta);
            result.setCount(made);
            return recipe(new ItemStack(in, taken), result, side, 1, x, cost);
        }

        NeiBridge.Recipe recipe(ItemStack in, ItemStack out, Item side, int sides, int x, int cost) {
            arecipes.add(new Cost(cost));
            return new NeiBridge.Recipe(List.of(slot(new ItemStack(Items.ENDER_PEARL), 30, 0), slot(in, x, 20), slot(new ItemStack(side, sides), 50, 20)),
                    List.of(slot(out, 100, 20)), List.of(), this, arecipes.size() - 1, null);
        }

        NeiBridge.Recipe plain(Item in, Item out) {
            arecipes.add(new Cost(5));
            return new NeiBridge.Recipe(List.of(slot(new ItemStack(in), 30, 20)), List.of(slot(new ItemStack(out), 100, 20)), List.of(), this, arecipes.size() - 1, null);
        }

        private static NeiBridge.Slot slot(ItemStack stack, int x, int y) {
            return new NeiBridge.Slot(x, y, List.of(stack));
        }

        class Cost extends CachedRecipe {
            final int cost;
            final Object source = new Object();

            Cost(int cost) {
                this.cost = cost;
            }

            @Override public PositionedStack getResult() { return null; }
        }
    }

    public static class Pages2 extends Pages {}

    /** Two recipes a page, the second 40 pixels lower. */
    public static class Stepped extends TemplateRecipeHandler {
        @Override public String getRecipeName() { return "Stepped"; }
        @Override public String getGuiTexture() { return null; }
        @Override public String getOverlayIdentifier() { return "stepped"; }
        @Override public int recipiesPerPage() { return 2; }
        @Override public void loadTransferRects() { transferRects.add(new RecipeTransferRect(new java.awt.Rectangle(), "stepped")); }
        @Override public void loadCraftingRecipes(String id, Object... results) {
            if (!"stepped".equals(id)) return;
            var items = List.of(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, legacyconnector.v1_7_10.net.minecraft.init.Items.coal,
                    legacyconnector.v1_7_10.net.minecraft.init.Items.diamond, legacyconnector.v1_7_10.net.minecraft.init.Items.feather);
            for (int i = 0; i < items.size(); i++) {
                var item = items.get(i);
                arecipes.add(new CachedRecipe() {
                    int y() {
                        return 10 + arecipes.indexOf(this) % 2 * 40;
                    }
                    @Override public PositionedStack getIngredient() {
                        return new PositionedStack(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item), 10, y(), false);
                    }
                    @Override public PositionedStack getResult() {
                        var made = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item);
                        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
                        tag.setBoolean("jump", true);
                        made.setTagCompound(tag);
                        return new PositionedStack(made, 60, y(), false);
                    }
                });
            }
        }
    }
}
