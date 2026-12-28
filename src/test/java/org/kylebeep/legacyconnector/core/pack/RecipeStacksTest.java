package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A recipe result with enchantments is written when the registries at hand know no enchantment (or those of another world). */
class RecipeStacksTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void enchantedResultsAreWrittenByName() {
        HolderLookup.Provider world = VanillaRegistries.createLookup();
        var enchantments = world.lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(enchantments.getOrThrow(Enchantments.FIRE_ASPECT), 2);
        sword.enchant(enchantments.getOrThrow(Enchantments.LOOTING), 1);
        JsonObject json = RecipeStacks.encode(sword).getAsJsonObject();
        ItemStack read = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, world), json).getOrThrow();
        assertEquals(sword.getEnchantments(), read.getEnchantments());
        assertEquals(2, sword.getEnchantments().size(), "the given stack keeps its enchantments");
    }

    /** NeoForge's ingredient types are not registered in a unit test, so its components are written here as that ingredient writes them. */
    @Test
    void enchantedIngredientsAreWrittenByName() {
        HolderLookup.Provider world = VanillaRegistries.createLookup();
        var enchantments = world.lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack book = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                new net.minecraft.world.item.enchantment.EnchantmentInstance(enchantments.getOrThrow(Enchantments.MENDING), 1));
        ItemStack other = net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                new net.minecraft.world.item.enchantment.EnchantmentInstance(enchantments.getOrThrow(Enchantments.LOOTING), 2));
        JsonObject json = RecipeStacks.named(book, plain -> {
            JsonObject o = new JsonObject();
            o.add("components", DataComponentPredicate.CODEC.encodeStart(RecipeStacks.ops(), DataComponentPredicate.allOf(plain.getComponents())).getOrThrow());
            return o;
        }).getAsJsonObject();
        var wanted = DataComponentPredicate.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, world), json.get("components")).getOrThrow();
        assertTrue(wanted.test(book));
        assertFalse(wanted.test(other), "a book with another enchantment is another ingredient");
        assertFalse(wanted.test(new ItemStack(Items.ENCHANTED_BOOK)));
    }

    /** A book a mod's recipe asks for, as the bridge has it while the mods load: the old version's list, which no registry could turn into a component yet. */
    @Test
    void aListWaitingForAWorldIsAskedForByName() {
        var names = new org.kylebeep.legacyconnector.core.EnchantmentLists.Names() {
            @Override
            public net.minecraft.resources.Identifier modern(int id) {
                return id == 32 ? Enchantments.EFFICIENCY.location() : null;
            }

            @Override
            public int legacy(net.minecraft.resources.Identifier id) {
                return id.equals(Enchantments.EFFICIENCY.location()) ? 32 : -1;
            }
        };
        var entry = new net.minecraft.nbt.CompoundTag();
        entry.putShort("id", (short) 32);
        entry.putShort("lvl", (short) 2);
        var list = new net.minecraft.nbt.ListTag();
        list.add(entry);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.put("StoredEnchantments", list);
        ItemStack legacy = new ItemStack(Items.ENCHANTED_BOOK);
        legacy.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        JsonObject json = RecipeStacks.named(legacy, names, plain -> {
            JsonObject o = new JsonObject();
            o.add("components", DataComponentPredicate.CODEC.encodeStart(RecipeStacks.ops(), DataComponentPredicate.allOf(plain.getComponents())).getOrThrow());
            return o;
        }).getAsJsonObject();
        HolderLookup.Provider world = VanillaRegistries.createLookup();
        var efficiency = world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY);
        var wanted = DataComponentPredicate.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, world), json.get("components")).getOrThrow();
        assertTrue(wanted.test(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(efficiency, 2))));
        assertFalse(wanted.test(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(efficiency, 1))));
        assertTrue(legacy.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA), "the given stack keeps its list");
    }

    /** One value of each kind a mod's tag may hold, with texts that look like numbers or tags. */
    private static net.minecraft.nbt.CompoundTag everyKind() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putByte("byte", (byte) 1);
        tag.putShort("short", (short) 7);
        tag.putInt("int", 1000);
        tag.putInt("smallInt", 1);
        tag.putLong("long", 5L);
        tag.putFloat("float", 0.1F);
        tag.putFloat("wholeFloat", 2F);
        tag.putDouble("double", 2D);
        tag.putDouble("smallDouble", 1.0E-10D);
        tag.putString("number", "123");
        tag.putString("typed", "5b");
        tag.putString("text", "{a:1} \"quoted\" \\ 'single' [x], \u00a7a\u00e9\nline");
        tag.putString("empty", "");
        tag.putByteArray("bytes", new byte[] {1, -2});
        tag.putIntArray("ints", new int[] {1, 70000});
        tag.putLongArray("longs", new long[] {1, 5000000000L});
        var ints = new net.minecraft.nbt.ListTag();
        ints.add(net.minecraft.nbt.IntTag.valueOf(1));
        ints.add(net.minecraft.nbt.IntTag.valueOf(1000));
        tag.put("listOfInts", ints);
        tag.put("emptyList", new net.minecraft.nbt.ListTag());
        var inner = new net.minecraft.nbt.CompoundTag();
        inner.putInt("Amount", 1000);
        inner.putString("minecraft:key with space", "1.5f");
        var tags = new net.minecraft.nbt.ListTag();
        tags.add(inner.copy());
        inner.put("deeper", tags);
        tag.put("nested", inner);
        return tag;
    }

    private static ItemStack tagged(net.minecraft.nbt.CompoundTag tag) {
        ItemStack stack = new ItemStack(Items.STICK);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return stack;
    }

    /** JSON as the game gets it: written to a file and parsed again. */
    private static com.google.gson.JsonElement file(com.google.gson.JsonElement json) {
        return com.google.gson.JsonParser.parseString(new com.google.gson.Gson().toJson(json));
    }

    /** JSON numbers have no type: an int 1000 was read back as a short, and the stack was no longer equal to the one the mod makes. */
    @Test
    void aResultKeepsEveryKindOfTag() {
        var ops = RegistryOps.create(JsonOps.INSTANCE, VanillaRegistries.createLookup());
        ItemStack stack = tagged(everyKind());
        ItemStack read = ItemStack.CODEC.parse(ops, file(RecipeStacks.encode(stack))).getOrThrow();
        var data = read.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        for (String key : everyKind().getAllKeys()) assertEquals(everyKind().get(key), data.get(key), key);
        assertEquals(everyKind(), data);
        assertTrue(ItemStack.isSameItemSameComponents(stack, read));
        assertEquals(everyKind(), stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag(), "the given stack keeps its tag");
        assertFalse(RecipeStacks.encode(new ItemStack(Items.STICK)).getAsJsonObject().has("components"), "a stack without a tag is written as before");
    }

    /** NeoForge's ingredient types are not registered in a unit test: its components are written and read as that ingredient does. */
    @Test
    void anIngredientAsksForEveryKindOfTag() {
        ItemStack stack = tagged(everyKind());
        JsonObject json = RecipeStacks.named(stack, plain -> {
            JsonObject o = new JsonObject();
            o.add("components", DataComponentPredicate.CODEC.encodeStart(RecipeStacks.ops(), DataComponentPredicate.allOf(plain.getComponents())).getOrThrow());
            return o;
        }).getAsJsonObject();
        var wanted = DataComponentPredicate.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, VanillaRegistries.createLookup()), file(json).getAsJsonObject().get("components")).getOrThrow();
        assertTrue(wanted.test(tagged(everyKind())));
        for (String key : everyKind().getAllKeys()) {
            var without = everyKind();
            without.remove(key);
            assertFalse(wanted.test(tagged(without)), "without " + key);
        }
        var otherType = everyKind();
        otherType.putShort("int", (short) 1000);
        assertFalse(wanted.test(tagged(otherType)), "a short is not an int");
    }

    /** The stacks a recipe viewer is told keep theirs too, each its own. */
    @Test
    void listedStacksKeepTheirTags() {
        var one = new net.minecraft.nbt.CompoundTag();
        one.putInt("Amount", 1000);
        JsonObject json = RecipeStacks.named(java.util.List.of(tagged(one), new ItemStack(Items.STICK), tagged(everyKind())), "stacks", plain -> {
            JsonObject o = new JsonObject();
            var all = new com.google.gson.JsonArray();
            for (ItemStack s : plain) all.add(ItemStack.CODEC.encodeStart(RecipeStacks.ops(), s).getOrThrow());
            o.add("stacks", all);
            return o;
        }).getAsJsonObject();
        var ops = RegistryOps.create(JsonOps.INSTANCE, VanillaRegistries.createLookup());
        var stacks = file(json).getAsJsonObject().getAsJsonArray("stacks");
        assertTrue(ItemStack.isSameItemSameComponents(tagged(one), ItemStack.CODEC.parse(ops, stacks.get(0)).getOrThrow()));
        assertTrue(ItemStack.isSameItemSameComponents(new ItemStack(Items.STICK), ItemStack.CODEC.parse(ops, stacks.get(1)).getOrThrow()));
        assertTrue(ItemStack.isSameItemSameComponents(tagged(everyKind()), ItemStack.CODEC.parse(ops, stacks.get(2)).getOrThrow()));
    }

    /** A fish bucket has empty entity data by default: taking the stack's own out noted its absence, which was written beside the value. */
    @Test
    void aFishBucketKeepsItsFish() {
        var ops = RegistryOps.create(JsonOps.INSTANCE, VanillaRegistries.createLookup());
        var fish = new net.minecraft.nbt.CompoundTag();
        fish.putInt("BucketVariantTag", 65536);
        fish.putFloat("Health", 3F);
        ItemStack bucket = new ItemStack(Items.TROPICAL_FISH_BUCKET);
        var type = net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA;
        bucket.set(type, net.minecraft.world.item.component.CustomData.of(fish));
        JsonObject json = file(RecipeStacks.encode(bucket)).getAsJsonObject();
        assertEquals(java.util.Set.of("minecraft:bucket_entity_data"), json.getAsJsonObject("components").keySet());
        assertTrue(ItemStack.isSameItemSameComponents(bucket, ItemStack.CODEC.parse(ops, json).getOrThrow()));
        assertEquals(fish, bucket.get(type).copyTag(), "the given stack keeps its fish");
        assertFalse(RecipeStacks.encode(new ItemStack(Items.TROPICAL_FISH_BUCKET)).getAsJsonObject().has("components"));
        // a stack without the component its item has stays one
        ItemStack without = new ItemStack(Items.TROPICAL_FISH_BUCKET);
        without.remove(type);
        assertTrue(ItemStack.isSameItemSameComponents(without, ItemStack.CODEC.parse(ops, file(RecipeStacks.encode(without))).getOrThrow()));
    }

    @Test
    void stacksInsideAContainerKeepTheirTagsAndEnchantments() {
        HolderLookup.Provider world = VanillaRegistries.createLookup();
        var ops = RegistryOps.create(JsonOps.INSTANCE, world);
        ItemStack sword = tagged(everyKind()).transmuteCopy(Items.IRON_SWORD);
        sword.enchant(world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), 3);
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(java.util.List.of(tagged(everyKind()), sword)));
        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.of(tagged(everyKind())));
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(
                java.util.List.of(ItemStack.EMPTY, sword, ItemStack.EMPTY, bundle, crossbow, new ItemStack(Items.STICK, 5))));
        ItemStack kept = box.copy();
        ItemStack read = ItemStack.CODEC.parse(ops, file(RecipeStacks.encode(box))).getOrThrow();
        assertTrue(ItemStack.isSameItemSameComponents(box, read));
        assertTrue(ItemStack.isSameItemSameComponents(kept, box), "the given stack keeps what is inside");
        assertFalse(RecipeStacks.encode(new ItemStack(Items.SHULKER_BOX)).getAsJsonObject().has("components"));
    }

    @Test
    void eachListedStackKeepsItsOwnEnchantments() {
        HolderLookup.Provider world = VanillaRegistries.createLookup();
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), 3);
        JsonObject json = RecipeStacks.named(java.util.List.of(new ItemStack(Items.STICK), sword), "stacks", plain -> {
            JsonObject o = new JsonObject();
            var all = new com.google.gson.JsonArray();
            for (ItemStack s : plain) all.add(ItemStack.CODEC.encodeStart(RecipeStacks.ops(), s).getOrThrow());
            o.add("stacks", all);
            return o;
        }).getAsJsonObject();
        var stacks = json.getAsJsonArray("stacks");
        assertFalse(stacks.get(0).getAsJsonObject().has("components"));
        ItemStack read = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, world), stacks.get(1)).getOrThrow();
        assertEquals(sword.getEnchantments(), read.getEnchantments());
    }

    @Test
    void plainResultsStayAsTheyWere() {
        JsonObject json = RecipeStacks.encode(new ItemStack(Items.STICK, 4)).getAsJsonObject();
        assertEquals("minecraft:stick", json.get("id").getAsString());
        assertEquals(4, json.get("count").getAsInt());
        assertFalse(json.has("components"));
    }
}
