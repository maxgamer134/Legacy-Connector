package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Every key a 1.14.4 to 1.20.1 stack tag had for data 1.21.1 keeps in a component: written, read, removed, saved, and what it cannot name kept. */
class ItemTagKeys1201Test {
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

    private static CompoundTag tagOf(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.getTag(stack);
        return tag == null ? new CompoundTag() : tag.copy();
    }

    private static CompoundTag custom(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    // ------------------------------------------------------------------ one round trip per key

    private record Case(String name, Item item, String tag, DataComponentType<?>... components) {}

    private static final String UUID_1 = "[I;1,2,3,4]";

    private static List<Case> cases() {
        return List.of(
                new Case("Damage", Items.IRON_SWORD, "{Damage:5}", DataComponents.DAMAGE),
                new Case("RepairCost", Items.IRON_SWORD, "{Damage:0,RepairCost:3}", DataComponents.REPAIR_COST),
                new Case("Unbreakable", Items.STICK, "{Unbreakable:1b}", DataComponents.UNBREAKABLE),
                new Case("CustomModelData", Items.STICK, "{CustomModelData:7}", DataComponents.CUSTOM_MODEL_DATA),
                new Case("map", Items.FILLED_MAP, "{map:7}", DataComponents.MAP_ID),
                new Case("Enchantments", Items.STICK, "{Enchantments:[{id:\"minecraft:sharpness\",lvl:3s}]}", DataComponents.ENCHANTMENTS),
                new Case("StoredEnchantments", Items.ENCHANTED_BOOK, "{StoredEnchantments:[{id:\"minecraft:mending\",lvl:1s}]}", DataComponents.STORED_ENCHANTMENTS),
                new Case("display.Name", Items.STICK, "{display:{Name:'\"Rod\"'}}", DataComponents.CUSTOM_NAME),
                new Case("display.Lore", Items.STICK, "{display:{Lore:['\"One\"','\"Two\"']}}", DataComponents.LORE),
                new Case("display.color", Items.LEATHER_BOOTS, "{Damage:0,display:{color:1122867}}", DataComponents.DYED_COLOR),
                new Case("display.LocName", Items.STICK, "{display:{LocName:\"item.example\"}}", DataComponents.ITEM_NAME),
                new Case("display.MapColor", Items.FILLED_MAP, "{display:{MapColor:3830373}}", DataComponents.MAP_COLOR),
                new Case("HideFlags", Items.STICK, "{HideFlags:36,Unbreakable:1b}", DataComponents.HIDE_ADDITIONAL_TOOLTIP, DataComponents.UNBREAKABLE),
                new Case("AttributeModifiers", Items.STICK, "{AttributeModifiers:[{AttributeName:\"minecraft:generic.max_health\","
                        + "Name:\"legacyconnector:modifier/00000001-0000-0002-0000-000300000004\",Amount:4.0d,Operation:1,UUID:" + UUID_1 + ",Slot:\"head\"}]}",
                        DataComponents.ATTRIBUTE_MODIFIERS),
                new Case("CanDestroy", Items.STICK, "{CanDestroy:[\"minecraft:stone\",\"minecraft:furnace[lit=true]\"]}", DataComponents.CAN_BREAK),
                new Case("CanPlaceOn", Items.STONE, "{CanPlaceOn:[\"minecraft:dirt\"]}", DataComponents.CAN_PLACE_ON),
                new Case("BlockStateTag", Items.FURNACE, "{BlockStateTag:{lit:\"true\"}}", DataComponents.BLOCK_STATE),
                new Case("BlockEntityTag", Items.FURNACE, "{BlockEntityTag:{id:\"minecraft:furnace\",BurnTime:20s}}", DataComponents.BLOCK_ENTITY_DATA),
                new Case("BlockEntityTag.Patterns", Items.WHITE_BANNER, "{BlockEntityTag:{Patterns:[{Pattern:\"bs\",Color:14},{Pattern:\"cre\",Color:0}]}}",
                        DataComponents.BANNER_PATTERNS),
                new Case("BlockEntityTag.Base", Items.SHIELD, "{Damage:0,BlockEntityTag:{Base:11,Patterns:[{Pattern:\"bo\",Color:4}]}}",
                        DataComponents.BASE_COLOR, DataComponents.BANNER_PATTERNS),
                new Case("BlockEntityTag.Lock", Items.CHEST, "{BlockEntityTag:{Lock:\"key\"}}", DataComponents.LOCK),
                new Case("BlockEntityTag.sherds", Items.DECORATED_POT,
                        "{BlockEntityTag:{sherds:[\"minecraft:angler_pottery_sherd\",\"minecraft:brick\",\"minecraft:brick\",\"minecraft:brick\"]}}", DataComponents.POT_DECORATIONS),
                new Case("BlockEntityTag.Bees", Items.BEEHIVE,
                        "{BlockEntityTag:{Bees:[{EntityData:{id:\"minecraft:bee\"},TicksInHive:5,MinOccupationTicks:600}]}}", DataComponents.BEES),
                new Case("EntityTag", Items.PAINTING, "{EntityTag:{id:\"minecraft:painting\",variant:\"minecraft:kebab\"}}", DataComponents.ENTITY_DATA),
                new Case("Potion", Items.POTION, "{Potion:\"minecraft:long_swiftness\"}", DataComponents.POTION_CONTENTS),
                new Case("CustomPotion", Items.SPLASH_POTION, "{CustomPotionColor:255,CustomPotionEffects:[{Id:24,\"forge:id\":\"minecraft:glowing\",Amplifier:1b,Duration:200,"
                        + "Ambient:0b,ShowParticles:1b,ShowIcon:1b}]}", DataComponents.POTION_CONTENTS),
                new Case("written book", Items.WRITTEN_BOOK, "{title:\"T\",author:\"A\",generation:2,resolved:1b,pages:['\"One\"','\"Two\"']}", DataComponents.WRITTEN_BOOK_CONTENT),
                new Case("book and quill", Items.WRITABLE_BOOK, "{pages:[\"One\",\"Two\"]}", DataComponents.WRITABLE_BOOK_CONTENT),
                new Case("Fireworks", Items.FIREWORK_ROCKET, "{Fireworks:{Flight:3b,Explosions:[{Type:4b,Colors:[I;255,7],FadeColors:[I;9],Trail:1b,Flicker:1b}]}}",
                        DataComponents.FIREWORKS),
                new Case("Explosion", Items.FIREWORK_STAR, "{Explosion:{Type:1b,Colors:[I;255]}}", DataComponents.FIREWORK_EXPLOSION),
                new Case("SkullOwner name", Items.PLAYER_HEAD, "{SkullOwner:\"Someone\"}", DataComponents.PROFILE),
                new Case("SkullOwner", Items.PLAYER_HEAD, "{SkullOwner:{Id:" + UUID_1 + ",Name:\"Someone\",Properties:{textures:[{Value:\"abc\",Signature:\"s\"}]}}}",
                        DataComponents.PROFILE),
                new Case("Trim", Items.IRON_HELMET, "{Damage:0,Trim:{material:\"minecraft:gold\",pattern:\"minecraft:coast\"}}", DataComponents.TRIM),
                new Case("Effects", Items.SUSPICIOUS_STEW, "{Effects:[{EffectId:16,\"forge:effect_id\":\"minecraft:night_vision\",EffectDuration:100}]}",
                        DataComponents.SUSPICIOUS_STEW_EFFECTS),
                new Case("Decorations", Items.FILLED_MAP, "{Decorations:[{id:\"+\",type:26b,x:10.0d,z:20.0d,rot:180.0d}]}", DataComponents.MAP_DECORATIONS),
                new Case("Lodestone", Items.COMPASS, "{LodestonePos:{X:1,Y:2,Z:3},LodestoneDimension:\"minecraft:the_nether\",LodestoneTracked:1b}",
                        DataComponents.LODESTONE_TRACKER),
                new Case("instrument", Items.GOAT_HORN, "{instrument:\"minecraft:ponder_goat_horn\"}", DataComponents.INSTRUMENT),
                new Case("Recipes", Items.KNOWLEDGE_BOOK, "{Recipes:[\"minecraft:stick\"]}", DataComponents.RECIPES),
                new Case("DebugProperty", Items.DEBUG_STICK, "{DebugProperty:{\"minecraft:furnace\":\"lit\"}}", DataComponents.DEBUG_STICK_STATE));
    }

    @TestFactory
    Stream<DynamicTest> everyKeyGoesBothWays() {
        return cases().stream().map(c -> DynamicTest.dynamicTest(c.name(), () -> roundTrip(c)));
    }

    private static void roundTrip(Case c) {
        MigrateContext.remember(world);
        CompoundTag tag = nbt(c.tag());
        ItemStack set = new ItemStack(c.item());
        ItemStackNbt.setTag(set, tag);
        for (DataComponentType<?> type : c.components()) {
            assertNotNull(set.get(type), "setTag did not write " + type);
            assertNotEquals(set.getPrototype().get(type), set.get(type), "setTag did not write " + type);
        }
        assertEquals(new CompoundTag(), custom(set), "nothing is left over");
        assertEquals(tag, tagOf(set), "read back");

        // the same keys put one by one into the tag a mod asked for
        ItemStack put = new ItemStack(c.item());
        for (String key : tag.keySet()) ItemStackNbt.getOrCreateTag(put).put(key, tag.get(key).copy());
        for (DataComponentType<?> type : c.components()) assertEquals(set.get(type), put.get(type), "getOrCreateTag().put");

        // saved and loaded, in 1.21.1's form and in the 1.20.1 form
        ItemStack loaded = org.kylebeep.legacyconnector.core.OldStacks.parse(world, org.kylebeep.legacyconnector.core.OldStacks.save(set, world)).orElseThrow();
        assertTrue(ItemStack.isSameItemSameComponents(set, loaded), "saved and loaded: " + loaded.getComponentsPatch());
        assertEquals(tag, tagOf(loaded));
        CompoundTag old = new CompoundTag();
        old.putString("id", BuiltInRegistries.ITEM.getKey(c.item()).toString());
        old.putByte("Count", (byte) 1);
        old.put("tag", tag);
        assertTrue(ItemStack.isSameItemSameComponents(set, ItemStackNbt.of(old)), "read from the old form");

        // a write of the mod's own key leaves the components alone
        Object[] before = Stream.of(c.components()).map(set::get).toArray();
        ItemStackNbt.getOrCreateTag(set).putInt("example", 1);
        CompoundTag whole = tagOf(set);
        whole.putInt("example", 2);
        ItemStackNbt.setTag(set, whole);
        for (int i = 0; i < before.length; i++) assertSame(before[i], set.get(c.components()[i]), "an unrelated write");
        assertEquals(2, ItemStackNbt.getTag(set).getIntOr("example", 0));

        // removed key by key, and as a whole
        for (String key : tag.keySet()) ItemStackNbt.getOrCreateTag(put).remove(key);
        for (DataComponentType<?> type : c.components()) assertEquals(put.getPrototype().get(type), put.get(type), "removed");
        ItemStackNbt.setTag(set, null);
        assertTrue(ItemStack.isSameItemSameComponents(new ItemStack(c.item()), set), "cleared: " + set.getComponentsPatch());
    }

    // ------------------------------------------------------------------ content that has containers of stacks (compared by content: the saved form has both spellings)

    @Test
    void aCrossbowsProjectilesGoBothWays() {
        ItemStack bow = new ItemStack(Items.CROSSBOW);
        // vanilla's own order: the list first, then the flag
        ItemStackNbt.getOrCreateTag(bow).put("ChargedProjectiles", nbt("{l:[{id:\"minecraft:arrow\",Count:1b}]}").get("l"));
        assertTrue(bow.getOrDefault(DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.EMPTY).isEmpty(), "not charged yet");
        ItemStackNbt.getOrCreateTag(bow).putBoolean("Charged", true);
        assertTrue(bow.get(DataComponents.CHARGED_PROJECTILES).contains(Items.ARROW));
        CompoundTag tag = ItemStackNbt.getTag(bow);
        assertTrue(tag.getBooleanOr("Charged", false));
        assertEquals("minecraft:arrow", org.kylebeep.legacyconnector.core.OldNbt.list(tag, "ChargedProjectiles", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("id", ""));
        tag.putBoolean("Charged", false);
        assertTrue(bow.get(DataComponents.CHARGED_PROJECTILES).isEmpty());
        org.kylebeep.legacyconnector.core.OldNbt.list(tag, "ChargedProjectiles", Tag.TAG_COMPOUND).clear();
        assertTrue(org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(bow), "ChargedProjectiles", Tag.TAG_COMPOUND).isEmpty());
    }

    @Test
    void aBundlesItemsGoBothWays() {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        CompoundTag tag = ItemStackNbt.getOrCreateTag(bundle);
        tag.put("Items", new ListTag());
        org.kylebeep.legacyconnector.core.OldNbt.list(tag, "Items", Tag.TAG_COMPOUND).add(0, nbt("{id:\"minecraft:stone\",Count:5b}"));
        assertEquals(5, bundle.get(DataComponents.BUNDLE_CONTENTS).getItemUnsafe(0).getCount());
        assertEquals("minecraft:stone", org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(bundle), "Items", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("id", ""));
        ItemStackNbt.removeTagKey(bundle, "Items");
        assertTrue(bundle.get(DataComponents.BUNDLE_CONTENTS).isEmpty());
    }

    // ------------------------------------------------------------------ what the other side cannot name

    @Test
    void anUnknownEnchantmentStaysNextToAKnownOne() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{Enchantments:[{id:\"minecraft:sharpness\",lvl:3s},{id:\"gone:curse\",lvl:2s}]}"));
        assertEquals(1, stack.getEnchantments().size());
        CompoundTag tag = tagOf(stack);
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(tag, "Enchantments", Tag.TAG_COMPOUND).size());
        // the known one changes, the unknown one stays, also through a save
        org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(stack), "Enchantments", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).putShort("lvl", (short) 5);
        ItemStack loaded = org.kylebeep.legacyconnector.core.OldStacks.parse(world, org.kylebeep.legacyconnector.core.OldStacks.save(stack, world)).orElseThrow();
        assertEquals(5, loaded.getEnchantments().getLevel(world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS)));
        assertTrue(tagOf(loaded).toString().contains("gone:curse"));
    }

    @Test
    void oneChangedEnchantmentListLeavesTheOtherAndTheTooltipFlag() {
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        var sharpness = world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
        var mending = world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
        var m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        m.set(sharpness, 2);
        stack.set(DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
        stack.set(DataComponents.ENCHANTMENTS, m.toImmutable().withTooltip(false));
        ItemEnchantments stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        CompoundTag whole = tagOf(stack);
        org.kylebeep.legacyconnector.core.OldNbt.list(whole, "Enchantments", Tag.TAG_COMPOUND).add(nbt("{id:\"minecraft:mending\",lvl:1s}"));
        ItemStackNbt.setTag(stack, whole);
        assertSame(stored, stack.get(DataComponents.STORED_ENCHANTMENTS));
        ItemEnchantments now = stack.get(DataComponents.ENCHANTMENTS);
        assertEquals(1, now.getLevel(mending));
        assertEquals(2, now.getLevel(sharpness));
        assertEquals(now.withTooltip(false), now, "still hidden in the tooltip");
    }

    @Test
    void theEnchantmentRenamedSinceIsRead() {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        ItemStackNbt.setTag(stack, nbt("{Enchantments:[{id:\"minecraft:sweeping\",lvl:2s}]}"));
        assertEquals(2, stack.getEnchantments().getLevel(world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SWEEPING_EDGE)));
    }

    @Test
    void anEntryOfNoEnchantmentMakesTheItemGlint() {
        // the 1.14 to 1.20.1 way to a glint without an enchantment: Enchantments:[{}]
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{Enchantments:[{}]}"));
        assertTrue(stack.hasFoil());
        assertEquals(1, org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(stack), "Enchantments", Tag.TAG_COMPOUND).size());
        ItemStackNbt.getTag(stack).remove("Enchantments");
        assertFalse(stack.hasFoil());
        assertNull(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
    }

    @Test
    void nativeModifiersKeepTheirIdWhenAModAddsOne() {
        ItemStack stack = new ItemStack(Items.STICK);
        Identifier id = Identifier.fromNamespaceAndPath("example", "reach");
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY.withModifierAdded(Attributes.LUCK,
                new AttributeModifier(id, 2, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.HAND));
        CompoundTag tag = ItemStackNbt.getTag(stack);
        assertNotNull(tag);
        org.kylebeep.legacyconnector.core.OldNbt.list(tag, "AttributeModifiers", Tag.TAG_COMPOUND).add(nbt("{AttributeName:\"generic.armor\",Name:\"x\",Amount:1.0d,Operation:0,UUID:" + UUID_1 + "}"));
        org.kylebeep.legacyconnector.core.OldNbt.list(tag, "AttributeModifiers", Tag.TAG_COMPOUND).add(nbt("{AttributeName:\"gone:attribute\",Name:\"x\",Amount:1.0d,Operation:0,UUID:" + UUID_1 + "}"));
        List<ItemAttributeModifiers.Entry> entries = stack.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers();
        assertEquals(2, entries.size());
        assertEquals(id, entries.get(0).modifier().id());
        assertEquals(EquipmentSlotGroup.HAND, entries.get(0).slot());
        assertEquals(Attributes.ARMOR, entries.get(1).attribute());
        assertEquals(3, org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(stack), "AttributeModifiers", Tag.TAG_COMPOUND).size());
    }

    @Test
    void modifiersInThe1152FormAreRead() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{AttributeModifiers:[{AttributeName:\"generic.maxHealth\",Name:\"x\",Amount:4.0d,Operation:0,UUIDMost:5L,UUIDLeast:6L}]}"));
        var entry = stack.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().get(0);
        assertEquals(Attributes.MAX_HEALTH, entry.attribute());
        assertEquals("modifier/" + new java.util.UUID(5, 6), entry.modifier().id().getPath());
    }

    @Test
    void namesAndPatternsTheGameDoesNotKnowAreKept() {
        ItemStack stack = new ItemStack(Items.WHITE_BANNER);
        String text = "{BlockEntityTag:{id:\"minecraft:banner\",Patterns:[{Pattern:\"bs\",Color:1},{Pattern:\"gone_pattern\",Color:2}]},"
                + "CanPlaceOn:[\"minecraft:dirt\",\"gone:block\"],display:{Name:'{broken',other:1b},Trim:{material:\"gone:m\",pattern:\"gone:p\"}}";
        ItemStackNbt.setTag(stack, nbt(text));
        CompoundTag tag = tagOf(stack);
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(tag.getCompoundOrEmpty("BlockEntityTag"), "Patterns", Tag.TAG_COMPOUND).size());
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(tag, "CanPlaceOn", Tag.TAG_STRING).size());
        assertEquals("{broken", tag.getCompoundOrEmpty("display").getStringOr("Name", ""));
        assertTrue(tag.getCompoundOrEmpty("display").getBooleanOr("other", false));
        assertEquals("gone:m", tag.getCompoundOrEmpty("Trim").getStringOr("material", ""));
        org.kylebeep.legacyconnector.core.OldStacks.parse(world, org.kylebeep.legacyconnector.core.OldStacks.save(stack, world)).orElseThrow();
    }

    @Test
    void aBookTooLongForTheComponentStillSaves() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        String title = "x".repeat(60);
        CompoundTag tag = nbt("{author:\"A\",pages:['\"One\"']}");
        tag.putString("title", title);
        ItemStackNbt.setTag(book, tag);
        ItemStack loaded = org.kylebeep.legacyconnector.core.OldStacks.parse(world, org.kylebeep.legacyconnector.core.OldStacks.save(book, world)).orElseThrow();
        assertEquals("A", loaded.get(DataComponents.WRITTEN_BOOK_CONTENT).author());
        assertEquals(title, ItemStackNbt.getTag(loaded).getStringOr("title", ""));
    }

    /** {@code if (!hasTag()) setTag({BlockEntityTag:{}}); getTag().getCompound("BlockEntityTag").put(...)}, as tank items of 1.19.2 mods fill themselves. */
    @Test
    void anEmptyCompoundAModPutsInStaysAndTakesTheNextWrite() {
        for (net.minecraft.world.level.ItemLike item : List.of(Items.FURNACE, Items.STICK, Items.CHEST, Items.WHITE_BANNER)) {
            ItemStack stack = new ItemStack(item);
            ItemStackNbt.setTag(stack, nbt("{BlockEntityTag:{}}"));
            assertTrue(ItemStackNbt.hasTag(stack), () -> item + " has a tag");
            assertEquals(nbt("{BlockEntityTag:{}}"), ItemStackNbt.getTag(stack).copy());
            ItemStackNbt.getTag(stack).getCompoundOrEmpty("BlockEntityTag").put("tank", nbt("{Amount:1000}"));
            assertEquals(1000, ItemStackNbt.getTag(stack).getCompoundOrEmpty("BlockEntityTag").getCompoundOrEmpty("tank").getIntOr("Amount", 0));
        }
        ItemStack named = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(named, nbt("{display:{}}"));
        assertTrue(ItemStackNbt.hasTag(named));
        ItemStackNbt.getTag(named).getCompoundOrEmpty("display").putString("Name", "{\"text\":\"x\"}");
        assertEquals("x", named.get(DataComponents.CUSTOM_NAME).getString());
        assertEquals(nbt("{display:{Name:'{\"text\":\"x\"}'}}").getCompoundOrEmpty("display").keySet(),
                ItemStackNbt.getTag(named).getCompoundOrEmpty("display").keySet());
    }

    @Test
    void aBlockEntityTagOnAnItemThatPlacesNothingIsKept() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{BlockEntityTag:{x:1}}"));
        assertEquals(1, ItemStackNbt.getTag(stack).getCompoundOrEmpty("BlockEntityTag").getIntOr("x", 0));
        org.kylebeep.legacyconnector.core.OldStacks.parse(world, org.kylebeep.legacyconnector.core.OldStacks.save(stack, world)).orElseThrow();
    }

    @Test
    void aModsOwnKeyOnItsOwnItemIsNotTakenForVanillas() {
        // title, pages, Items, Effects... belong to vanilla only on the items vanilla reads them from
        CompoundTag tag = nbt("{title:\"T\",pages:[\"p\"],Items:[{Slot:1b}],Effects:[{a:1}],Fireworks:{a:1},Decorations:[{a:1}],SkullOwner:\"x\",Charged:1b,Potion:\"mine\","
                + "instrument:\"harp\",Recipes:[\"a\"],Damage:4}");
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, tag);
        assertEquals(tag, custom(stack));
        assertEquals(tag, tagOf(stack));
    }

    // ------------------------------------------------------------------ the tag a mod holds

    @Test
    void nestedTagsOfGetOrCreateTagWriteThrough() {
        ItemStack stack = new ItemStack(Items.LEATHER_BOOTS);
        ItemStackNbt.getOrCreateTagElement(stack, "display").putInt("color", 0x112233);
        assertEquals(0x112233, stack.get(DataComponents.DYED_COLOR).rgb());
        CompoundTag display = ItemStackNbt.getOrCreateTagElement(stack, "display");
        ListTag lore = new ListTag();
        lore.add(StringTag.valueOf("\"Line\""));
        display.put("Lore", lore);
        assertEquals("Line", stack.get(DataComponents.LORE).lines().get(0).getString());
        // the tag stays live when the game changes the stack meanwhile, and a later write does not undo that change
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        assertEquals("\"Named\"", display.getStringOr("Name", ""));
        display.putInt("color", 5);
        assertEquals("Named", stack.get(DataComponents.CUSTOM_NAME).getString());
        assertEquals(5, stack.get(DataComponents.DYED_COLOR).rgb());
        assertNull(stack.get(DataComponents.CUSTOM_DATA), "a stack dyed through its tag equals one dyed by the game");
    }

    @Test
    void aCastOfGetWritesThroughToo() {
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        ItemStackNbt.setTag(stack, nbt("{Fireworks:{Flight:2b,Explosions:[{Type:0b,Colors:[I;1]}]}}"));
        CompoundTag fireworks = (CompoundTag) ItemStackNbt.getTag(stack).get("Fireworks");
        for (Tag t : (ListTag) fireworks.get("Explosions")) ((CompoundTag) t).putIntArray("Colors", new int[] {9});
        fireworks.putByte("Flight", (byte) 3);
        var component = stack.get(DataComponents.FIREWORKS);
        assertEquals(3, component.flightDuration());
        assertEquals(List.of(9), component.explosions().get(0).colors());
    }

    @Test
    void typedWritesReachTheirComponents() {
        ItemStack potion = new ItemStack(Items.POTION);
        ItemStackNbt.getOrCreateTag(potion).putString("Potion", "minecraft:healing");
        ItemStackNbt.getOrCreateTag(potion).putInt("CustomPotionColor", 77);
        var contents = potion.get(DataComponents.POTION_CONTENTS);
        assertEquals(77, contents.customColor().orElseThrow());
        assertTrue(contents.is(net.minecraft.world.item.alchemy.Potions.HEALING));
        assertEquals("minecraft:healing", ItemStackNbt.getTag(potion).getStringOr("Potion", ""));
        assertEquals(77, ItemStackNbt.getTag(potion).getIntOr("CustomPotionColor", 0));
        assertTrue(org.kylebeep.legacyconnector.core.OldNbt.contains(ItemStackNbt.getTag(potion), "CustomPotionColor", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER));
    }

    @Test
    void hideFlagsWorkInEitherOrder() {
        for (boolean flagsFirst : new boolean[] {true, false}) {
            ItemStack stack = new ItemStack(Items.STICK);
            CompoundTag tag = ItemStackNbt.getOrCreateTag(stack);
            if (flagsFirst) tag.putInt("HideFlags", 4 | 8 | 1);
            tag.putBoolean("Unbreakable", true);
            tag.put("CanDestroy", nbt("{l:[\"minecraft:stone\"]}").get("l"));
            tag.put("Enchantments", nbt("{l:[{id:\"minecraft:sharpness\",lvl:1s}]}").get("l"));
            if (!flagsFirst) tag.putInt("HideFlags", 4 | 8 | 1);
            assertFalse(stack.get(DataComponents.UNBREAKABLE).showInTooltip(), "flags first: " + flagsFirst);
            assertFalse(stack.get(DataComponents.CAN_BREAK).showInTooltip());
            assertEquals(stack.getEnchantments().withTooltip(false), stack.getEnchantments());
            assertEquals(13, ItemStackNbt.getTag(stack).getIntOr("HideFlags", 0));
            tag.putInt("HideFlags", 0);
            assertTrue(stack.get(DataComponents.UNBREAKABLE).showInTooltip());
            assertTrue(stack.get(DataComponents.CAN_BREAK).showInTooltip());
        }
    }

    @Test
    void hiddenDefaultModifiersAreNotTheStacksOwn() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        ItemStackNbt.getOrCreateTag(sword).putInt("HideFlags", 2);
        assertFalse(sword.get(DataComponents.ATTRIBUTE_MODIFIERS).showInTooltip());
        assertEquals(2, sword.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().size());
        assertFalse(ItemStackNbt.getTag(sword).contains("AttributeModifiers"));
    }

    @Test
    void aStackSetToTheTagItHasStillStacks() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{display:{Name:'\"Rod\"'}}"));
        ItemStack named = new ItemStack(Items.STICK);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Rod"));
        assertTrue(ItemStack.isSameItemSameComponents(named, stack), stack.getComponentsPatch().toString());
    }

    @Test
    void theListOfGetEnchantmentTagsIsTheStacks() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{Enchantments:[{id:\"minecraft:sharpness\",lvl:3s},{id:\"minecraft:mending\",lvl:1s}]}"));
        org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat.enchantmentTags(stack).removeIf(t -> ((CompoundTag) t).getStringOr("id", "").equals("minecraft:mending"));
        assertEquals(1, stack.getEnchantments().size());
    }

    @Test
    void aNestedTagAModHoldsFollowsWhatTheGameChanges() {
        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackNbt.setTag(stack, nbt("{display:{Name:'\"Rod\"',Lore:['\"One\"']}}"));
        CompoundTag display = ItemStackNbt.getTag(stack).getCompoundOrEmpty("display");
        ListTag lore = org.kylebeep.legacyconnector.core.OldNbt.list(display, "Lore", Tag.TAG_STRING);
        stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(Component.literal("One"), Component.literal("Two"))));
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(display, "Lore", Tag.TAG_STRING).size());
        assertEquals(2, lore.size(), "the list itself");
        lore.add(StringTag.valueOf("\"Three\""));
        assertEquals(3, stack.get(DataComponents.LORE).lines().size());
        assertEquals("Rod", stack.getHoverName().getString());
    }

    @Test
    void effectsAreNumberedAsBefore() {
        var speed = net.minecraft.world.effect.MobEffects.SPEED;
        assertEquals(1, org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.effectGetId(speed.value()));
        assertSame(speed.value(), org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.effectById(1));
        var effect = org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.loadEffect(nbt("{Id:1b,Amplifier:2b,Duration:40}"));
        assertEquals(speed.value(), effect.getEffect().value());
        assertEquals(2, effect.getAmplifier());
        // what a mod saves now is read as well
        CompoundTag saved = org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.saveEffect(effect, new CompoundTag());
        assertEquals(effect, org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.loadEffect(saved));
    }

    // ------------------------------------------------------------------ data written before a world exists

    private static ItemStack writtenWithoutAWorld(net.minecraft.world.item.Item item, String text) {
        MigrateContext.reset();
        ItemStack stack = new ItemStack(item);
        ItemStackNbt.setTag(stack, nbt(text));
        assertEquals(nbt(text), ItemStackNbt.getTag(stack).copy());
        return stack;
    }

    private static final String[][] WAITING = {
            {"diamond_sword", "{Damage:0,Enchantments:[{id:\"minecraft:sharpness\",lvl:3s}]}"},
            {"enchanted_book", "{StoredEnchantments:[{id:\"minecraft:mending\",lvl:1s}]}"},
            {"iron_helmet", "{Damage:0,Trim:{material:\"minecraft:gold\",pattern:\"minecraft:coast\"}}"},
            {"shield", "{Damage:0,BlockEntityTag:{Base:11,Patterns:[{Pattern:\"bo\",Color:4}]}}"},
            {"white_banner", "{BlockEntityTag:{id:\"minecraft:banner\",Patterns:[{Pattern:\"bs\",Color:14}]}}"}};

    /** A mod's recipe result: made while mods load, copied by the game, never read by the mod. The copy is what the same tag gives in the world. */
    @TestFactory
    java.util.stream.Stream<DynamicTest> aCopyMadeInTheWorldHasTheComponents() {
        return java.util.Arrays.stream(WAITING).map(w -> DynamicTest.dynamicTest(w[0], () -> {
            var item = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(w[0]));
            ItemStack result = writtenWithoutAWorld(item, w[1]);
            ItemStack early = result.copy();
            ItemStackNbt.unshareCopy(result, early); // what the mixin does
            MigrateContext.remember(world);
            ItemStack expected = new ItemStack(item);
            ItemStackNbt.setTag(expected, nbt(w[1]));
            for (ItemStack from : List.of(result, early)) {
                ItemStack crafted = from.copy();
                ItemStackNbt.unshareCopy(from, crafted);
                assertEquals(expected.getComponentsPatch(), crafted.getComponentsPatch());
            }
            ItemStackNbt.getTag(result);
            assertEquals(ItemStackNbt.getTag(expected).copy(), ItemStackNbt.getTag(result).copy());
        }));
    }

    @Test
    void theGamesLevelCountsOverOneThatWaited() {
        ItemStack stack = writtenWithoutAWorld(Items.DIAMOND_SWORD, "{Damage:0,Enchantments:[{id:\"minecraft:sharpness\",lvl:3s},{id:\"gone:e\",lvl:2s}]}");
        MigrateContext.remember(world);
        var sharpness = world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        stack.enchant(sharpness, 5);
        assertEquals(nbt("{Damage:0,Enchantments:[{id:\"minecraft:sharpness\",lvl:5s},{id:\"gone:e\",lvl:2s}]}"), ItemStackNbt.getTag(stack).copy());
        assertEquals(5, stack.get(DataComponents.ENCHANTMENTS).getLevel(sharpness));
        CompoundTag held = ItemStackNbt.getTag(stack);
        held.putInt("charge", 7);
        assertEquals(7, ItemStackNbt.getTag(stack).getIntOr("charge", 0));
        assertEquals("gone:e", org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(stack), "Enchantments", Tag.TAG_COMPOUND).getCompoundOrEmpty(1).getStringOr("id", ""));
    }

    /** Custom data of a modern mod that happens to use an old name is not touched by a copy. */
    @Test
    void aCopyLeavesModernCustomDataAlone() {
        ItemStack stack = new ItemStack(Items.STICK);
        CompoundTag own = nbt("{Enchantments:[{id:\"minecraft:sharpness\",lvl:3s}]}");
        stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(own));
        ItemStack copy = stack.copy();
        ItemStackNbt.unshareCopy(stack, copy);
        assertEquals(own, copy.get(DataComponents.CUSTOM_DATA).copyTag());
        assertNull(copy.getComponentsPatch().getPatch(DataComponents.ENCHANTMENTS));
    }
}
