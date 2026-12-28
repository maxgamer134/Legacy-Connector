package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.LockCode;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.item.component.MapItemColor;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** What a 1.12.2 mod (and a hosted 1.8.9 to 1.11.2 one) keeps in a stack's tag and the game keeps in a component is the same thing, both ways. */
class ItemData1122Test {
    private EnchantmentWorld world;

    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
        // their items, as in the game
        for (var block : List.of(legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.MOB_SPAWNER, legacyconnector.v1_12_2.net.minecraft.init.Blocks.JUKEBOX,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEACON, legacyconnector.v1_12_2.net.minecraft.init.Blocks.DIRT))
            legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(block);
    }

    @BeforeEach
    void enterWorld() {
        world = new EnchantmentWorld("minecraft:sharpness").join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    /** One kind of data: a value a mod writes and the component it is, and another one the game writes and the tag it is. */
    enum Kind {
        NAME(Items.DIAMOND_SWORD, DataComponents.CUSTOM_NAME, "{display:{Name:\"Old blade\"}}", Component.literal("Old blade"),
                "{display:{Name:\"Anvil\"}}", Component.literal("Anvil")),
        LORE(Items.DIAMOND_SWORD, DataComponents.LORE, "{display:{Lore:[\"one\",\"two\"]}}", lore("one", "two"), "{display:{Lore:[\"three\"]}}", lore("three")),
        LOC_NAME(Items.DIAMOND_SWORD, DataComponents.ITEM_NAME, "{display:{LocName:\"item.a.name\"}}", Component.translatable("item.a.name"),
                "{display:{LocName:\"item.b.name\"}}", Component.translatable("item.b.name")),
        COLOUR(Items.LEATHER_CHESTPLATE, DataComponents.DYED_COLOR, "{display:{color:1193046}}", new DyedItemColor(0x123456, true),
                "{display:{color:255}}", new DyedItemColor(255, true)),
        QUILL(Items.WRITABLE_BOOK, DataComponents.WRITABLE_BOOK_CONTENT, "{pages:[\"one\",\"two\"]}", quill("one", "two"), "{pages:[\"three\"]}", quill("three")),
        REPAIR_COST(Items.DIAMOND_SWORD, DataComponents.REPAIR_COST, "{RepairCost:3}", 3, "{RepairCost:7}", 7),
        UNBREAKABLE(Items.DIAMOND_SWORD, DataComponents.UNBREAKABLE, "{Unbreakable:1b}", new Unbreakable(true), "{Unbreakable:1b}", new Unbreakable(true)),
        MODIFIERS(Items.DIAMOND_SWORD, DataComponents.ATTRIBUTE_MODIFIERS,
                "{AttributeModifiers:[" + modifier("generic.attackSpeed", "legacyconnector:modifier/00000000-0000-0001-0000-000000000002", 5, 0, 1, 2, ",Slot:\"mainhand\"") + "]}",
                modifiers(Attributes.ATTACK_SPEED, 5, AttributeModifier.Operation.ADD_VALUE, 1, 2, EquipmentSlotGroup.MAINHAND),
                "{AttributeModifiers:[" + modifier("generic.maxHealth", "legacyconnector:modifier/00000000-0000-0003-0000-000000000004", 0.5, 2, 3, 4, "") + "]}",
                modifiers(Attributes.MAX_HEALTH, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 3, 4, EquipmentSlotGroup.ANY)),
        POTION(Items.POTION, DataComponents.POTION_CONTENTS, "{Potion:\"minecraft:long_swiftness\",CustomPotionColor:255}",
                new PotionContents(Optional.of(Potions.LONG_SWIFTNESS), Optional.of(255), List.of()),
                "{CustomPotionEffects:[{Id:19b,Amplifier:1b,Duration:40,Ambient:0b,ShowParticles:1b,CurativeItems:[{id:\"minecraft:milk_bucket\",Count:1b,Damage:0s}]}]}",
                new PotionContents(Optional.empty(), Optional.empty(), List.of(new MobEffectInstance(MobEffects.POISON, 40, 1, false, true)))),
        HEAD(Items.PLAYER_HEAD, DataComponents.PROFILE, "{SkullOwner:\"Someone\"}", new ResolvableProfile(Optional.of("Someone"), Optional.empty(), new PropertyMap()),
                "{SkullOwner:{Id:\"00000000-0000-0001-0000-000000000002\",Name:\"Other\",Properties:{textures:[{Value:\"v\",Signature:\"s\"}]}}}", profile()),
        STAR(Items.FIREWORK_STAR, DataComponents.FIREWORK_EXPLOSION, "{Explosion:{Type:1b,Colors:[I;255],Flicker:0b,Trail:0b}}", explosion(FireworkExplosion.Shape.LARGE_BALL, 255),
                "{Explosion:{Type:4b,Colors:[I;7],Flicker:0b,Trail:0b}}", explosion(FireworkExplosion.Shape.BURST, 7)),
        CHEST(Items.CHEST, DataComponents.CONTAINER, "{BlockEntityTag:{Items:[{Slot:1b,id:\"minecraft:diamond\",Count:3b,Damage:0s}]}}",
                ItemContainerContents.fromItems(List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 3))),
                "{BlockEntityTag:{Items:[{Slot:0b,id:\"minecraft:stick\",Count:1b,Damage:0s}]}}", ItemContainerContents.fromItems(List.of(new ItemStack(Items.STICK)))),
        LOOT(Items.CHEST, DataComponents.CONTAINER_LOOT, "{BlockEntityTag:{LootTable:\"minecraft:chests/simple_dungeon\",LootTableSeed:5L}}", loot("chests/simple_dungeon", 5),
                "{BlockEntityTag:{LootTable:\"minecraft:chests/desert_pyramid\"}}", loot("chests/desert_pyramid", 0)),
        LOCK(Items.CHEST, DataComponents.LOCK, "{BlockEntityTag:{Lock:\"key\"}}", new LockCode("key"), "{BlockEntityTag:{Lock:\"other\"}}", new LockCode("other")),
        FURNACE(Items.FURNACE, DataComponents.BLOCK_ENTITY_DATA, "{BlockEntityTag:{id:\"minecraft:furnace\",BurnTime:200s,CookTime:5s}}",
                CustomData.of(tag("{id:\"minecraft:furnace\",BurnTime:200s,CookTime:5s}")), "{BlockEntityTag:{id:\"minecraft:furnace\",BurnTime:7s}}",
                CustomData.of(tag("{id:\"minecraft:furnace\",BurnTime:7s}"))),
        MAP_ICONS(Items.FILLED_MAP, DataComponents.MAP_DECORATIONS, "{Decorations:[{type:8b,id:\"+\",x:10.0d,z:-20.0d,rot:180.0d}]}",
                new MapDecorations(Map.of("+", new MapDecorations.Entry(MapDecorationTypes.WOODLAND_MANSION, 10, -20, 180))),
                "{Decorations:[{type:4b,id:\"x\",x:1.0d,z:2.0d,rot:0.0d}]}", new MapDecorations(Map.of("x", new MapDecorations.Entry(MapDecorationTypes.TARGET_X, 1, 2, 0)))),
        MAP_COLOUR(Items.FILLED_MAP, DataComponents.MAP_COLOR, "{display:{MapColor:5393476}}", new MapItemColor(5393476), "{display:{MapColor:7}}", new MapItemColor(7)),
        MAP_SCALE(Items.FILLED_MAP, DataComponents.MAP_POST_PROCESSING, "{map_scale_direction:1}", MapPostProcessing.SCALE, "{map_scale_direction:1}", MapPostProcessing.SCALE);

        final Item item;
        final DataComponentType<Object> type;
        final String modTag, gameTag;
        final Object modValue, gameValue;

        @SuppressWarnings("unchecked")
        <T> Kind(Item item, DataComponentType<T> type, String modTag, T modValue, String gameTag, T gameValue) {
            this.item = item;
            this.type = (DataComponentType<Object>) type;
            this.modTag = modTag;
            this.modValue = modValue;
            this.gameTag = gameTag;
            this.gameValue = gameValue;
        }

        ItemStack stack() {
            ItemStack stack = new ItemStack(item);
            if (item == Items.FILLED_MAP) stack.set(DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(0)); // its damage: a 1.12.2 map has a number
            return stack;
        }

        ItemStack fromMod() {
            ItemStack stack = stack();
            Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag(modTag)));
            return stack;
        }

        ItemStack fromGame() {
            ItemStack stack = stack();
            stack.set(type, gameValue);
            return stack;
        }

        Object untouched() {
            return stack().get(type);
        }
    }

    private static CompoundTag tag(String snbt) {
        try {
            return TagParser.parseCompoundFully(snbt);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(snbt, e);
        }
    }

    private static SeededContainerLoot loot(String table, long seed) {
        return new SeededContainerLoot(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace(table)), seed);
    }

    private static ItemLore lore(String... lines) {
        return new ItemLore(Arrays.stream(lines).<Component>map(Component::literal).toList());
    }

    private static WritableBookContent quill(String... pages) {
        return new WritableBookContent(Arrays.stream(pages).map(Filterable::passThrough).toList());
    }

    private static FireworkExplosion explosion(FireworkExplosion.Shape shape, int colour) {
        return new FireworkExplosion(shape, it.unimi.dsi.fastutil.ints.IntList.of(colour), it.unimi.dsi.fastutil.ints.IntList.of(), false, false);
    }

    private static String modifier(String attribute, String name, double amount, int operation, long most, long least, String more) {
        return "{AttributeName:\"" + attribute + "\",Name:\"" + name + "\",Amount:" + amount + "d,Operation:" + operation + ",UUIDMost:" + most + "L,UUIDLeast:" + least + "L" + more + "}";
    }

    private static ItemAttributeModifiers modifiers(Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation, long most, long least, EquipmentSlotGroup slot) {
        var id = Identifier.fromNamespaceAndPath("legacyconnector", "modifier/" + new UUID(most, least));
        return new ItemAttributeModifiers(List.of(new ItemAttributeModifiers.Entry(attribute, new AttributeModifier(id, amount, operation), slot)), true);
    }

    private static ResolvableProfile profile() {
        var properties = new PropertyMap();
        properties.put("textures", new Property("textures", "v", "s"));
        return new ResolvableProfile(Optional.of("Other"), Optional.of(new UUID(1, 2)), properties);
    }

    private static CompoundTag shown(ItemStack stack) {
        NBTTagCompound now = Stacks1122.view(stack).getTagCompound();
        return now == null ? new CompoundTag() : now.mcc$modern();
    }

    /** A mod's edit of the view's tag, flushed as at the end of its call. */
    private static void write(ItemStack stack, String key, int value) {
        var view = Stacks1122.view(stack);
        view.setTagInfo(key, new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt(value));
        view.mcc$commit();
    }

    private static CompoundTag with(String snbt, int other) {
        CompoundTag out = tag(snbt);
        out.putInt("other", other);
        return out;
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack legacy(Kind kind, String snbt) {
        var out = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(Stacks1122.fromModern(kind.stack()).getItem(), 1, Stacks1122.fromModern(kind.stack()).getMetadata());
        out.setTagCompound(new NBTTagCompound(tag(snbt)));
        return out;
    }

    // ------------------------------------------------------------------ the live view

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagTheModAssignsIsTheComponent(Kind kind) {
        ItemStack stack = kind.fromMod();
        assertEquals(kind.modValue, stack.get(kind.type));
        assertEquals(tag(kind.modTag), shown(stack));
        ItemStack games = kind.stack();
        games.set(kind.type, kind.modValue);
        assertEquals(games.getComponentsPatch(), stack.getComponentsPatch(), "the same item as the game's own");
    }

    /** {@code stack.setTagCompound(new NBTTagCompound()); stack.getTagCompound().setTag(...)}, with the changes written back in between. */
    @ParameterizedTest
    @EnumSource(Kind.class)
    void anEmptyTagTheModSetsIsThereToWriteTo(Kind kind) {
        ItemStack stack = kind.stack();
        var view = Stacks1122.view(stack);
        NBTTagCompound mine = new NBTTagCompound();
        view.setTagCompound(mine);
        assertSame(mine, view.getTagCompound());
        view.mcc$commit();
        assertSame(mine, view.getTagCompound());
        for (String key : tag(kind.modTag).keySet()) mine.setTag(key, new NBTTagCompound(tag(kind.modTag)).getTag(key));
        view.mcc$commit();
        assertEquals(kind.modValue, stack.get(kind.type));
        assertSame(mine, view.getTagCompound());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void whatTheGameWroteIsInTheTag(Kind kind) {
        assertEquals(tag(kind.gameTag), shown(kind.fromGame()));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aNewerValueOfTheGameBeatsTheModsOwn(Kind kind) {
        ItemStack stack = kind.fromMod();
        write(stack, "other", 1);
        stack.set(kind.type, kind.gameValue);
        assertEquals(with(kind.gameTag, 1), shown(stack));
        write(stack, "other", 2);
        assertEquals(kind.gameValue, stack.get(kind.type), "another key written");
        assertEquals(with(kind.gameTag, 2), shown(stack));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagHeldFromBeforeDoesNotUndoTheGame(Kind kind) {
        ItemStack stack = kind.fromMod();
        var view = Stacks1122.view(stack);
        NBTTagCompound held = view.getTagCompound();
        stack.set(kind.type, kind.gameValue);
        held.setInteger("other", 2);
        view.mcc$commit();
        assertEquals(kind.gameValue, stack.get(kind.type));
        assertEquals(2, stack.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("other", 0));
        assertEquals(with(kind.gameTag, 2), shown(stack));
        assertSame(held, view.getTagCompound());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void whatTheModRemovesIsGone(Kind kind) {
        ItemStack stack = kind.fromGame();
        write(stack, "other", 1);
        var view = Stacks1122.view(stack);
        for (String key : tag(kind.gameTag).keySet()) view.getTagCompound().removeTag(key);
        view.mcc$commit();
        assertEquals(kind.untouched(), stack.get(kind.type));
        assertEquals(tag("{other:1}"), shown(stack));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aStackWithoutATagHasNone(Kind kind) {
        ItemStack stack = kind.fromGame();
        var view = Stacks1122.view(stack);
        view.getTagCompound();
        view.setTagCompound(null);
        assertTrue(ItemStack.isSameItemSameComponents(kind.stack(), stack), () -> stack.getComponentsPatch().toString());
        assertFalse(view.hasTagCompound());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void whatTheGameRemovesStaysGone(Kind kind) {
        ItemStack stack = kind.fromMod();
        write(stack, "other", 1);
        stack.remove(kind.type);
        assertEquals(tag("{other:1}"), shown(stack));
        write(stack, "other", 2);
        assertNull(stack.get(kind.type));
    }

    /** Stacks saved before the layer turned the key into a component have it in their custom data. */
    @ParameterizedTest
    @EnumSource(Kind.class)
    void aKeyInTheSavedDataBecomesTheComponent(Kind kind) {
        ItemStack stack = kind.stack();
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag(kind.modTag)));
        assertEquals(tag(kind.modTag), shown(stack));
        write(stack, "other", 1);
        assertEquals(kind.modValue, stack.get(kind.type));
        assertEquals(tag("{other:1}"), stack.get(DataComponents.CUSTOM_DATA).copyTag());
    }

    // ------------------------------------------------------------------ the converted copy

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aCopyIsTheSameBothWays(Kind kind) {
        ItemStack made = Stacks1122.toModern(legacy(kind, kind.modTag)), games = kind.stack();
        games.set(kind.type, kind.modValue);
        assertEquals(games.getComponentsPatch(), made.getComponentsPatch());
        var copy = Stacks1122.fromModern(kind.fromGame());
        assertEquals(tag(kind.gameTag), copy.getTagCompound().mcc$modern());
        assertEquals(kind.fromGame().getComponentsPatch(), Stacks1122.toModern(copy).getComponentsPatch());
        assertEquals(kind.fromGame().getComponentsPatch(), Stacks1122.toModern(copy.copy()).getComponentsPatch(), "a legacy copy of it");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aCopyChangedByTheModIsWhatTheModMadeOfIt(Kind kind) {
        var copy = Stacks1122.fromModern(kind.fromGame());
        copy.setTagCompound(new NBTTagCompound(tag(kind.modTag)));
        assertEquals(kind.modValue, Stacks1122.toModern(copy).get(kind.type));
        copy = Stacks1122.fromModern(kind.fromGame());
        copy.setTagCompound(null);
        assertTrue(ItemStack.isSameItemSameComponents(kind.stack(), Stacks1122.toModern(copy)));
    }

    // ------------------------------------------------------------------ what one side cannot say

    @Test
    void aStyledNameTheOldTextCannotSayStaysOnTheStack() {
        Component styled = Component.literal("Rune").withStyle(Style.EMPTY.withFont(Identifier.withDefaultNamespace("alt")).withColor(0x123456));
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.CUSTOM_NAME, styled);
        write(stack, "other", 1);
        assertEquals(styled, stack.get(DataComponents.CUSTOM_NAME));
        assertEquals(styled, Stacks1122.toModern(Stacks1122.fromModern(stack)).get(DataComponents.CUSTOM_NAME));
    }

    @Test
    void formattingCodesReadBackAsTheyWereWritten() {
        for (String text : List.of("\u00a7cRed \u00a7lbold", "\u00a7r\u00a7cRed", "\u00a7c\u00a7cRed", "plain")) {
            ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
            Stacks1122.view(stack).setStackDisplayName(text);
            assertEquals(text, shown(stack).getCompoundOrEmpty("display").getStringOr("Name", ""));
            assertNull(stack.get(DataComponents.CUSTOM_DATA), text);
            stack.remove(DataComponents.CUSTOM_NAME);
            assertFalse(Stacks1122.view(stack).hasDisplayName(), text);
        }
    }

    @Test
    void theModsOwnKeysBesideVanillasStay() {
        String own = "{display:{Name:\"n\",glow:1b},BlockEntityTag:{energy:5,Items:[{Slot:0b,id:\"minecraft:stick\",Count:1b,Damage:0s}]}}";
        ItemStack stack = new ItemStack(Items.CHEST);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag(own)));
        assertEquals(tag(own), shown(stack));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("m"));
        write(stack, "other", 1);
        assertEquals(tag("{display:{Name:\"m\",glow:1b},BlockEntityTag:{energy:5,Items:[{Slot:0b,id:\"minecraft:stick\",Count:1b,Damage:0s}]},other:1}"), shown(stack));
    }

    @Test
    void modifiersOfUnknownAttributesAndTheirNamesStay() {
        String own = "{AttributeModifiers:[" + modifier("generic.attackDamage", "Weapon modifier", 9, 0, 1, 2, "") + "," + modifier("mod.magic", "Magic", 2, 0, 3, 4, "") + "]}";
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag(own)));
        assertEquals(modifiers(Attributes.ATTACK_DAMAGE, 9, AttributeModifier.Operation.ADD_VALUE, 1, 2, EquipmentSlotGroup.ANY), stack.get(DataComponents.ATTRIBUTE_MODIFIERS));
        assertEquals(tag(own), shown(stack.copy()));
    }

    @Test
    void anUnknownPotionStaysInTheTag() {
        String own = "{Potion:\"somemod:gone\"}";
        ItemStack stack = new ItemStack(Items.POTION);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag(own)));
        assertEquals(tag(own), shown(stack.copy()));
    }

    @Test
    void anUnbreakableToolTakesNoDamageAndKeepsWhatItHad() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.setDamageValue(5);
        write(stack, "Unbreakable", 1);
        var view = Stacks1122.view(stack);
        assertFalse(view.isItemStackDamageable());
        assertEquals(5, view.getItemDamage());
        assertEquals(5, Stacks1122.fromModern(stack).getItemDamage());
        assertEquals(5, Stacks1122.toModern(Stacks1122.fromModern(stack)).getDamageValue());
    }

    /** An item 1.12.2 never had: the copy of its components legacy code can carry around is not the item's data. */
    @Test
    void writingToALaterItemLeavesNoCopyOfItsComponents() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("n"));
        for (int i = 1; i < 4; i++) {
            write(stack, "other", i);
            assertEquals(tag("{other:" + i + "}"), stack.get(DataComponents.CUSTOM_DATA).copyTag());
            stack = stack.copy();
        }
        assertEquals(stack.getComponentsPatch(), Stacks1122.toModern(Stacks1122.fromModern(stack)).getComponentsPatch());
    }

    // ------------------------------------------------------------------ hidden tooltip parts, adventure mode

    @Test
    void hideFlagsAreTheTooltipFlagsOfTheComponents() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag("{Unbreakable:1b,HideFlags:38}"))); // modifiers, unbreakable, other
        assertEquals(new Unbreakable(false), stack.get(DataComponents.UNBREAKABLE));
        assertFalse(stack.get(DataComponents.ATTRIBUTE_MODIFIERS).showInTooltip());
        assertTrue(stack.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP));
        assertEquals(tag("{Unbreakable:1b,HideFlags:38}"), shown(stack), "the item's own modifiers are not the stack's");
        var view = Stacks1122.view(stack);
        view.getTagCompound().removeTag("HideFlags");
        view.mcc$commit();
        assertEquals(new Unbreakable(true), stack.get(DataComponents.UNBREAKABLE));
        view.setTagCompound(null);
        assertTrue(stack.getComponentsPatch().isEmpty(), () -> stack.getComponentsPatch().toString());
    }

    @Test
    void whatTheGameHidesIsInTheFlags() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        assertEquals(tag("{Unbreakable:1b,HideFlags:4}"), shown(stack));
        assertEquals(stack.getComponentsPatch(), Stacks1122.toModern(Stacks1122.fromModern(stack)).getComponentsPatch());
    }

    @Test
    void aFlagWrittenBeforeWhatItHidesIsKeptForIt() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        write(stack, "HideFlags", 1);
        assertEquals(tag("{HideFlags:1}"), shown(stack));
        world.enchant(stack, DataComponents.ENCHANTMENTS, "minecraft:sharpness", 2);
        write(stack, "other", 1);
        assertEquals(stack.get(DataComponents.ENCHANTMENTS).withTooltip(false), stack.get(DataComponents.ENCHANTMENTS));
        assertEquals(1, shown(stack).getIntOr("HideFlags", 0));
        assertEquals(2, world.level(stack, DataComponents.ENCHANTMENTS, "minecraft:sharpness"));
    }

    @Test
    void enchantmentsAndTheFlagHidingThemInOneTag() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag("{ench:[{id:16s,lvl:2s}],HideFlags:1}")));
        assertEquals(2, world.level(stack, DataComponents.ENCHANTMENTS, "minecraft:sharpness"));
        assertEquals(stack.get(DataComponents.ENCHANTMENTS).withTooltip(false), stack.get(DataComponents.ENCHANTMENTS));
        assertEquals(tag("{ench:[{id:16s,lvl:2s}],HideFlags:1}"), shown(stack));
        assertEquals(stack.getComponentsPatch(), Stacks1122.toModern(Stacks1122.fromModern(stack)).getComponentsPatch());
    }

    @Test
    void theBlocksAdventureModeAllowsAreTheComponents() {
        String own = "{CanDestroy:[\"minecraft:dirt\"],CanPlaceOn:[\"minecraft:obsidian\",\"somemod:gone\"]}";
        ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag(own)));
        assertTrue(stack.has(DataComponents.CAN_BREAK));
        assertTrue(stack.has(DataComponents.CAN_PLACE_ON));
        assertEquals(tag(own), shown(stack.copy()));
        ItemStack games = new ItemStack(Items.DIAMOND_PICKAXE);
        games.set(DataComponents.CAN_BREAK, new net.minecraft.world.item.AdventureModePredicate(
                List.of(net.minecraft.advancements.criterion.BlockPredicate.Builder.block().of(net.minecraft.world.level.block.Blocks.OBSIDIAN).build()), true));
        assertEquals(tag("{CanDestroy:[\"minecraft:obsidian\"]}"), shown(games));
        var view = Stacks1122.view(stack);
        view.setTagCompound(null);
        assertTrue(stack.getComponentsPatch().isEmpty());
    }

    @Test
    void aRocketsFlightAndExplosionsAreItsTag() {
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag("{Fireworks:{Flight:2b,Explosions:[{Type:1b,Colors:[I;255]}]}}")));
        assertEquals(new Fireworks(2, List.of(explosion(FireworkExplosion.Shape.LARGE_BALL, 255))), stack.get(DataComponents.FIREWORKS));
        assertEquals(tag("{Fireworks:{Flight:2b,Explosions:[{Type:1b,Colors:[I;255]}]}}"), shown(stack.copy()));
        stack.set(DataComponents.FIREWORKS, new Fireworks(3, List.of()));
        assertEquals(tag("{Fireworks:{Flight:3b,Explosions:[]}}"), shown(stack));
    }

    // ------------------------------------------------------------------ data for the block or entity an item places

    private static ItemStack given(Item item, String snbt) {
        ItemStack stack = new ItemStack(item);
        Stacks1122.view(stack).setTagCompound(new NBTTagCompound(tag(snbt)));
        return stack;
    }

    private static CompoundTag placed(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
    }

    private static ItemStack withData(Item item, DataComponentType<CustomData> type, String snbt) {
        ItemStack stack = new ItemStack(item);
        stack.set(type, CustomData.of(tag(snbt)));
        return stack;
    }

    @Test
    void aSignsLinesArePlacedAndReadBack() {
        String own = "{BlockEntityTag:{Text1:\"{\\\"text\\\":\\\"one\\\"}\",Text2:\"two words\"}}";
        ItemStack stack = given(Items.OAK_SIGN, own);
        var lines = org.kylebeep.legacyconnector.core.OldNbt.list(placed(stack).getCompoundOrEmpty("front_text"), "messages", 8);
        assertEquals("minecraft:sign", placed(stack).getStringOr("id", ""));
        assertEquals(List.of("one", "two words", "", ""), lines.stream().map(t -> Component.Serializer.fromJson(org.kylebeep.legacyconnector.core.OldNbt.string(t), net.minecraft.core.RegistryAccess.EMPTY).getString()).toList());
        assertEquals(tag(own), shown(stack.copy()));
        ItemStack games = withData(Items.OAK_SIGN, DataComponents.BLOCK_ENTITY_DATA,
                "{id:\"minecraft:sign\",is_waxed:1b,front_text:{color:\"red\",messages:['{\"text\":\"a\"}','\"\"','\"\"','\"\"']},back_text:{messages:['\"b\"','\"\"','\"\"','\"\"']}}");
        CompoundTag old = shown(games).getCompoundOrEmpty("BlockEntityTag");
        assertEquals("{\"text\":\"a\"}", old.getStringOr("Text1", ""));
        assertFalse(old.contains("front_text"));
        var view = Stacks1122.view(games);
        view.getTagCompound().getCompoundTag("BlockEntityTag").setString("Text2", "\"new\"");
        view.mcc$commit();
        assertEquals("\"new\"", org.kylebeep.legacyconnector.core.OldNbt.string(org.kylebeep.legacyconnector.core.OldNbt.list(placed(games).getCompoundOrEmpty("front_text"), "messages", 8), 1));
        assertEquals("red", placed(games).getCompoundOrEmpty("front_text").getStringOr("color", ""), "1.12.2 has no word for it");
        assertTrue(placed(games).contains("back_text") && placed(games).getBooleanOr("is_waxed", false));
    }

    @Test
    void theMobsOfASpawnerChangeTheirFormBothWays() {
        CompoundTag old = tag("{SpawnData:{id:\"minecraft:zombie_pigman\",CustomName:\"Guard\",HandItems:[{id:\"minecraft:bow\",Count:1b,Damage:0s},{}]},"
                + "SpawnPotentials:[{Weight:3,Entity:{id:\"minecraft:zombie_pigman\",CustomName:\"Guard\"}}]}");
        CompoundTag now = SpawnerNbt1122.toModern(old);
        CompoundTag mob = now.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity");
        assertEquals("minecraft:zombified_piglin", mob.getStringOr("id", ""));
        assertEquals("\"Guard\"", mob.getStringOr("CustomName", ""));
        assertEquals("{count:1,id:\"minecraft:bow\"}", org.kylebeep.legacyconnector.core.OldNbt.list(mob, "HandItems", 10).getCompoundOrEmpty(0).toString());
        assertEquals(now, SpawnerNbt1122.toModern(now));
        CompoundTag back = SpawnerNbt1122.toLegacy(now);
        assertEquals(old.get("SpawnPotentials"), back.get("SpawnPotentials"));
        assertEquals("Guard", back.getCompoundOrEmpty("SpawnData").getStringOr("CustomName", ""));
        assertEquals("minecraft:bow", org.kylebeep.legacyconnector.core.OldNbt.list(back.getCompoundOrEmpty("SpawnData"), "HandItems", 10).getCompoundOrEmpty(0).getStringOr("id", ""));
    }

    @Test
    void aSpawnersMobIsPlacedAndReadBack() {
        for (String mob : List.of("minecraft:zombie_pigman", "somemod:ghost")) {
            String own = "{BlockEntityTag:{Delay:20s,SpawnData:{id:\"" + mob + "\"},SpawnPotentials:[{Weight:2,Entity:{id:\"" + mob + "\"}}]}}";
            ItemStack stack = given(Items.SPAWNER, own);
            String now = mob.startsWith("minecraft") ? "minecraft:zombified_piglin" : mob;
            assertEquals(now, placed(stack).getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity").getStringOr("id", ""));
            CompoundTag potential = org.kylebeep.legacyconnector.core.OldNbt.list(placed(stack), "SpawnPotentials", 10).getCompoundOrEmpty(0);
            assertEquals(now, potential.getCompoundOrEmpty("data").getCompoundOrEmpty("entity").getStringOr("id", ""));
            assertEquals(2, potential.getIntOr("weight", 0));
            assertEquals(tag(own), shown(stack.copy()));
            CompoundTag old = shown(withData(Items.SPAWNER, DataComponents.BLOCK_ENTITY_DATA,
                    "{id:\"minecraft:mob_spawner\",SpawnData:{entity:{id:\"" + now + "\"}}}")).getCompoundOrEmpty("BlockEntityTag");
            assertEquals(tag("{id:\"minecraft:mob_spawner\",SpawnData:{id:\"" + mob + "\"}}"), old);
        }
    }

    @Test
    void theDiscInAJukeboxAndTheEffectsOfABeacon() {
        String disc = "{BlockEntityTag:{RecordItem:{id:\"minecraft:record_13\",Count:1b,Damage:0s}}}";
        ItemStack stack = given(Items.JUKEBOX, disc);
        assertEquals("minecraft:music_disc_13", placed(stack).getCompoundOrEmpty("RecordItem").getStringOr("id", ""));
        assertEquals(tag(disc), shown(stack.copy()));
        assertEquals("minecraft:record_13", shown(withData(Items.JUKEBOX, DataComponents.BLOCK_ENTITY_DATA,
                "{id:\"minecraft:jukebox\",RecordItem:{id:\"minecraft:music_disc_13\",count:1}}")).getCompoundOrEmpty("BlockEntityTag").getCompoundOrEmpty("RecordItem").getStringOr("id", ""));
        ItemStack beacon = given(Items.BEACON, "{BlockEntityTag:{Primary:1,Secondary:10,Levels:4}}");
        assertEquals("minecraft:speed", placed(beacon).getStringOr("primary_effect", ""));
        assertEquals("minecraft:regeneration", placed(beacon).getStringOr("secondary_effect", ""));
        assertEquals(tag("{BlockEntityTag:{Primary:1,Secondary:10,Levels:4}}"), shown(beacon.copy()));
        assertEquals(1, shown(withData(Items.BEACON, DataComponents.BLOCK_ENTITY_DATA, "{id:\"minecraft:beacon\",primary_effect:\"minecraft:speed\"}")).getCompoundOrEmpty("BlockEntityTag").getIntOr("Primary", 0));
    }

    @Test
    void aBlockWithoutDataOfItsOwnKeepsTheTagAsItIs() {
        ItemStack stack = given(Items.DIRT, "{BlockEntityTag:{energy:5}}");
        assertFalse(stack.has(DataComponents.BLOCK_ENTITY_DATA));
        assertEquals(tag("{BlockEntityTag:{energy:5}}"), shown(stack.copy()));
    }

    @Test
    void anEggsEntityIsItsTag() {
        assertEquals(tag("{EntityTag:{id:\"minecraft:zombie\"}}"), shown(new ItemStack(Items.ZOMBIE_SPAWN_EGG)));
        assertEquals(tag("{EntityTag:{id:\"minecraft:zombie_pigman\"}}"), shown(new ItemStack(Items.ZOMBIFIED_PIGLIN_SPAWN_EGG)));
        ItemStack stack = given(Items.PIG_SPAWN_EGG, "{EntityTag:{id:\"minecraft:illusion_illager\",CustomName:\"Bob\"}}"); // it has no egg of its own
        CompoundTag data = stack.get(DataComponents.ENTITY_DATA).copyTag();
        assertEquals("minecraft:illusioner", data.getStringOr("id", ""));
        assertEquals("Bob", Component.Serializer.fromJson(data.getStringOr("CustomName", ""), net.minecraft.core.RegistryAccess.EMPTY).getString());
        assertEquals(tag("{EntityTag:{id:\"minecraft:illusion_illager\",CustomName:\"Bob\"}}"), shown(stack.copy()));
        stack.set(DataComponents.ENTITY_DATA, CustomData.of(tag("{id:\"minecraft:illusioner\",CustomName:'\"Al\"',NoAI:1b}")));
        assertEquals(tag("{EntityTag:{id:\"minecraft:illusion_illager\",CustomName:\"Al\",NoAI:1b}}"), shown(stack));
    }

    /** The game reads these keys today; its upgrade of old saves would make them too, but costs seconds and stays in memory. */
    @Test
    void whatAnEggsMobHoldsAndHasIsConvertedWithoutTheSaveUpgrade() {
        String own = "{EntityTag:{id:\"minecraft:zombie_pigman\",HandItems:[{id:\"minecraft:record_13\",Count:1b,Damage:0s},{}],"
                + "Attributes:[{Name:\"generic.maxHealth\",Base:40.0d,Modifiers:[{Name:\"m\",Amount:2.0d,Operation:0,UUIDMost:1L,UUIDLeast:2L}]}],"
                + "ActiveEffects:[{Id:1b,Amplifier:2b,Duration:60,Ambient:0b,ShowParticles:1b,CurativeItems:[{id:\"minecraft:milk_bucket\",Count:1b,Damage:0s}]}],Passengers:[{id:\"minecraft:illusion_illager\",CustomName:\"Al\"}]}}";
        assertFalse(PlacedData1122.needsUpgrade(tag(own).getCompoundOrEmpty("EntityTag")));
        CompoundTag made = given(Items.ZOMBIFIED_PIGLIN_SPAWN_EGG, own).get(DataComponents.ENTITY_DATA).copyTag();
        assertEquals("minecraft:zombified_piglin", made.getStringOr("id", ""));
        assertEquals("minecraft:music_disc_13", org.kylebeep.legacyconnector.core.OldNbt.list(made, "HandItems", 10).getCompoundOrEmpty(0).getStringOr("id", ""));
        assertEquals(tag("{}"), org.kylebeep.legacyconnector.core.OldNbt.list(made, "HandItems", 10).getCompoundOrEmpty(1));
        CompoundTag health = org.kylebeep.legacyconnector.core.OldNbt.list(made, "attributes", 10).getCompoundOrEmpty(0);
        assertEquals("minecraft:generic.max_health", health.getStringOr("id", ""));
        assertEquals(40, health.getDoubleOr("base", 0.0));
        assertEquals("add_value", org.kylebeep.legacyconnector.core.OldNbt.list(health, "modifiers", 10).getCompoundOrEmpty(0).getStringOr("operation", ""));
        CompoundTag effect = org.kylebeep.legacyconnector.core.OldNbt.list(made, "active_effects", 10).getCompoundOrEmpty(0);
        assertEquals("minecraft:speed", effect.getStringOr("id", ""));
        assertEquals(60, effect.getIntOr("duration", 0));
        assertEquals(tag("{l:[\"milk\",\"protected_by_totem\"]}").get("l"), effect.get("neoforge:cures"), "in one order: equal eggs would differ; and an effect saved without any has no cure");
        CompoundTag rider = org.kylebeep.legacyconnector.core.OldNbt.list(made, "Passengers", 10).getCompoundOrEmpty(0);
        assertEquals("minecraft:illusioner", rider.getStringOr("id", ""));
        assertEquals("\"Al\"", rider.getStringOr("CustomName", ""));
        for (String gone : List.of("Attributes", "ActiveEffects")) assertFalse(made.contains(gone), gone);
        assertEquals(tag(own).get("EntityTag"), shown(given(Items.ZOMBIFIED_PIGLIN_SPAWN_EGG, own).copy()).get("EntityTag")); // the rest is a stand-in's copy of its components
        // what the game says itself, a mod reads in the old form
        CompoundTag seen = shown(withData(Items.ZOMBIFIED_PIGLIN_SPAWN_EGG, DataComponents.ENTITY_DATA, made.toString())).getCompoundOrEmpty("EntityTag");
        for (String same : List.of("id", "HandItems", "ActiveEffects", "Passengers")) assertEquals(tag(own).getCompoundOrEmpty("EntityTag").get(same), seen.get(same), same);
        CompoundTag old = org.kylebeep.legacyconnector.core.OldNbt.list(seen, "Attributes", 10).getCompoundOrEmpty(0);
        assertEquals("generic.maxHealth", old.getStringOr("Name", ""));
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(old, "Modifiers", 10).getCompoundOrEmpty(0).getLongOr("UUIDLeast", 0L));
        assertTrue(PlacedData1122.needsUpgrade(tag("{Passengers:[{OwnerUUID:\"x\"}]}")), "the rare rest is the game's");
    }

    @Test
    void anEggOfAnUnknownEntityKeepsItsName() {
        String own = "{EntityTag:{id:\"somemod:gone\"}}";
        ItemStack stack = given(Items.PIG_SPAWN_EGG, own);
        assertFalse(stack.has(DataComponents.ENTITY_DATA));
        assertEquals(tag(own), shown(stack.copy()));
    }

    /** Written straight into the saved data, by a stack from before the layer knew the key. */
    @Test
    void anEntityInAnEggsSavedDataIsMadeItsComponent() {
        ItemStack stack = withData(Items.PIG_SPAWN_EGG, DataComponents.CUSTOM_DATA, "{EntityTag:{id:\"minecraft:illusion_illager\",NoAI:1b}}");
        assertEquals(tag("{EntityTag:{id:\"minecraft:illusion_illager\",NoAI:1b}}"), shown(stack));
        write(stack, "other", 1);
        assertEquals("minecraft:illusioner", stack.get(DataComponents.ENTITY_DATA).copyTag().getStringOr("id", ""));
        assertEquals(tag("{other:1}"), stack.get(DataComponents.CUSTOM_DATA).copyTag());
    }

    @Test
    void anEggWithTheOldNameOfAnEntityBecomesThatEntitysEgg() {
        var legacy = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(Stacks1122.view(new ItemStack(Items.PIG_SPAWN_EGG)).getItem());
        legacy.setTagCompound(new NBTTagCompound(tag("{EntityTag:{id:\"zombie_pigman\"}}")));
        ItemStack made = Stacks1122.toModern(legacy);
        assertTrue(made.is(Items.ZOMBIFIED_PIGLIN_SPAWN_EGG));
        assertFalse(made.has(DataComponents.ENTITY_DATA));
    }

    @Test
    void whatAnArmourStandIsPlacedWith() {
        String own = "{EntityTag:{Small:1b,ShowArms:1b}}";
        ItemStack stack = given(Items.ARMOR_STAND, own);
        assertEquals(tag("{id:\"minecraft:armor_stand\",Small:1b,ShowArms:1b}"), stack.get(DataComponents.ENTITY_DATA).copyTag());
        assertEquals(tag(own), shown(stack.copy()));
        assertTrue(shown(new ItemStack(Items.ARMOR_STAND)).isEmpty());
        assertNull(stack.get(DataComponents.CUSTOM_DATA));
    }

    @Test
    void aMapIconTheOldGameDidNotHaveStaysOnTheMap() {
        ItemStack stack = new ItemStack(Items.FILLED_MAP);
        var village = new MapDecorations.Entry(MapDecorationTypes.DESERT_VILLAGE, 3, 4, 0);
        stack.set(DataComponents.MAP_DECORATIONS, new MapDecorations(Map.of("v", village)));
        assertTrue(shown(stack).isEmpty());
        var view = Stacks1122.view(stack);
        view.setTagCompound(new NBTTagCompound(tag("{Decorations:[{type:9b,id:\"m\",x:1.0d,z:2.0d,rot:0.0d}]}")));
        assertEquals(Map.of("v", village, "m", new MapDecorations.Entry(MapDecorationTypes.OCEAN_MONUMENT, 1, 2, 0)), stack.get(DataComponents.MAP_DECORATIONS).decorations());
    }

    @Test
    void theOlderKeyForAMapToGrow() {
        ItemStack stack = given(Items.FILLED_MAP, "{map_is_scaling:1b}");
        assertEquals(MapPostProcessing.SCALE, stack.get(DataComponents.MAP_POST_PROCESSING));
        assertEquals(tag("{map_scale_direction:1}"), shown(stack.copy()));
        stack.remove(DataComponents.MAP_POST_PROCESSING); // the game made the bigger map: it must not grow again
        assertTrue(shown(stack).isEmpty());
        assertTrue(stack.getComponentsPatch().isEmpty());
    }

    /** A flag the game changed is in the tag too: what a stack is compared by is its whole patch. */
    @Test
    void aTooltipFlagTheGameChangesShows() {
        ItemStack stack = given(Items.DIAMOND_SWORD, "{Unbreakable:1b}");
        assertEquals(0, shown(stack).getIntOr("HideFlags", 0));
        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        assertEquals(4, shown(stack).getIntOr("HideFlags", 0));
    }

    private static net.minecraft.world.item.ItemStack waiting() {
        var stack = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND_SWORD);
        var tag = new net.minecraft.nbt.CompoundTag();
        var list = new net.minecraft.nbt.ListTag();
        var entry = new net.minecraft.nbt.CompoundTag();
        entry.putShort("id", (short) 16);
        entry.putShort("lvl", (short) 3);
        list.add(entry);
        tag.put("ench", list);
        stack.setTagCompound(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
        return Stacks1122.toModern(stack);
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
}
