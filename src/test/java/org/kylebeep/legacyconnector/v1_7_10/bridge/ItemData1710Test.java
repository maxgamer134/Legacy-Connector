package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagString;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.Unbreakable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** What a 1.7.10 mod keeps in a stack's tag and the game keeps in a component is the same thing, both ways. */
class ItemData1710Test {
    private EnchantmentWorld world;

    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void enterWorld() {
        world = new EnchantmentWorld("minecraft:mending").join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    /** One kind of data: a value a mod writes and the component it is, and another one the game writes and the tag it is. */
    enum Kind {
        NAME(Items.diamond_sword, DataComponents.CUSTOM_NAME, "{display:{Name:\"§6Old §lblade\"}}", Component.literal("§6Old §lblade"),
                "{display:{Name:\"Anvil\"}}", Component.literal("Anvil")),
        MAP_SCALE(Items.filled_map, DataComponents.MAP_POST_PROCESSING, "{map_is_scaling:1b}", net.minecraft.world.item.component.MapPostProcessing.SCALE,
                "{map_is_scaling:1b}", net.minecraft.world.item.component.MapPostProcessing.SCALE),
        LORE(Items.diamond_sword, DataComponents.LORE, "{display:{Lore:[\"§7one\",\"two\"]}}", lore("§7one", "two"),
                "{display:{Lore:[\"three\"]}}", lore("three")),
        COLOUR(Items.leather_chestplate, DataComponents.DYED_COLOR, "{display:{color:1193046}}", new DyedItemColor(0x123456, true),
                "{display:{color:255}}", new DyedItemColor(255, true)),
        SIGNED(Items.written_book, DataComponents.WRITTEN_BOOK_CONTENT, "{title:\"T\",author:\"A\",pages:[\"one\",\"two\"]}", book("T", "A", 0, "one", "two"),
                "{title:\"U\",author:\"B\",pages:[\"three\"]}", book("U", "B", 0, "three")),
        QUILL(Items.writable_book, DataComponents.WRITABLE_BOOK_CONTENT, "{pages:[\"one\",\"two\"]}", quill("one", "two"),
                "{pages:[\"three\"]}", quill("three")),
        REPAIR_COST(Items.diamond_sword, DataComponents.REPAIR_COST, "{RepairCost:3}", 3, "{RepairCost:7}", 7),
        UNBREAKABLE(Items.diamond_sword, DataComponents.UNBREAKABLE, "{Unbreakable:1b}", new Unbreakable(true), "{Unbreakable:1b}", new Unbreakable(true)),
        MODIFIERS(Items.diamond_sword, DataComponents.ATTRIBUTE_MODIFIERS,
                "{AttributeModifiers:[" + modifier("generic.attackDamage", "legacyconnector:modifier/00000000-0000-0001-0000-000000000002", 5, 0, 1, 2) + "]}",
                modifiers(Attributes.ATTACK_DAMAGE, 5, AttributeModifier.Operation.ADD_VALUE, 1, 2),
                "{AttributeModifiers:[" + modifier("generic.maxHealth", "legacyconnector:modifier/00000000-0000-0003-0000-000000000004", 0.5, 2, 3, 4) + "]}",
                modifiers(Attributes.MAX_HEALTH, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 3, 4)),
        EFFECTS(Items.potionitem, DataComponents.POTION_CONTENTS, "{CustomPotionEffects:[{Id:1b,Amplifier:2b,Duration:300,Ambient:0b}]}",
                effects(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 2, false, true)),
                "{CustomPotionEffects:[{Id:19b,Amplifier:0b,Duration:40,Ambient:1b}]}", effects(new MobEffectInstance(MobEffects.POISON, 40, 0, true, true))),
        HEAD(Items.skull, 3, DataComponents.PROFILE, "{SkullOwner:\"Someone\"}", new ResolvableProfile(Optional.of("Someone"), Optional.empty(), new PropertyMap()),
                "{SkullOwner:{Id:\"00000000-0000-0001-0000-000000000002\",Name:\"Other\",Properties:{textures:[{Value:\"v\",Signature:\"s\"}]}}}", profile());

        final Item item;
        final int damage;
        final DataComponentType<Object> type;
        final String modTag, gameTag;
        final Object modValue, gameValue;

        <T> Kind(Item item, DataComponentType<T> type, String modTag, T modValue, String gameTag, T gameValue) {
            this(item, 0, type, modTag, modValue, gameTag, gameValue);
        }

        @SuppressWarnings("unchecked")
        <T> Kind(Item item, int damage, DataComponentType<T> type, String modTag, T modValue, String gameTag, T gameValue) {
            this.item = item;
            this.damage = damage;
            this.type = (DataComponentType<Object>) type;
            this.modTag = modTag;
            this.modValue = modValue;
            this.gameTag = gameTag;
            this.gameValue = gameValue;
        }

        ItemStack stack() {
            return new ItemStack(item, 1, damage);
        }

        /** A stack a mod gave the whole tag. */
        ItemStack fromMod() {
            ItemStack stack = stack();
            stack.setTagCompound(new NBTTagCompound(tag(modTag)));
            return stack;
        }

        /** A stack the game made. */
        ItemStack fromGame() {
            ItemStack stack = stack();
            stack.mcc$modern().set(type, gameValue);
            return stack;
        }

        Object component(ItemStack stack) {
            return stack.mcc$modern().get(type);
        }

        /** What the component is on a stack nobody touched. */
        Object untouched() {
            return stack().mcc$modern().get(type);
        }
    }

    private static CompoundTag tag(String snbt) {
        try {
            return TagParser.parseTag(snbt);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(snbt, e);
        }
    }

    private static ItemLore lore(String... lines) {
        return new ItemLore(java.util.Arrays.stream(lines).<Component>map(Component::literal).toList());
    }

    private static WrittenBookContent book(String title, String author, int generation, String... pages) {
        return new WrittenBookContent(Filterable.passThrough(title), author, generation,
                java.util.Arrays.stream(pages).map(p -> Filterable.<Component>passThrough(Component.literal(p))).toList(), true);
    }

    private static WritableBookContent quill(String... pages) {
        return new WritableBookContent(java.util.Arrays.stream(pages).map(Filterable::passThrough).toList());
    }

    private static String modifier(String attribute, String name, double amount, int operation, long most, long least) {
        return "{AttributeName:\"" + attribute + "\",Name:\"" + name + "\",Amount:" + amount + "d,Operation:" + operation + ",UUIDMost:" + most + "L,UUIDLeast:" + least + "L}";
    }

    private static ItemAttributeModifiers modifiers(Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation, long most, long least) {
        var id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "modifier/" + new UUID(most, least));
        List<ItemAttributeModifiers.Entry> entries = new java.util.ArrayList<>();
        entries.add(new ItemAttributeModifiers.Entry(attribute, new AttributeModifier(id, amount, operation), EquipmentSlotGroup.ANY));
        // 1.7.10 has no name for a weapon's attack speed: its list cannot take it away
        for (var e : net.minecraft.world.item.Items.DIAMOND_SWORD.components().get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers())
            if (e.attribute().equals(Attributes.ATTACK_SPEED)) entries.add(e);
        return new ItemAttributeModifiers(entries, true);
    }

    private static PotionContents effects(MobEffectInstance... effects) {
        return new PotionContents(Optional.of(Potions.WATER), Optional.of(0xFF385DC6), List.of(effects)); // a water bottle's colour stays
    }

    private static ResolvableProfile profile() {
        var properties = new PropertyMap();
        properties.put("textures", new Property("textures", "v", "s"));
        return new ResolvableProfile(Optional.of("Other"), Optional.of(new UUID(1, 2)), properties);
    }

    /** The keys of {@code snbt} as the stack's tag has them now. */
    private static CompoundTag shown(ItemStack stack, String snbt) {
        CompoundTag out = new CompoundTag();
        NBTTagCompound now = stack.getTagCompound();
        if (now == null) return out;
        pick(tag(snbt), now.mcc$modern(), out);
        return out;
    }

    private static void pick(CompoundTag keys, CompoundTag from, CompoundTag to) {
        for (String key : keys.getAllKeys()) {
            if (key.equals("display") && from.get(key) instanceof CompoundTag d) {
                CompoundTag part = new CompoundTag();
                pick(keys.getCompound(key), d, part);
                if (!part.isEmpty()) to.put(key, part);
            } else if (from.get(key) != null) {
                to.put(key, from.get(key).copy());
            }
        }
    }

    private static CustomData custom(ItemStack stack) {
        return stack.mcc$modern().get(DataComponents.CUSTOM_DATA);
    }

    private static void removeKeys(NBTTagCompound from, CompoundTag keys) {
        for (String key : keys.getAllKeys()) {
            if (key.equals("display")) for (String part : keys.getCompound(key).getAllKeys()) from.getCompoundTag(key).removeTag(part);
            else from.removeTag(key);
        }
    }

    // ------------------------------------------------------------------ every kind

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagTheModAssignsIsTheComponent(Kind kind) {
        ItemStack stack = kind.fromMod();
        assertEquals(kind.modValue, kind.component(stack));
        assertEquals(tag(kind.modTag), shown(stack, kind.modTag));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void keysTheModWritesIntoAHeldTagAreTheComponent(Kind kind) {
        ItemStack stack = kind.stack();
        stack.setTagCompound(new NBTTagCompound());
        NBTTagCompound held = stack.getTagCompound();
        CompoundTag wanted = tag(kind.modTag);
        for (String key : wanted.getAllKeys()) held.setTag(key, new NBTTagCompound(tag(kind.modTag)).getTag(key));
        assertEquals(kind.modValue, kind.component(stack));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void whatTheGameWroteIsInTheTag(Kind kind) {
        ItemStack stack = kind.fromGame();
        assertTrue(stack.hasTagCompound());
        assertEquals(tag(kind.gameTag), shown(stack, kind.gameTag));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aNewerValueOfTheGameBeatsTheModsOwn(Kind kind) {
        ItemStack stack = kind.fromMod();
        stack.getTagCompound().setInteger("other", 1);
        stack.mcc$modern().set(kind.type, kind.gameValue);
        assertEquals(tag(kind.gameTag), shown(stack, kind.gameTag));
        stack.getTagCompound().setInteger("other", 2);
        assertEquals(kind.gameValue, kind.component(stack), "another key written");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagHeldFromBeforeDoesNotUndoTheGame(Kind kind) {
        ItemStack stack = kind.fromMod();
        NBTTagCompound held = stack.getTagCompound();
        stack.mcc$modern().set(kind.type, kind.gameValue);
        held.setInteger("other", 2);
        assertEquals(kind.gameValue, kind.component(stack));
        assertEquals(2, custom(stack).copyTag().getInt("other"));
        assertEquals(tag(kind.gameTag), shown(stack, kind.gameTag));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void whatTheModRemovesIsGone(Kind kind) {
        ItemStack stack = kind.fromGame();
        removeKeys(stack.getTagCompound(), tag(kind.gameTag));
        assertEquals(kind.untouched(), kind.component(stack));
        assertTrue(shown(stack, kind.gameTag).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aStackWithoutATagHasNone(Kind kind) {
        ItemStack stack = kind.fromGame();
        stack.setTagCompound(null);
        assertEquals(kind.untouched(), kind.component(stack));
        assertFalse(stack.hasTagCompound());
        assertEquals(kind.stack().mcc$modern().getComponentsPatch(), stack.mcc$modern().getComponentsPatch(), "stacks with a fresh one");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagAssignedWithoutTheKeyTakesItAway(Kind kind) {
        ItemStack stack = kind.fromGame();
        NBTTagCompound other = new NBTTagCompound();
        other.setInteger("other", 1);
        stack.setTagCompound(other);
        assertEquals(kind.untouched(), kind.component(stack));
        assertEquals(tag("{other:1}"), stack.getTagCompound().mcc$modern());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void whatTheGameRemovesStaysGone(Kind kind) {
        ItemStack stack = kind.fromMod();
        stack.getTagCompound().setInteger("other", 1);
        stack.mcc$modern().remove(kind.type);
        assertTrue(shown(stack, kind.modTag).isEmpty());
        stack.getTagCompound().setInteger("other", 2);
        assertNull(kind.component(stack));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aStackRebuiltFromItsTagIsTheSame(Kind kind) {
        ItemStack stack = kind.fromGame();
        ItemStack again = kind.stack();
        again.setTagCompound((NBTTagCompound) stack.getTagCompound().copy());
        assertEquals(stack.mcc$modern().getComponentsPatch(), again.mcc$modern().getComponentsPatch());
        assertTrue(ItemStack.areItemStackTagsEqual(stack, again));
        assertFalse(ItemStack.areItemStackTagsEqual(stack, kind.stack()));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void theModsAndTheGamesOwnAreTheSameItem(Kind kind) {
        ItemStack mods = kind.fromMod(), games = kind.stack();
        games.mcc$modern().set(kind.type, kind.modValue);
        assertEquals(games.mcc$modern().getComponentsPatch(), mods.mcc$modern().getComponentsPatch());
        assertTrue(ItemStack.areItemStackTagsEqual(mods, games));
    }

    /** Stacks saved before the layer turned the key into a component have it in their custom data. */
    @ParameterizedTest
    @EnumSource(Kind.class)
    void aStackSavedWithTheKeyInItsDataGetsTheComponent(Kind kind) {
        ItemStack stack = kind.stack();
        stack.mcc$modern().set(DataComponents.CUSTOM_DATA, CustomData.of(tag(kind.modTag)));
        assertEquals(tag(kind.modTag), shown(stack, kind.modTag));
        assertEquals(kind.modValue, kind.component(stack));
        assertNull(custom(stack), "nothing is kept twice");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void theTagObjectStaysTheSameWhileNothingChanges(Kind kind) {
        ItemStack stack = kind.fromGame();
        NBTTagCompound tag = stack.getTagCompound();
        assertSame(tag, stack.getTagCompound());
        tag.setInteger("other", 1);
        assertSame(tag, stack.getTagCompound());
        stack.mcc$modern().set(DataComponents.CREATIVE_SLOT_LOCK, net.minecraft.util.Unit.INSTANCE); // never saved
        assertSame(tag, stack.getTagCompound(), "a component the tag does not show");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aSaveKeepsIt(Kind kind) {
        if (kind.type.isTransient()) return; // the game acts on it at once and never saves it
        for (ItemStack stack : List.of(kind.fromMod(), kind.fromGame())) {
            var ops = net.minecraft.resources.RegistryOps.create(NbtOps.INSTANCE, org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
            Tag saved = net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, stack.mcc$modern()).getOrThrow();
            ItemStack loaded = ItemStack.mcc$wrap(net.minecraft.world.item.ItemStack.CODEC.parse(ops, saved).getOrThrow());
            assertEquals(stack.getTagCompound().mcc$modern(), loaded.getTagCompound().mcc$modern());
            assertEquals(kind.component(stack), kind.component(loaded));
        }
    }

    // ------------------------------------------------------------------ names

    @Test
    void theNameMethodsAndTheTagAreTheSameName() {
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        assertFalse(stack.hasDisplayName());
        stack.setStackDisplayName("By method");
        assertEquals("By method", stack.getTagCompound().getCompoundTag("display").getString("Name"));
        stack.getTagCompound().getCompoundTag("display").setString("Name", "By tag");
        assertTrue(stack.hasDisplayName());
        assertEquals("By tag", stack.getDisplayName());
        stack.func_135074_t();
        assertFalse(stack.hasDisplayName());
        assertFalse(stack.hasTagCompound(), "the name was all there was in the tag");
    }

    @Test
    void aStyledNameIsReadWithCodesAndKeepsItsStyle() {
        Component styled = Component.literal("Red").withStyle(ChatFormatting.RED).append(Component.literal(" bold").withStyle(ChatFormatting.BOLD));
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        stack.mcc$modern().set(DataComponents.CUSTOM_NAME, styled);
        assertEquals("§cRed§l bold", stack.getTagCompound().getCompoundTag("display").getString("Name"));
        stack.getTagCompound().setInteger("other", 1);
        assertEquals(styled, stack.mcc$modern().get(DataComponents.CUSTOM_NAME));
        ItemStack again = new ItemStack(Items.diamond_sword, 1, 0);
        again.setTagCompound((NBTTagCompound) stack.getTagCompound().copy());
        assertEquals(styled, again.mcc$modern().get(DataComponents.CUSTOM_NAME), "it travels with the tag");
    }

    // ------------------------------------------------------------------ the display tag is shared

    @Test
    void oneKeyOfTheDisplayTagLeavesTheOthers() {
        ItemStack stack = new ItemStack(Items.leather_chestplate, 1, 0);
        stack.setTagCompound(new NBTTagCompound(tag("{display:{Name:\"N\",Lore:[\"l\"],color:5,modKey:1b}}")));
        NBTTagCompound held = stack.getTagCompound().getCompoundTag("display");
        stack.mcc$modern().set(DataComponents.CUSTOM_NAME, Component.literal("Anvil"));
        held.setInteger("color", 6);
        assertEquals(Component.literal("Anvil"), stack.mcc$modern().get(DataComponents.CUSTOM_NAME));
        assertEquals(new DyedItemColor(6, true), stack.mcc$modern().get(DataComponents.DYED_COLOR));
        assertEquals(tag("{display:{Name:\"Anvil\",Lore:[\"l\"],color:6,modKey:1b}}"), stack.getTagCompound().mcc$modern());
        assertEquals("Anvil", held.getString("Name"), "the object the mod holds is up to date");
        assertEquals(tag("{display:{modKey:1b}}"), custom(stack).copyTag());
    }

    @Test
    void loreAppendedToAHeldListIsSeen() {
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        stack.setTagCompound(new NBTTagCompound());
        NBTTagCompound display = new NBTTagCompound();
        stack.getTagCompound().setTag("display", display);
        NBTTagList lines = new NBTTagList();
        display.setTag("Lore", lines);
        lines.appendTag(new NBTTagString("one"));
        lines.appendTag(new NBTTagString("two"));
        assertEquals(lore("one", "two"), stack.mcc$modern().get(DataComponents.LORE));
        assertSame(display, stack.getTagCompound().getCompoundTag("display"));
    }

    @Test
    void aValueOfAnotherTypeIsTheModsOwn() {
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        CompoundTag odd = tag("{display:{Name:3,Lore:\"text\",color:\"red\"}}");
        stack.setTagCompound(new NBTTagCompound(odd.copy()));
        assertEquals(odd, stack.getTagCompound().mcc$modern());
        assertNull(stack.mcc$modern().get(DataComponents.CUSTOM_NAME));
        assertNull(stack.mcc$modern().get(DataComponents.DYED_COLOR));
        stack.setTagCompound(new NBTTagCompound(tag("{display:5}")));
        assertEquals(tag("{display:5}"), stack.getTagCompound().mcc$modern());
    }

    // ------------------------------------------------------------------ colour

    @Test
    void theArmourMethodsAndTheTagAreTheSameColour() {
        ItemArmor chest = (ItemArmor) Items.leather_chestplate;
        ItemStack stack = new ItemStack(chest, 1, 0);
        chest.func_82813_b(stack, 77);
        assertEquals(77, stack.getTagCompound().getCompoundTag("display").getInteger("color"));
        stack.getTagCompound().getCompoundTag("display").setInteger("color", 78);
        assertTrue(chest.hasColor(stack));
        assertEquals(78, chest.getColor(stack));
        chest.removeColor(stack);
        assertFalse(chest.hasColor(stack));
        assertFalse(stack.getTagCompound() != null && stack.getTagCompound().getCompoundTag("display").hasKey("color"));
    }

    // ------------------------------------------------------------------ books

    @Test
    void bookKeysOnAnotherItemAreTheModsOwn() {
        CompoundTag own = tag("{title:\"T\",author:\"A\",pages:[\"one\"]}");
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        stack.setTagCompound(new NBTTagCompound(own.copy()));
        assertEquals(own, custom(stack).copyTag());
        assertNull(stack.mcc$modern().get(DataComponents.WRITTEN_BOOK_CONTENT));
    }

    @Test
    void aBookWrittenKeyByKeyIsWholeAtTheEnd() {
        ItemStack stack = new ItemStack(Items.written_book, 1, 0);
        stack.setTagCompound(new NBTTagCompound());
        NBTTagCompound held = stack.getTagCompound();
        NBTTagList pages = new NBTTagList();
        held.setTag("pages", pages);
        held.setString("title", "T");
        pages.appendTag(new NBTTagString("one"));
        assertEquals(tag("{title:\"T\",pages:[\"one\"]}"), held.mcc$modern(), "unfinished, kept as it is");
        held.setString("author", "A");
        assertEquals(book("T", "A", 0, "one"), stack.mcc$modern().get(DataComponents.WRITTEN_BOOK_CONTENT));
    }

    @Test
    void aTitleTooLongForTheGameIsKeptForTheMod() {
        String title = "a title of more than thirty-two characters";
        ItemStack stack = new ItemStack(Items.written_book, 1, 0);
        stack.setTagCompound(new NBTTagCompound(tag("{title:\"" + title + "\",author:\"A\",pages:[\"one\"]}")));
        var content = (WrittenBookContent) stack.mcc$modern().get(DataComponents.WRITTEN_BOOK_CONTENT);
        assertEquals(title.substring(0, WrittenBookContent.TITLE_MAX_LENGTH), content.title().raw());
        ItemStack loaded = ItemStack.mcc$wrap(stack.mcc$modern().copy());
        assertEquals(title, loaded.getTagCompound().getString("title"));
    }

    @Test
    void aCopyOfABookKeepsItsGenerationWhenAnotherKeyIsWritten() {
        ItemStack stack = new ItemStack(Items.written_book, 1, 0);
        stack.mcc$modern().set(DataComponents.WRITTEN_BOOK_CONTENT, book("T", "A", 2, "one"));
        stack.getTagCompound().setString("author", "B");
        assertEquals(book("T", "B", 2, "one"), stack.mcc$modern().get(DataComponents.WRITTEN_BOOK_CONTENT));
    }

    // ------------------------------------------------------------------ the other keys

    @Test
    void theRepairCostMethodsAndTheTagAreTheSameCost() {
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        stack.setRepairCost(4);
        assertEquals(4, stack.getTagCompound().getInteger("RepairCost"));
        stack.getTagCompound().setInteger("RepairCost", 5);
        assertEquals(5, stack.getRepairCost());
    }

    @Test
    void anUnbreakableToolTakesNoDamageAndKeepsWhatItHad() {
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 5);
        stack.setTagInfo("Unbreakable", new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagByte((byte) 1));
        assertFalse(stack.isItemStackDamageable());
        assertFalse(stack.attemptDamageItem(3, new java.util.Random(0)));
        assertEquals(5, stack.mcc$modern().getDamageValue());
        stack.getTagCompound().setBoolean("Unbreakable", false);
        assertTrue(stack.isItemStackDamageable());
        assertTrue(stack.getTagCompound().hasKey("Unbreakable"), "the mod's own false stays");
    }

    @Test
    void modifiersKeepTheirNamesAndThoseTheGameDoesNotKnow() {
        CompoundTag mods = tag("{AttributeModifiers:[" + modifier("generic.attackDamage", "Weapon modifier", 9, 0, 1, 2) + ","
                + modifier("mod.magic", "Magic", 2, 0, 3, 4) + "]}");
        ItemStack stack = new ItemStack(Items.diamond_sword, 1, 0);
        stack.setTagCompound(new NBTTagCompound(mods.copy()));
        assertEquals(modifiers(Attributes.ATTACK_DAMAGE, 9, AttributeModifier.Operation.ADD_VALUE, 1, 2), stack.mcc$modern().get(DataComponents.ATTRIBUTE_MODIFIERS));
        ItemStack loaded = ItemStack.mcc$wrap(stack.mcc$modern().copy());
        loaded.getTagCompound().setInteger("other", 1);
        loaded.getTagCompound().removeTag("other");
        assertEquals(mods, loaded.getTagCompound().mcc$modern());
        assertEquals(stack.mcc$modern().get(DataComponents.ATTRIBUTE_MODIFIERS), loaded.mcc$modern().get(DataComponents.ATTRIBUTE_MODIFIERS));
        var read = stack.getAttributeModifiers();
        assertEquals(java.util.Set.of("generic.attackDamage", "mod.magic"), read.keySet(), "the stack's own replace the item's");
    }

    @Test
    void anEffectWithoutTwinStaysInTheList() {
        CompoundTag mods = tag("{CustomPotionEffects:[{Id:1b,Amplifier:0b,Duration:20,Ambient:0b},{Id:120b,Amplifier:0b,Duration:20,Ambient:0b}]}");
        ItemStack stack = new ItemStack(Items.potionitem, 1, 0);
        stack.setTagCompound(new NBTTagCompound(mods.copy()));
        assertEquals(1, ((PotionContents) stack.mcc$modern().get(DataComponents.POTION_CONTENTS)).customEffects().size());
        assertEquals(mods, ItemStack.mcc$wrap(stack.mcc$modern().copy()).getTagCompound().mcc$modern());
    }

    @Test
    void anOwnerNameTheGameCannotSaveStaysInTheTag() {
        CompoundTag mods = tag("{SkullOwner:\"a name far too long for a player\"}");
        ItemStack stack = new ItemStack(Items.skull, 1, 3);
        stack.setTagCompound(new NBTTagCompound(mods.copy()));
        assertNull(stack.mcc$modern().get(DataComponents.PROFILE));
        assertEquals(mods, stack.getTagCompound().mcc$modern());
    }

    @Test
    void aFireworkKeepsTheModsOwnKeys() {
        CompoundTag mods = tag("{Fireworks:{Flight:2b,Explosions:[],modKey:1}}");
        ItemStack stack = new ItemStack(Items.fireworks, 1, 0);
        stack.setTagCompound(new NBTTagCompound(mods.copy()));
        assertEquals(2, ((net.minecraft.world.item.component.Fireworks) stack.mcc$modern().get(DataComponents.FIREWORKS)).flightDuration());
        assertEquals(mods, ItemStack.mcc$wrap(stack.mcc$modern().copy()).getTagCompound().mcc$modern());
    }

    private static net.minecraft.world.item.ItemStack waiting() {
        var stack = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond_sword, 1, 0);
        var tag = new net.minecraft.nbt.CompoundTag();
        var list = new net.minecraft.nbt.ListTag();
        var entry = new net.minecraft.nbt.CompoundTag();
        entry.putShort("id", (short) 16);
        entry.putShort("lvl", (short) 3);
        list.add(entry);
        tag.put("ench", list);
        stack.setTagCompound(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag));
        return stack.mcc$modern();
    }

    /** A recipe result written while mods load: the game hands out copies of it, which the mod need never look at. */
    @Test
    void aCopyMadeInAWorldHasTheEnchantmentsWrittenBeforeIt() {
        EnchantmentWorld.leave();
        net.minecraft.world.item.ItemStack result = waiting();
        var before = result.copy();
        org.kylebeep.legacyconnector.core.EnchantmentLists.copied(before);
        assertTrue(before.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty(), "no world yet");
        EnchantmentWorld now = new EnchantmentWorld("minecraft:sharpness").join();
        var crafted = result.copy();
        org.kylebeep.legacyconnector.core.EnchantmentLists.copied(crafted); // the mixin on ItemStack.copy
        assertEquals(3, now.level(crafted, net.minecraft.core.component.DataComponents.ENCHANTMENTS, "minecraft:sharpness"));
        assertNull(crafted.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
    }

    @Test
    void theGamesLevelCountsWhereAnEntryStillWaits() {
        EnchantmentWorld.leave();
        net.minecraft.world.item.ItemStack stack = waiting();
        EnchantmentWorld now = new EnchantmentWorld("minecraft:sharpness").join();
        now.enchant(stack, net.minecraft.core.component.DataComponents.ENCHANTMENTS, "minecraft:sharpness", 5);
        org.kylebeep.legacyconnector.core.EnchantmentLists.copied(stack);
        assertEquals(5, now.level(stack, net.minecraft.core.component.DataComponents.ENCHANTMENTS, "minecraft:sharpness"));
    }

    /** A mod's robe: armour of its own material that says its colour itself. */
    private static final class Robe extends ItemArmor {
        Robe() {
            super(ArmorMaterial.IRON, 0, 1);
        }

        @Override
        public int getColor(ItemStack stack) {
            var tag = stack.getTagCompound();
            return tag != null && tag.getCompoundTag("display").hasKey("color") ? tag.getCompoundTag("display").getInteger("color") : 6961280;
        }
    }

    @Test
    void aDyedRobesIconHasItsColour() {
        ItemStack dyed = new ItemStack(Items.leather_chestplate, 1, 0);
        dyed.setTagCompound(new NBTTagCompound(tag("{display:{color:2121983}}")));
        Robe robe = new Robe();
        assertTrue(robe.mcc$coloured());
        assertEquals(2121983, robe.getColorFromItemStack(dyed, 0));
        assertEquals(16777215, robe.getColorFromItemStack(dyed, 1), "the layer over the cloth");
        assertEquals(6961280, robe.getColorFromItemStack(new ItemStack(Items.leather_chestplate, 1, 0), 0));
        ItemArmor iron = new ItemArmor(ItemArmor.ArmorMaterial.IRON, 0, 1);
        assertFalse(iron.mcc$coloured());
        assertEquals(16777215, iron.getColorFromItemStack(dyed, 0));
    }
}
