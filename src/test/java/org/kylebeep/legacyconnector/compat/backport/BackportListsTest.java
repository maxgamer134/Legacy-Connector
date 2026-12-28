package org.kylebeep.legacyconnector.compat.backport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.core.tags.TagFiles;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** What other mods put into a back-port mod's lists reaches the game's own blocks and mobs; the message when both sides differ. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BackportListsTest {
    /** Shaped like the mod's own class. */
    public static final class Mapping {
        private final Block block;
        private final int meta;

        Mapping(Block block, int meta) {
            this.block = block;
            this.meta = meta;
        }

        public Object getObject() {
            return block;
        }

        public int getMeta() {
            return meta;
        }
    }

    /** Shaped like the mod's smoker and blast furnace lists; its rule takes what melts to iron. */
    public static final class Recipes {
        public final Map<ItemStack, ItemStack> smeltingList = new LinkedHashMap<>();
        public final Set<ItemStack> smeltingBlacklist = new HashSet<>();

        public boolean canAdd(ItemStack in, ItemStack out) {
            return in.getItemDamage() != 3 && out.getItem() == legacyconnector.v1_7_10.net.minecraft.init.Items.iron_ingot;
        }

        public float getSmeltingExperience(ItemStack result) {
            return 0.7F;
        }
    }

    @BeforeAll
    static void game() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    void on() {
        Flags.BACKPORT_COPIES.set("etfuturum");
    }

    @AfterEach
    void off() {
        Flags.BACKPORT_COPIES.clear();
        BackportOres.use(Map.of());
    }

    private static Block hosted(Block b) {
        b.mcc$modern = LegacyBlockAdapter.create(b).block();
        return b;
    }

    private static LevelAccessor over(BlockState ground) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> method.getName().equals("getBlockState") ? ground : method.getReturnType() == boolean.class ? (Object) false
                        : method.getReturnType() == int.class ? (Object) 0 : null);
    }

    @Test
    void anOreTakesTheModsFormOverDeepslateOnly() {
        Block tin = hosted(new Block(Material.rock) {}), deepTin = hosted(new Block(Material.rock) {}), left = new Block(Material.rock) {};
        BlockState ore = ((LegacyBlockAdapter) tin.mcc$modern).stateForMeta(2), form = ((LegacyBlockAdapter) deepTin.mcc$modern).stateForMeta(5);
        Map<Object, Object> list = new HashMap<>();
        list.put(new Mapping(tin, 2), new Mapping(deepTin, 5));
        list.put(new Mapping(left, 0), new Mapping(deepTin, 0)); // never registered
        BackportOres.use(list);
        BlockPos high = new BlockPos(0, 20, 0), low = new BlockPos(0, -20, 0);
        assertSame(form, World.mcc$deepslateOre(over(Blocks.DEEPSLATE.defaultBlockState()), ore, high, true));
        assertSame(form, World.mcc$deepslateOre(over(Blocks.TUFF.defaultBlockState()), ore, high, true));
        assertSame(form, World.mcc$deepslateOre(over(form), ore, high, true), "placed twice");
        assertSame(ore, World.mcc$deepslateOre(over(Blocks.STONE.defaultBlockState()), ore, high, true));
        assertSame(form, World.mcc$deepslateOre(over(Blocks.STONE.defaultBlockState()), ore, low, true), "below 0, as the layer's own forms");
        BlockState other = ((LegacyBlockAdapter) tin.mcc$modern).stateForMeta(1);
        assertSame(other, World.mcc$deepslateOre(over(Blocks.DEEPSLATE.defaultBlockState()), other, high, true), "a value the list does not have");
        Flags.BACKPORT_COPIES.set("etfuturum:deepslateGenerationMode");
        assertSame(ore, World.mcc$deepslateOre(over(Blocks.DEEPSLATE.defaultBlockState()), ore, high, true), "the mod makes its own deepslate and changes the ores itself");
        Flags.BACKPORT_COPIES.set("");
        assertSame(ore, World.mcc$deepslateOre(over(Blocks.DEEPSLATE.defaultBlockState()), ore, high, true));
    }

    @Test
    void aWildcardIsEveryValueAndAnExactEntryWins() {
        Block tin = hosted(new Block(Material.rock) {}), a = hosted(new Block(Material.rock) {}), b = hosted(new Block(Material.rock) {});
        Map<Object, Object> list = new LinkedHashMap<>();
        list.put(new Mapping(tin, 32767), new Mapping(a, 0));
        list.put(new Mapping(tin, 4), new Mapping(b, 0));
        var forms = BackportOres.build(list);
        assertSame(a.mcc$modern, forms.get(((LegacyBlockAdapter) tin.mcc$modern).stateForMeta(9)).getBlock());
        assertSame(b.mcc$modern, forms.get(((LegacyBlockAdapter) tin.mcc$modern).stateForMeta(4)).getBlock());
    }

    private static JsonObject json(Map<String, Supplier<byte[]>> out, String file) {
        return out.containsKey(file) ? JsonParser.parseString(new String(out.get(file).get(), StandardCharsets.UTF_8)).getAsJsonObject() : null;
    }

    @Test
    void theComposterListBecomesTheGamesAndTheGamesChancesStand() {
        Map<Object, Object> composts = new LinkedHashMap<>();
        composts.put(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.rotten_flesh, 1, 32767), 30);
        composts.put(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.apple, 1, 0), 65); // the game's own number
        composts.put(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.bread, 1, 0), 20); // a script's
        composts.put(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.bone, 1, 0), 300);
        Item roots = new Item();
        assertTrue(BackportStandIns1710.registered(roots, "etfuturum:beetroot"));
        composts.put(new ItemStack(roots, 1, 0), 50); // a copy: the game's 0.65 stays
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        BackportLists.compost(out, composts);
        JsonObject values = json(out, "data/neoforge/data_maps/item/compostables.json").getAsJsonObject("values");
        assertEquals(Set.of("minecraft:rotten_flesh", "minecraft:bread", "minecraft:bone"), values.keySet());
        assertEquals(0.3F, values.get("minecraft:rotten_flesh").getAsFloat());
        assertEquals(1F, values.get("minecraft:bone").getAsFloat());
        // another writer's entries stay
        org.kylebeep.legacyconnector.core.pack.DataMapFiles.add(out, "item/compostables", Map.of("a:b", new com.google.gson.JsonPrimitive(0.5F)));
        assertEquals(4, json(out, "data/neoforge/data_maps/item/compostables.json").getAsJsonObject("values").size());
    }

    @Test
    void theBeesFlowersAreTheGames() {
        Block mushroom = legacyconnector.v1_7_10.net.minecraft.init.Blocks.brown_mushroom;
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        BackportLists.bees(out, List.of(new Mapping(mushroom, 32767)), List.of(), List.of());
        assertEquals(Set.of("minecraft:brown_mushroom"), TagFiles.read(out, "block", "minecraft:flowers"));
        assertEquals(Set.of("minecraft:brown_mushroom"), TagFiles.read(out, "item", "minecraft:flowers"));
    }

    @Test
    void theModsRuleCooksOtherModsRecipesInTheGamesFurnaces() {
        Recipes list = new Recipes();
        Item dust = new Item();
        ItemStack iron = new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.iron_ingot, 1, 0);
        ItemStack coal = new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.coal, 1, 0);
        list.smeltingList.put(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, 1, 0), coal);
        BackportCooking cooking = new BackportCooking(List.of(new BackportCooking.Kind(list, "minecraft:blasting", "blasting")));
        BackportCooking.Writer writer = (in, result, xp) -> {
            JsonObject j = new JsonObject();
            j.addProperty("ingredient", "x:" + in.getItemDamage());
            j.addProperty("experience", xp);
            return j;
        };
        JsonObject furnace = JsonParser.parseString("{type:'minecraft:smelting',ingredient:{item:'other:dust'},result:{id:'minecraft:iron_ingot'},cookingtime:200}").getAsJsonObject();
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        cooking.furnace(out, "other", "smelting/iron_ingot", new ItemStack(dust, 1, 0), iron, 0.1F, furnace, writer);
        JsonObject made = json(out, "data/other/recipe/blasting/iron_ingot.json");
        assertEquals("minecraft:blasting", made.get("type").getAsString());
        assertEquals(100, made.get("cookingtime").getAsInt());
        assertEquals(200, furnace.get("cookingtime").getAsInt(), "the furnace's own is not touched");
        out.clear();
        cooking.furnace(out, "other", "smelting/coal", new ItemStack(dust, 1, 0), coal, 0.1F, furnace, writer);
        assertTrue(out.isEmpty(), "not the rule's");
        // a recipe for every value: only those the rule takes
        dust.setHasSubtypes(true);
        cooking.furnace(out, "other", "smelting/iron_ingot", new ItemStack(dust, 1, 32767), iron, 0.1F, furnace, writer);
        assertEquals(15, out.size());
        assertNull(out.get("data/other/recipe/blasting/iron_ingot_3.json"));
        out.clear();
        JsonObject games = JsonParser.parseString("{ingredient:{item:'minecraft:clay_ball'},result:{id:'minecraft:iron_ingot'}}").getAsJsonObject();
        cooking.furnace(out, "etfuturum", "smelting/a", new ItemStack(dust, 1, 0), iron, 0.1F, games, writer);
        assertTrue(out.isEmpty(), "the mod's own between the game's items are the game's own recipes");
        cooking.listed(out, writer);
        assertEquals(0.7F, json(out, "data/etfuturum/recipe/blasting/listed_0.json").get("experience").getAsFloat());
    }

    private static String key(Component c) {
        return ((TranslatableContents) c.getContents()).getKey();
    }

    @Test
    void bothSidesAreNamedWhenTheyDiffer() {
        assertEquals("true", BackportHandshake.inEffect("etfuturum"));
        assertNull(BackportHandshake.different(Map.of("etfuturum", "true"), BackportHandshake::inEffect));
        Component text = BackportHandshake.different(Map.of("etfuturum", "false"), BackportHandshake::inEffect);
        assertEquals("legacyconnector.backports.different", key(text));
        Object[] args = ((TranslatableContents) text.getContents()).getArgs();
        assertEquals(List.of("mods.disableBackportCopies", "false", "true"), List.of(args).subList(1, 4));
        assertNull(BackportHandshake.different(Map.of("etfuturum", "false"), mod -> null), "a mod only the server has is not a difference of this key");
        Flags.BACKPORT_COPIES.set("etfuturum:enableHoney,enableBees");
        assertEquals("enablebees,enablehoney", BackportHandshake.inEffect("etfuturum"));
        Flags.BACKPORT_COPIES.set("");
        assertEquals("false", BackportHandshake.inEffect("etfuturum"));
        assertEquals("legacyconnector.backports.different", key(BackportHandshake.different(Map.of("etfuturum", "true"), BackportHandshake::inEffect)));
    }

    @Test
    void missingEntriesNameTheKeyAndOthersKeepTheGamesMessage() {
        var original = Component.translatable("neoforge.network.registries.sync.server-with-unknown-keys", "x");
        ResourceKey<?> concrete = ResourceKey.create(Registries.BLOCK, Identifier.parse("etfuturum:concrete")), other = ResourceKey.create(Registries.BLOCK, Identifier.parse("other:a"));
        var text = BackportHandshake.missing(original, List.of(concrete), BackportHandshake::inEffect, m -> m);
        assertEquals("legacyconnector.backports.missing", key(text));
        assertTrue(text.getSiblings().isEmpty());
        assertTrue(BackportHandshake.missing(original, List.of(concrete, other), BackportHandshake::inEffect, m -> m).getSiblings().contains(original));
        assertSame(original, BackportHandshake.missing(original, List.of(other), BackportHandshake::inEffect, m -> m));
        assertSame(original, BackportHandshake.missing(original, List.of(concrete), m -> "false", m -> m), "the copies are on here: the mod itself differs");
        assertFalse(text.getString().isEmpty());
    }
}
