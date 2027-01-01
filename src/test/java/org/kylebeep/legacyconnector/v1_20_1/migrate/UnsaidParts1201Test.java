package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.component.MapItemColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.kylebeep.legacyconnector.GameForTests;

/** Mods that keep an item as its id and tag get back what 1.20.1 had no key for, and tell two stacks apart that differ only there. */
class UnsaidParts1201Test {
    private static final String KEY = "mcc$components";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup(),
                BuiltInRegistries.ATTRIBUTE.asLookup())));
    }

    private static ItemStack with(Item item, Consumer<ItemStack> change) {
        ItemStack s = new ItemStack(item);
        change.accept(s);
        return s;
    }

    private static ItemAttributeModifiers armor(ResourceLocation id) {
        return ItemAttributeModifiers.builder().add(Attributes.ARMOR, new AttributeModifier(id, 2, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.HEAD).build();
    }

    /** What the old tag had no word for, or only half of one. */
    private static Map<String, ItemStack> samples() {
        Map<String, ItemStack> out = new LinkedHashMap<>();
        out.put("level of an ominous bottle", with(Items.OMINOUS_BOTTLE, s -> s.set(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, 3)));
        out.put("stack size", with(Items.PAPER, s -> s.set(DataComponents.MAX_STACK_SIZE, 16)));
        out.put("rarity", with(Items.STICK, s -> s.set(DataComponents.RARITY, Rarity.EPIC)));
        out.put("fire resistance", with(Items.STICK, s -> s.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE)));
        out.put("glint", with(Items.STICK, s -> s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)));
        out.put("hidden tooltip", with(Items.STICK, s -> s.set(DataComponents.HIDE_TOOLTIP, Unit.INSTANCE)));
        out.put("item name that is no translation", with(Items.STICK, s -> s.set(DataComponents.ITEM_NAME, Component.literal("Wand"))));
        out.put("map colour of no map", with(Items.STICK, s -> s.set(DataComponents.MAP_COLOR, new MapItemColor(5))));
        out.put("compass whose lodestone is gone", with(Items.COMPASS, s -> s.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), true))));
        out.put("modifier with an id of today", with(Items.STICK, s -> s.set(DataComponents.ATTRIBUTE_MODIFIERS, armor(ResourceLocation.parse("other:plate")))));
        out.put("worn stick", with(Items.STICK, s -> {
            s.set(DataComponents.MAX_STACK_SIZE, 1);
            s.set(DataComponents.MAX_DAMAGE, 40);
            s.set(DataComponents.DAMAGE, 7);
        }));
        out.put("default taken away", with(Items.APPLE, s -> s.remove(DataComponents.FOOD)));
        out.put("with a name and data of a mod", with(Items.PAPER, s -> {
            s.set(DataComponents.MAX_STACK_SIZE, 16);
            s.set(DataComponents.CUSTOM_NAME, Component.literal("Note"));
            ItemStackNbt.getOrCreateTag(s).putInt("pages_read", 4);
        }));
        return out;
    }

    private static ItemStack fromTag(ItemStack s) {
        CompoundTag tag = ItemStackNbt.getTag(s);
        ItemStack out = new ItemStack(s.getItem());
        ItemStackNbt.setTag(out, tag == null ? null : tag.copy());
        return out;
    }

    private static void each(Map<String, ItemStack> of, java.util.function.BiConsumer<String, ItemStack> check) {
        assertAll(of.entrySet().stream().map(e -> (Executable) () -> check.accept(e.getKey(), e.getValue())));
    }

    @Test
    void theTagMakesTheWholeStackAgain() {
        each(samples(), (name, s) -> {
            assertTrue(ItemStackNbt.hasTag(s), name);
            assertEquals(s.getComponentsPatch(), fromTag(s).getComponentsPatch(), name);
            CompoundTag detached = ItemStackNbt.getTagCopy(s, MigrateContext.provider());
            assertEquals(ItemStackNbt.getTag(s).copy(), detached, name);
        });
    }

    @Test
    void stacksThatDifferOnlyThereHaveOtherTags() {
        each(samples(), (name, s) -> {
            assertNotEquals(ItemStackNbt.getTag(new ItemStack(s.getItem())), ItemStackNbt.getTag(s), name);
            assertEquals(ItemStackNbt.getTag(s), ItemStackNbt.getTag(s.copy()), name);
            assertEquals(ItemStackNbt.getTag(s).hashCode(), ItemStackNbt.getTag(s.copy()).hashCode(), name);
        });
        ItemStack three = samples().get("level of an ominous bottle"), four = three.copy();
        four.set(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, 4);
        assertNotEquals(ItemStackNbt.getTag(three), ItemStackNbt.getTag(four));
    }

    @Test
    void whatTheOldTagSaidStandsThereOnce() {
        Map<String, ItemStack> said = new LinkedHashMap<>();
        said.put("plain", new ItemStack(Items.PAPER));
        said.put("name", with(Items.PAPER, s -> s.set(DataComponents.CUSTOM_NAME, Component.literal("Note"))));
        said.put("wear", with(Items.IRON_SWORD, s -> s.setDamageValue(9)));
        said.put("colour", with(Items.LEATHER_HELMET, s -> s.set(DataComponents.DYED_COLOR, new DyedItemColor(0x102030, false))));
        said.put("hidden modifiers", with(Items.IRON_SWORD, s -> {
            CompoundTag tag = new CompoundTag();
            tag.putInt("HideFlags", 2);
            ItemStackNbt.setTag(s, tag);
        }));
        said.put("glint of a list without an enchantment", with(Items.STICK, s -> {
            ListTag list = new ListTag();
            list.add(new CompoundTag());
            ItemStackNbt.getOrCreateTag(s).put("Enchantments", list);
        }));
        said.put("modifier of an old mod", with(Items.STICK, s -> s.set(DataComponents.ATTRIBUTE_MODIFIERS,
                armor(HolderCompat.modifierId(java.util.UUID.fromString("2ad3f246-fee1-4e67-b886-69fd380bb150"))))));
        each(said, (name, s) -> {
            CompoundTag tag = ItemStackNbt.getTag(s);
            assertTrue(tag == null || !tag.contains(KEY), () -> name + ": " + tag);
            assertEquals(s.getComponentsPatch(), fromTag(s).getComponentsPatch(), name);
        });
        assertNull(ItemStackNbt.getTag(said.get("plain")));
    }

    @Test
    void aTagThatDoesNotKnowThemTakesNothingAway() {
        ItemStack s = samples().get("level of an ominous bottle");
        CompoundTag own = new CompoundTag();
        own.putInt("mine", 1);
        ItemStackNbt.setTag(s, own);
        assertEquals(3, s.get(DataComponents.OMINOUS_BOTTLE_AMPLIFIER));
        assertEquals(1, ItemStackNbt.getTag(s).getInt("mine"));
        ItemStackNbt.setTag(s, null);
        assertEquals(3, s.get(DataComponents.OMINOUS_BOTTLE_AMPLIFIER));
        assertFalse(s.has(DataComponents.CUSTOM_DATA));
        // the key itself taken out is meant
        ItemStackNbt.removeTagKey(s, KEY);
        assertTrue(s.isComponentsPatchEmpty(), () -> s.getComponentsPatch().toString());
        assertNull(ItemStackNbt.getTag(s));
    }

    @Test
    void aTagOfAnotherStackReplacesThem() {
        ItemStack three = samples().get("level of an ominous bottle"), other = new ItemStack(Items.OMINOUS_BOTTLE);
        other.set(DataComponents.MAX_STACK_SIZE, 7);
        ItemStackNbt.setTag(other, ItemStackNbt.getTag(three).copy());
        assertTrue(ItemStack.isSameItemSameComponents(three, other), () -> other.getComponentsPatch().toString());
    }

    @Test
    void aHeldTagFollowsTheStack() {
        ItemStack s = samples().get("level of an ominous bottle");
        CompoundTag held = ItemStackNbt.getOrCreateTag(s);
        assertEquals(3, held.getCompound(KEY).getInt("minecraft:ominous_bottle_amplifier"));
        s.set(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, 1);
        assertEquals(1, held.getCompound(KEY).getInt("minecraft:ominous_bottle_amplifier"));
        assertEquals(List.of(KEY), List.copyOf(held.getAllKeys()));
    }

    /** The part of a mod that is gone is kept, and one that waited in the custom data (left there by a release that does not know the key) comes back. */
    @Test
    void whatCannotBeReadWaitsInTheCustomData() {
        CompoundTag parts = new CompoundTag(), tag = new CompoundTag();
        parts.putInt("gone_mod:charge", 12);
        parts.putInt("minecraft:max_stack_size", 16);
        tag.put(KEY, parts);
        ItemStack s = new ItemStack(Items.PAPER);
        ItemStackNbt.setTag(s, tag.copy());
        assertEquals(16, s.get(DataComponents.MAX_STACK_SIZE));
        assertEquals(tag, ItemStackNbt.getTag(s).copy());
        assertEquals(s.getComponentsPatch(), fromTag(s).getComponentsPatch());

        parts.remove("gone_mod:charge");
        ItemStack back = new ItemStack(Items.PAPER);
        back.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        assertEquals(tag, ItemStackNbt.getTag(back).copy());
    }

    @Test
    void aSavedStackComesBackWhole() {
        each(samples(), (name, s) -> assertTrue(ItemStack.matches(s, ItemStackNbt.of(ItemStackNbt.save(s, new CompoundTag()))), name));
    }

    @Test
    void theyMakeNoSubtypeInJei() {
        var byTag = JeiCompat.<ItemStack>tolerant((s, context) -> ItemStackNbt.hasTag(s) ? ItemStackNbt.getTag(s).toString() : "");
        ItemStack sized = samples().get("stack size"), named = samples().get("with a name and data of a mod");
        ItemStack before = named.copy(), old = named.copy();
        old.remove(DataComponents.MAX_STACK_SIZE);
        assertEquals("", byTag.apply(sized, null));
        assertEquals(byTag.apply(old, null), byTag.apply(named, null));
        assertTrue(byTag.apply(named, null).contains("pages_read"), "the mod's own data still does");
        assertTrue(ItemStack.matches(before, named), "the stack that was asked about keeps them");
    }

    @Test
    @SuppressWarnings("unchecked")
    void norForAModThatComparesTheWholeTag() {
        var asked = new mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter[1];
        var registration = (mezz.jei.api.registration.ISubtypeRegistration) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {mezz.jei.api.registration.ISubtypeRegistration.class}, (proxy, method, args) -> {
                    asked[0] = (mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter<?>) args[args.length - 1];
                    return null;
                });
        JeiCompat.useNbtForSubtypes(registration, new Item[] {Items.PAPER});
        mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter<ItemStack> byTag = asked[0];

        ItemStack plain = new ItemStack(Items.PAPER), own = new ItemStack(Items.PAPER);
        CompoundTag data = new CompoundTag();
        data.putString("item", "minecraft:stone");
        own.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        for (ItemStack of : List.of(plain, own)) {
            ItemStack sized = of.copy(), waiting = of.copy();
            sized.set(DataComponents.MAX_STACK_SIZE, 16);
            CompoundTag part = new CompoundTag(), with = of == own ? data.copy() : new CompoundTag();
            part.putInt("minecraft:max_stack_size", 16);
            with.put(KEY, part);
            waiting.set(DataComponents.CUSTOM_DATA, CustomData.of(with)); // as an item comes back from an older release
            for (ItemStack changed : List.of(sized, waiting)) {
                assertEquals(byTag.getSubtypeData(of, null), byTag.getSubtypeData(changed, null));
                assertEquals(byTag.getLegacyStringSubtypeInfo(of, null), byTag.getLegacyStringSubtypeInfo(changed, null));
            }
        }
        assertNotEquals(byTag.getSubtypeData(plain, null), byTag.getSubtypeData(own, null), "the mod's own data still does");
    }

    @Test
    void anIngredientWithTagsAsksForNoneOfThem() {
        ItemStack s = samples().get("stack size");
        assertTrue(MiddleCompat.areShareTagsEqual(s, new ItemStack(Items.PAPER)));
    }
}
