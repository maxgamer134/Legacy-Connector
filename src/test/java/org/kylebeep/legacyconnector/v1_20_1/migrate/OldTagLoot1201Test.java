package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@code copy_nbt} and {@code set_nbt} of 1.14.4 to 1.20.1 loot, stacks an earlier build of the layer dropped, and what a placed block loads. */
class OldTagLoot1201Test {
    private static RegistryAccess world;

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        HolderLookup.Provider source = VanillaRegistries.createLookup();
        List<RegistryAccess.RegistryEntry<?>> entries = new ArrayList<>();
        BuiltInRegistries.REGISTRY.entrySet().forEach(e -> entries.add(entry(e.getValue())));
        entries.add(entry(copy(source, Registries.ENCHANTMENT)));
        entries.add(entry(copy(source, Registries.TRIM_MATERIAL)));
        entries.add(entry(copy(source, Registries.TRIM_PATTERN)));
        entries.add(entry(copy(source, Registries.BANNER_PATTERN)));
        entries.add(entry(copy(source, Registries.DIMENSION_TYPE)));
        // not frozen as a whole: the game's own registries are shared with the other test classes of this JVM, and freezing one with blocks or items
        // another class made and never registered throws
        world = new RegistryAccess.ImmutableRegistryAccess(entries.stream());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static RegistryAccess.RegistryEntry<?> entry(Registry<?> registry) {
        return new RegistryAccess.RegistryEntry(registry.key(), registry);
    }

    private static <T> Registry<T> copy(HolderLookup.Provider source, ResourceKey<Registry<T>> key) {
        MappedRegistry<T> out = new MappedRegistry<>(key, Lifecycle.stable());
        source.lookupOrThrow(key).listElements().forEach(h -> out.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        return out.freeze();
    }

    /** The classes after this one in the JVM start without a world. */
    @org.junit.jupiter.api.AfterAll
    static void leaveTheWorld() {
        org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
    }

    @BeforeEach
    void provideRegistryContext() {
        MigrateContext.remember(world);
    }

    private static CompoundTag nbt(String text) {
        try {
            return TagParser.parseCompoundFully(text);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(text, e);
        }
    }

    private static OldTagLoot1201.CopyNbt copy(String... ops) {
        StringBuilder json = new StringBuilder("{\"source\":\"block_entity\",\"ops\":[");
        for (int i = 0; i < ops.length; i += 3) {
            json.append(i == 0 ? "" : ",").append("{\"source\":\"").append(ops[i]).append("\",\"target\":\"").append(ops[i + 1]).append("\",\"op\":\"").append(ops[i + 2]).append("\"}");
        }
        return OldTagLoot1201.CopyNbt.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(json.append("]}").toString())).getOrThrow();
    }

    private static CompoundTag placed(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
    }

    /** What the earlier builds did: the same operations on the custom data. */
    private static ItemStack droppedBefore(net.minecraft.world.level.ItemLike item, String custom) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt(custom)));
        return stack;
    }

    @Test
    void replacePutsTheContentsWhereThePlacedBlockLoadsThem() {
        ItemStack stack = copy("Energy", "BlockEntityTag.Energy", "replace", "Info", "BlockEntityTag.Info", "replace", "Missing", "BlockEntityTag.Missing", "replace")
                .copy(new ItemStack(Items.SPAWNER), nbt("{Energy:500,Info:{owner:\"x\"},x:1}"));
        assertEquals(nbt("{Energy:500,Info:{owner:\"x\"},id:\"minecraft:mob_spawner\"}"), placed(stack));
        assertFalse(stack.has(DataComponents.CUSTOM_DATA));
    }

    @Test
    void appendAndMergeWorkOnTheOldTag() {
        ItemStack stack = new ItemStack(Items.SPAWNER);
        ItemStackNbt.setTag(stack, nbt("{BlockEntityTag:{Log:[1],Info:{a:1}},Own:{b:2}}"));
        copy("Log", "BlockEntityTag.Log[]", "append", "Entry", "BlockEntityTag.Log", "append", "Info", "BlockEntityTag.Info", "merge", "Info", "Own", "merge", "Info", "{}", "merge")
                .copy(stack, nbt("{Entry:7,Info:{c:3}}"));
        assertEquals(nbt("{Log:[1,7],Info:{a:1,c:3},id:\"minecraft:mob_spawner\"}"), placed(stack));
        assertEquals(nbt("{Own:{b:2,c:3},c:3}"), stack.get(DataComponents.CUSTOM_DATA).copyTag());
    }

    @Test
    void otherTargetsAreTheNameTheEnchantmentsTheDamageAndTheModsOwnData() {
        ItemStack stack = copy("n", "display.Name", "replace", "d", "Damage", "replace", "e", "Enchantments", "replace", "u", "UniqueId", "replace")
                .copy(new ItemStack(Items.IRON_SWORD), nbt("{n:'\"Old\"',d:5,e:[{id:\"minecraft:sharpness\",lvl:3s}],u:9}"));
        assertEquals("Old", stack.getHoverName().getString());
        assertEquals(5, stack.getDamageValue());
        assertEquals(1, stack.get(DataComponents.ENCHANTMENTS).size());
        assertEquals(nbt("{UniqueId:9}"), stack.get(DataComponents.CUSTOM_DATA).copyTag());
    }

    @Test
    void nothingFoundLeavesTheStackAsItWas() {
        ItemStack stack = copy("Energy", "BlockEntityTag.Energy", "replace").copy(new ItemStack(Items.SPAWNER), nbt("{x:1}"));
        assertTrue(stack.isComponentsPatchEmpty());
        assertTrue(copy("a", "b", "replace").copy(stack, null).isComponentsPatchEmpty());
    }

    @Test
    void setNbtMergesIntoTheOldTag() {
        ItemStack stack = new ItemStack(Items.SPAWNER);
        ItemStackNbt.setTag(stack, nbt("{BlockEntityTag:{a:1},k:1}"));
        new OldTagLoot1201.SetNbt(List.of(), nbt("{BlockEntityTag:{b:2},display:{Name:'\"Bane\"'},l:2}")).merge(stack);
        assertEquals(nbt("{a:1,b:2,id:\"minecraft:mob_spawner\"}"), placed(stack));
        assertEquals("Bane", stack.getHoverName().getString());
        assertEquals(nbt("{k:1,l:2}"), stack.get(DataComponents.CUSTOM_DATA).copyTag());
    }

    @Test
    void anItemDroppedByAnEarlierBuildHoldsItsContentsAgainAndStacksWithANewOne() {
        ItemStack old = droppedBefore(Items.SPAWNER, "{BlockEntityTag:{Energy:500},display:{Name:'\"Mine\"'},Own:1}");
        MisplacedTag1201.read(old, namespace -> true);
        assertEquals(nbt("{Energy:500,id:\"minecraft:mob_spawner\"}"), placed(old));
        assertEquals("Mine", old.getHoverName().getString());
        assertEquals(nbt("{Own:1}"), old.get(DataComponents.CUSTOM_DATA).copyTag());
        ItemStack fresh = copy("Energy", "BlockEntityTag.Energy", "replace", "n", "display.Name", "replace", "o", "Own", "replace")
                .copy(new ItemStack(Items.SPAWNER), nbt("{Energy:500,n:'\"Mine\"',o:1}"));
        assertTrue(ItemStack.isSameItemSameComponents(old, fresh));
        ItemStack again = old.copy();
        MisplacedTag1201.read(again, namespace -> true);
        assertTrue(ItemStack.isSameItemSameComponents(old, again));
    }

    @Test
    void contentsOfAnOldDropDoNotReplaceNewerData() {
        ItemStack old = droppedBefore(Items.SPAWNER, "{BlockEntityTag:{Energy:500,Side:1}}");
        old.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(nbt("{id:\"minecraft:mob_spawner\",Energy:9}")));
        MisplacedTag1201.read(old, namespace -> true);
        assertEquals(nbt("{Energy:9,Side:1,id:\"minecraft:mob_spawner\"}"), placed(old));
    }

    @Test
    void aNativeModsOrTheGamesOwnStackWithSuchAKeyIsLeftAlone() {
        ItemStack stack = droppedBefore(Items.SPAWNER, "{BlockEntityTag:{Energy:500}}"), before = stack.copy();
        MisplacedTag1201.read(stack);
        assertTrue(ItemStack.isSameItemSameComponents(before, stack));
        assertTrue(MisplacedTag1201.placed(stack, CustomData.EMPTY).isEmpty());
    }

    @Test
    void theLoadersMarkIsTakenOutOnAnyItem() {
        ItemStack stack = droppedBefore(Items.SPAWNER, "{BlockEntityTag:{Delay:3s},\"legacyconnector:old_tag\":1b}");
        MisplacedTag1201.read(stack);
        assertEquals(nbt("{Delay:3s,id:\"minecraft:mob_spawner\"}"), placed(stack));
        assertFalse(stack.has(DataComponents.CUSTOM_DATA));
    }

    @Test
    void anItemThatIsNoBlockItemStillPlacesItsData() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{BlockEntityTag:{mask:1}}"));
        assertEquals(nbt("{mask:1}"), MisplacedTag1201.placed(stack, CustomData.EMPTY, namespace -> true).copyTag());
        CustomData component = CustomData.of(nbt("{id:\"m:b\"}"));
        assertEquals(component, MisplacedTag1201.placed(stack, component, namespace -> true));
    }

    @Test
    void aBlockWithoutABlockEntityInItsDefaultStateIsNamedByTheTypeOfAnotherState() {
        // a moving piston's block makes no block entity of its own, but the type takes the block
        ItemStack stack = new ItemStack(Items.SPAWNER);
        ItemStackNbt.setTag(stack, nbt("{BlockEntityTag:{x:1}}"));
        assertEquals("minecraft:mob_spawner", placed(stack).getStringOr("id", ""));
        assertEquals("minecraft:piston", ItemTagKeys.blockEntityId(net.minecraft.world.level.block.Blocks.MOVING_PISTON).toString());
        assertNull(ItemTagKeys.blockEntityId(net.minecraft.world.level.block.Blocks.BEDROCK)); // not stone: other tests register block entity types for it
    }

    @Test
    void thePredicateComparesTheOldTagInPart() {
        ItemStack trophy = new ItemStack(Items.SPAWNER);
        ItemStackNbt.setTag(trophy, nbt("{BlockEntityTag:{EntityID:\"m:bane\",OriginalTrophy:1b}}"));
        assertTrue(new OldTagPredicate1201(nbt("{BlockEntityTag:{EntityID:\"m:bane\"}}")).matches(trophy));
        assertFalse(new OldTagPredicate1201(nbt("{BlockEntityTag:{EntityID:\"m:other\"}}")).matches(trophy));
        assertFalse(new OldTagPredicate1201(nbt("{BlockEntityTag:{EntityID:\"m:bane\"}}")).matches(new ItemStack(Items.SPAWNER)));
    }

    @Test
    void aDestroyedShulkerBoxItemGivesItsItems() {
        ItemStack box = new ItemStack(Items.SPAWNER);
        ItemStackNbt.setTag(box, nbt("{BlockEntityTag:{Items:[{Slot:3b,id:\"minecraft:stick\",Count:4b}]}}"));
        List<ItemStack> contents = new ArrayList<>();
        MisplacedTag1201.destroyedContents(box).forEach(contents::add);
        assertEquals(1, contents.size());
        assertEquals(4, contents.get(0).getCount());
        assertNull(MisplacedTag1201.destroyedContents(new ItemStack(Items.STICK)));
    }
}
