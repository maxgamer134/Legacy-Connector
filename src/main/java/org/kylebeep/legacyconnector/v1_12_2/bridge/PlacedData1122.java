package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.mojang.datafixers.DSL;
import com.mojang.serialization.Dynamic;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.LockCode;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.LegacyText;
import org.kylebeep.legacyconnector.core.itemdata.TagPart;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * What an item of the game gives the block or entity it places: 1.12.2's {@code BlockEntityTag} and {@code EntityTag}. What changed its form since is
 * converted here, both ways; the game's own upgrade of old saves is asked for the rare rest only ({@link #needsUpgrade}), because its first run takes
 * seconds and its tables stay in memory. A mod's block or item reads its tag itself.
 */
final class PlacedData1122 {
    private static final int VERSION_1_12_2 = 1343;

    private PlacedData1122() {}

    private static CompoundTag upgrade(DSL.TypeReference kind, CompoundTag old) {
        return org.kylebeep.legacyconnector.core.flatten.FixerGuard.run("the data of a placed block or entity",
                () -> (CompoundTag) DataFixers.getDataFixer().update(kind, new Dynamic<>(NbtOps.INSTANCE, old), VERSION_1_12_2,
                        SharedConstants.getCurrentVersion().dataVersion().version()).getValue(), () -> old);
    }

    /** Keys with a new form that is not made here: owners and other ids of players, held blocks, trades. */
    private static final Set<String> UPGRADED = Set.of("Owner", "OwnerName", "OwnerUUID", "OwnerUUIDMost", "UUIDMost", "LoveCauseMost", "HurtBy", "ConversionPlayerMost",
            "Leash", "Leashed", "Profession", "Offers", "CatType", "carried", "Tile", "TileID", "Block", "DisplayTile", "inTile", "Potion", "Particle", "Motive", "ExitPortal");
    /** Where an entity has items: one, or a list. */
    private static final List<String> ITEMS = List.of("HandItems", "ArmorItems", "Items", "Inventory", "Item", "SaddleItem", "ArmorItem", "DecorItem", "FireworksItem");

    static boolean needsUpgrade(CompoundTag old) {
        for (String key : old.keySet()) if (UPGRADED.contains(key)) return true;
        ListTag riders = org.kylebeep.legacyconnector.core.OldNbt.list(old, "Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < riders.size(); i++) if (needsUpgrade(riders.getCompoundOrEmpty(i))) return true;
        return false;
    }

    /** An entity of the game in its new form, its id included; another one as it is. */
    static CompoundTag entity(CompoundTag old) {
        EntityType<?> type = entityType(old.getStringOr("id", ""));
        if (type == null || !EntityType.getKey(type).getNamespace().equals("minecraft")) return old;
        CompoundTag out;
        if (needsUpgrade(old)) {
            out = old.copy();
            out.putString("id", Registries1122.legacyEntityKey(type).toString());
            out = upgrade(References.ENTITY, out);
        } else {
            out = byHand(old.copy());
        }
        out.putString("id", EntityType.getKey(type).toString());
        rename(out, type, "Fuse", "fuse");
        return out;
    }

    /** The fuse of lit TNT is the only one with a new name. */
    private static void rename(CompoundTag entity, EntityType<?> type, String from, String to) {
        if (type != EntityType.TNT || !entity.contains(from)) return;
        entity.put(to, entity.get(from));
        entity.remove(from);
    }

    private static CompoundTag byHand(CompoundTag entity) {
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(entity, "CustomName", Tag.TAG_STRING)) entity.putString("CustomName", json(entity.getStringOr("CustomName", "")));
        for (String key : ITEMS) {
            if (entity.get(key) instanceof CompoundTag one) entity.put(key, item(one));
            else if (entity.get(key) instanceof ListTag list && org.kylebeep.legacyconnector.core.OldNbt.elementType(list) == Tag.TAG_COMPOUND) entity.put(key, each(list, PlacedData1122::item));
        }
        if (entity.contains("ArmorItem")) { // a horse's
            entity.put("body_armor_item", entity.get("ArmorItem"));
            entity.remove("ArmorItem");
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(entity, "Passengers", Tag.TAG_LIST)) entity.put("Passengers", each(org.kylebeep.legacyconnector.core.OldNbt.list(entity, "Passengers", Tag.TAG_COMPOUND), PlacedData1122::entity));
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(entity, "Attributes", Tag.TAG_LIST)) {
            entity.put("attributes", each(org.kylebeep.legacyconnector.core.OldNbt.list(entity, "Attributes", Tag.TAG_COMPOUND), PlacedData1122::attribute));
            entity.remove("Attributes");
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(entity, "ActiveEffects", Tag.TAG_LIST)) {
            entity.put("active_effects", each(org.kylebeep.legacyconnector.core.OldNbt.list(entity, "ActiveEffects", Tag.TAG_COMPOUND), PlacedData1122::effect));
            entity.remove("ActiveEffects");
        }
        return entity;
    }

    /** Every value in its new form, without those that have none (null). */
    private static ListTag each(ListTag old, UnaryOperator<CompoundTag> form) {
        ListTag out = new ListTag();
        for (int i = 0; i < old.size(); i++) {
            CompoundTag made = form.apply(old.getCompoundOrEmpty(i));
            if (made != null) out.add(made);
        }
        return out;
    }

    private static CompoundTag item(CompoundTag old) {
        if (old.isEmpty()) return old; // an empty place of a list
        ItemStack held = Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new NBTTagCompound(old.copy())));
        CompoundTag out = held.isEmpty() ? new CompoundTag() : (CompoundTag) org.kylebeep.legacyconnector.core.OldStacks.save(held, MigrateContext.registries());
        if (old.contains("Slot") && !held.isEmpty()) out.put("Slot", old.get("Slot"));
        return out;
    }

    private static CompoundTag attribute(CompoundTag old) {
        var attribute = ItemTags1122.ATTRIBUTES.get(old.getStringOr("Name", ""));
        if (attribute == null) return null;
        CompoundTag out = new CompoundTag();
        out.putString("id", attribute.unwrapKey().orElseThrow().identifier().toString());
        out.putDouble("base", old.getDoubleOr("Base", 0.0));
        ListTag modifiers = each(org.kylebeep.legacyconnector.core.OldNbt.list(old, "Modifiers", Tag.TAG_COMPOUND), m -> {
            int operation = m.getIntOr("Operation", 0);
            UUID id = new UUID(m.getLongOr("UUIDMost", 0L), m.getLongOr("UUIDLeast", 0L));
            return operation < 0 || operation > 2 ? null
                    : new AttributeModifier(HolderCompat.modifierId(id), m.getDoubleOr("Amount", 0.0), AttributeModifier.Operation.BY_ID.apply(operation)).save();
        });
        if (!modifiers.isEmpty()) out.put("modifiers", modifiers);
        return out;
    }

    private static CompoundTag effect(CompoundTag old) {
        var legacy = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.readCustomPotionEffectFromNBT(new NBTTagCompound(old));
        var effect = legacy == null ? null : legacy.mcc$toModern();
        if (effect == null) return null;
        CompoundTag out = (CompoundTag) effect.save();
        // written in any order: two equal eggs would not stack. An effect that is read without the list has no cure, so the default ones stay in it
        if (out.get("neoforge:cures") instanceof ListTag cures) cures.sort(Comparator.comparing(Tag::getAsString));
        return out;
    }

    // the way back, of the same keys

    static CompoundTag oldEntity(CompoundTag now) {
        EntityType<?> type = entityType(now.getStringOr("id", ""));
        if (type == null || !EntityType.getKey(type).getNamespace().equals("minecraft")) return now;
        CompoundTag out = now.copy();
        out.putString("id", Registries1122.legacyEntityKey(type).toString());
        rename(out, type, "fuse", "Fuse");
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "CustomName", Tag.TAG_STRING)) out.putString("CustomName", plain(out.getStringOr("CustomName", "")));
        if (out.contains("body_armor_item")) {
            out.put("ArmorItem", out.get("body_armor_item"));
            out.remove("body_armor_item");
        }
        for (String key : ITEMS) {
            if (out.get(key) instanceof CompoundTag one) out.put(key, oldItem(one));
            else if (out.get(key) instanceof ListTag list && org.kylebeep.legacyconnector.core.OldNbt.elementType(list) == Tag.TAG_COMPOUND) out.put(key, each(list, PlacedData1122::oldItem));
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "Passengers", Tag.TAG_LIST)) out.put("Passengers", each(org.kylebeep.legacyconnector.core.OldNbt.list(out, "Passengers", Tag.TAG_COMPOUND), PlacedData1122::oldEntity));
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "attributes", Tag.TAG_LIST)) {
            out.put("Attributes", each(org.kylebeep.legacyconnector.core.OldNbt.list(out, "attributes", Tag.TAG_COMPOUND), PlacedData1122::oldAttribute));
            out.remove("attributes");
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "active_effects", Tag.TAG_LIST)) {
            out.put("ActiveEffects", each(org.kylebeep.legacyconnector.core.OldNbt.list(out, "active_effects", Tag.TAG_COMPOUND), PlacedData1122::oldEffect));
            out.remove("active_effects");
        }
        return out;
    }

    private static CompoundTag oldItem(CompoundTag now) {
        ItemStack held = org.kylebeep.legacyconnector.core.OldStacks.parseOptional(MigrateContext.registries(), now);
        if (held.isEmpty()) return new CompoundTag();
        CompoundTag out = Stacks1122.fromModern(held).writeToNBT(new NBTTagCompound()).mcc$modern();
        if (now.contains("Slot")) out.put("Slot", now.get("Slot"));
        return out;
    }

    private static CompoundTag oldAttribute(CompoundTag now) {
        String name = null;
        for (var e : ItemTags1122.ATTRIBUTES.entrySet())
            if (e.getValue().unwrapKey().orElseThrow().identifier().toString().equals(now.getStringOr("id", ""))) name = e.getKey();
        if (name == null) return null;
        CompoundTag out = new CompoundTag();
        out.putString("Name", name);
        out.putDouble("Base", now.getDoubleOr("base", 0.0));
        ListTag modifiers = each(org.kylebeep.legacyconnector.core.OldNbt.list(now, "modifiers", Tag.TAG_COMPOUND), m -> {
            AttributeModifier modifier = AttributeModifier.load(m);
            if (modifier == null) return null;
            UUID id = MiddleCompat.modifierUuid(modifier);
            CompoundTag c = new CompoundTag();
            c.putString("Name", modifier.id().toString());
            c.putDouble("Amount", modifier.amount());
            c.putInt("Operation", modifier.operation().id());
            c.putLong("UUIDMost", id.getMostSignificantBits());
            c.putLong("UUIDLeast", id.getLeastSignificantBits());
            return c;
        });
        if (!modifiers.isEmpty()) out.put("Modifiers", modifiers);
        return out;
    }

    private static CompoundTag oldEffect(CompoundTag now) {
        MobEffectInstance effect = MobEffectInstance.load(now);
        var legacy = effect == null ? null : legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(effect);
        return legacy == null ? null : legacy.writeCustomPotionEffectToNBT(new NBTTagCompound()).mcc$modern();
    }

    private static boolean isGame(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft");
    }

    /** The text as it is in a string of the save format; the old one could be bare text. */
    private static String json(String text) {
        try {
            ITextComponent c = ITextComponent.Serializer.jsonToComponent(text);
            if (c != null) return Component.Serializer.toJson(c.mcc$modern(), RegistryAccess.EMPTY);
        } catch (RuntimeException e) {
            // bare text
        }
        return Component.Serializer.toJson(Component.literal(text), RegistryAccess.EMPTY);
    }

    private static String plain(String json) {
        try {
            Component c = Component.Serializer.fromJson(json, RegistryAccess.EMPTY);
            return c == null ? "" : LegacyText.of(c);
        } catch (RuntimeException e) {
            return json;
        }
    }

    // ------------------------------------------------------------------ blocks

    /** {@code BlockEntityTag.LootTable} and {@code LootTableSeed}, of the game's containers. */
    static final class Loot extends TagPart {
        Loot() {
            super(DataComponents.CONTAINER_LOOT, ItemTags1122.BLOCK_ENTITY, true, "LootTable", "LootTableSeed");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getPrototype().has(DataComponents.CONTAINER) && isGame(stack);
        }

        @Override
        protected Tag read(ItemStack stack) {
            SeededContainerLoot loot = own(stack, DataComponents.CONTAINER_LOOT);
            if (loot == null) return null;
            CompoundTag out = new CompoundTag();
            out.putString("LootTable", loot.lootTable().identifier().toString());
            if (loot.seed() != 0) out.putLong("LootTableSeed", loot.seed());
            return out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            CompoundTag c = (CompoundTag) value;
            Identifier id = org.kylebeep.legacyconnector.core.OldNbt.contains(c, "LootTable", Tag.TAG_STRING) ? Identifier.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(c.getStringOr("LootTable", ""))) : null;
            if (id == null) return false;
            set(stack, DataComponents.CONTAINER_LOOT, new SeededContainerLoot(ResourceKey.create(Registries.LOOT_TABLE,
                    legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$game(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.toString()))), c.getLongOr("LootTableSeed", 0L)));
            return true;
        }
    }

    /** {@code BlockEntityTag.Lock}: the name of the item that opens a container. */
    static final class Lock extends TagPart {
        Lock() {
            super(DataComponents.LOCK, ItemTags1122.BLOCK_ENTITY, "Lock");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return (stack.getPrototype().has(DataComponents.CONTAINER) || stack.is(Items.BEACON)) && isGame(stack);
        }

        @Override
        protected Tag read(ItemStack stack) {
            LockCode lock = own(stack, DataComponents.LOCK);
            return lock == null ? null : StringTag.valueOf(lock.key());
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof StringTag key) || org.kylebeep.legacyconnector.core.OldNbt.string(key).isEmpty()) return false;
            set(stack, DataComponents.LOCK, new LockCode(org.kylebeep.legacyconnector.core.OldNbt.string(key)));
            return true;
        }
    }

    /** The rest of {@code BlockEntityTag}, of the game's blocks that have a block entity. */
    static final class Block extends TagPart {
        /** What has a component of its own, for some item. */
        private static final Set<String> ELSEWHERE = Set.of("Items", "Patterns", "Base", "LootTable", "LootTableSeed", "Lock");
        /** What the old form has no word for, so its absence says nothing. */
        private static final List<String> LATER = List.of("back_text", "is_waxed", "ticks_since_song_started", "components");
        private static final String[] LINES = {"Text1", "Text2", "Text3", "Text4"};

        Block() {
            super(DataComponents.BLOCK_ENTITY_DATA, ItemTags1122.BLOCK_ENTITY, ELSEWHERE);
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof EntityBlock && isGame(stack);
        }

        /** The block entity id of each of the game's blocks asked for ("" for none): only a made block entity tells it, and one is enough. */
        private static final java.util.Map<net.minecraft.world.level.block.Block, String> IDS = new java.util.concurrent.ConcurrentHashMap<>();

        private static String id(ItemStack stack) {
            String id = IDS.computeIfAbsent(((BlockItem) stack.getItem()).getBlock(), block -> {
                var made = ((EntityBlock) block).newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
                return made == null ? "" : String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(made.getType()));
            });
            return id.isEmpty() ? null : id;
        }

        @Override
        protected Tag read(ItemStack stack) {
            CustomData data = own(stack, DataComponents.BLOCK_ENTITY_DATA);
            if (data == null) return null;
            CompoundTag out = data.copyTag();
            for (String key : LATER) out.remove(key);
            if (out.contains("SpawnData") || out.contains("SpawnPotentials")) out = SpawnerNbt1122.toLegacy(out);
            if (out.get("front_text") instanceof CompoundTag front) {
                out.remove("front_text");
                ListTag lines = org.kylebeep.legacyconnector.core.OldNbt.list(front, "messages", Tag.TAG_STRING);
                for (int i = 0; i < LINES.length; i++) out.putString(LINES[i], i < lines.size() ? org.kylebeep.legacyconnector.core.OldNbt.string(lines, i) : "\"\"");
            }
            if (out.get("RecordItem") instanceof CompoundTag disc) {
                ItemStack held = org.kylebeep.legacyconnector.core.OldStacks.parseOptional(MigrateContext.registries(), disc);
                if (!held.isEmpty()) out.put("RecordItem", Stacks1122.fromModern(held).writeToNBT(new NBTTagCompound()).mcc$modern());
            }
            effect(out, "primary_effect", "Primary");
            effect(out, "secondary_effect", "Secondary");
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "CustomName", Tag.TAG_STRING)) out.putString("CustomName", plain(out.getStringOr("CustomName", "")));
            for (String key : ELSEWHERE) out.remove(key);
            return out.isEmpty() ? null : out;
        }

        private static void newEffect(CompoundTag made, String old, String now) {
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(made, old, Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) return;
            Potion effect = Potion.getPotionById(made.getIntOr(old, 0));
            made.remove(old);
            if (effect != null) made.putString(now, String.valueOf(effect.getRegistryName()));
        }

        private static void sign(CompoundTag made) {
            boolean any = false;
            ListTag messages = new ListTag();
            for (String line : LINES) {
                any |= org.kylebeep.legacyconnector.core.OldNbt.contains(made, line, Tag.TAG_STRING);
                messages.add(StringTag.valueOf(json(made.getStringOr(line, ""))));
            }
            if (!any) return;
            for (String line : LINES) made.remove(line);
            CompoundTag front = new CompoundTag();
            front.put("messages", messages);
            front.putString("color", "black");
            front.putBoolean("has_glowing_text", false);
            made.put("front_text", front);
        }

        private static void effect(CompoundTag out, String now, String old) {
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(out, now, Tag.TAG_STRING)) return;
            Potion effect = Potion.getPotionFromResourceLocation(out.getStringOr(now, ""));
            int number = effect == null ? 0 : Potion.getIdFromPotion(effect);
            out.remove(now);
            if (number > 0) out.putInt(old, number);
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            String id = id(stack);
            if (id == null) return false;
            CompoundTag made = made(id, (CompoundTag) value);
            if (made == null) return false;
            CustomData now = own(stack, DataComponents.BLOCK_ENTITY_DATA);
            if (now != null) {
                CompoundTag had = now.copyTag();
                for (String key : LATER) if (had.contains(key)) made.put(key, had.get(key)); // the upgrade makes empty ones
                if (had.get("front_text") instanceof CompoundTag was && made.get("front_text") instanceof CompoundTag front)
                    for (String key : List.of("color", "has_glowing_text")) if (was.contains(key)) front.put(key, was.get(key));
            }
            set(stack, DataComponents.BLOCK_ENTITY_DATA, CustomData.of(made));
            return true;
        }

        /** The data of a block entity in its new form; null when there is none. */
        static CompoundTag made(String id, CompoundTag value) {
            CompoundTag old = value.copy();
            old.remove("id"); // the block's, whatever name a version or a mod has for it
            for (String at : List.of("x", "y", "z")) old.remove(at);
            if (old.isEmpty()) return null;
            old.putString("id", id);
            CompoundTag made = needsUpgrade(old) ? upgrade(References.BLOCK_ENTITY, old) : old;
            made.putString("id", id);
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(made, "CustomName", Tag.TAG_STRING) && made == old) made.putString("CustomName", json(made.getStringOr("CustomName", "")));
            if (made.get("RecordItem") instanceof CompoundTag disc) made.put("RecordItem", item(disc));
            newEffect(made, "Primary", "primary_effect");
            newEffect(made, "Secondary", "secondary_effect");
            sign(made);
            if (made.contains("SpawnData") || made.contains("SpawnPotentials")) made = SpawnerNbt1122.toModern(made);
            return made;
        }
    }

    /** The data a command gives a block of the game, in its new form; another block's as it is. */
    static CompoundTag blockEntity(BlockState state, CompoundTag old) {
        if (!(state.getBlock() instanceof EntityBlock block) || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft")) return old;
        var entity = block.newBlockEntity(BlockPos.ZERO, state);
        CompoundTag made = entity == null ? null : Block.made(String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType())), old);
        if (made == null) return old;
        made.remove("id");
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(made, "Items", Tag.TAG_LIST)) made.put("Items", each(org.kylebeep.legacyconnector.core.OldNbt.list(made, "Items", Tag.TAG_COMPOUND), PlacedData1122::item));
        return made;
    }

    // ------------------------------------------------------------------ entities

    /** The entity an old id names, or null. */
    static EntityType<?> entityType(String id) {
        if (!id.equals(id.toLowerCase(Locale.ROOT))) // "PigZombie" up to 1.10.2; 1.12.2 read any name in lower case
            id = legacyconnector.v1_12_2.net.minecraft.util.datafix.fixes.EntityId.OLD_TO_NEW_ID_MAP.getOrDefault(id, id).toLowerCase(Locale.ROOT);
        var key = id.isEmpty() ? null : Identifier.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(Registries1122.modernEntityId(id)));
        return key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
    }

    /** {@code EntityTag}, of spawn eggs, whose entity is the item itself now, and of armour stands. */
    static final class Entity extends TagPart {
        Entity() {
            super(DataComponents.ENTITY_DATA, "EntityTag", Set.of());
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getItem() instanceof SpawnEggItem || stack.is(Items.ARMOR_STAND);
        }

        @Override
        protected boolean in(DataComponentPatch changed) {
            return true;
        }

        @Override
        protected List<DataComponentType<?>> types() {
            return List.of(DataComponents.ENTITY_DATA);
        }

        /** The entity of the item itself. */
        private static EntityType<?> own(ItemStack stack) {
            return stack.getItem() instanceof SpawnEggItem egg ? egg.getType(new ItemStack(egg)) : EntityType.ARMOR_STAND;
        }

        @Override
        protected Tag read(ItemStack stack) {
            CustomData data = own(stack, DataComponents.ENTITY_DATA);
            CompoundTag out = data == null ? new CompoundTag() : data.copyTag();
            if (stack.getItem() instanceof SpawnEggItem) {
                if (!org.kylebeep.legacyconnector.core.OldNbt.contains(out, "id", Tag.TAG_STRING)) out.putString("id", EntityType.getKey(own(stack)).toString());
                out = oldEntity(out);
            } else {
                out.putString("id", EntityType.getKey(EntityType.ARMOR_STAND).toString());
                out = oldEntity(out);
                out.remove("id"); // the old item needed none
            }
            return out.isEmpty() ? null : out;
        }

        /** An egg says an entity in any case: one nobody has here would never be seen again. */
        private static boolean unknown(Tag kept) {
            return kept instanceof CompoundTag c && !c.getStringOr("id", "").isEmpty() && entityType(c.getStringOr("id", "")) == null;
        }

        @Override
        protected Tag show(ItemStack stack, Tag kept) {
            return unknown(kept) ? kept.copy() : super.show(stack, kept);
        }

        @Override
        protected Tag settle(ItemStack stack, Tag kept) {
            if (unknown(kept)) return kept;
            // what an egg says of itself is no newer value of the game
            if (own(stack, DataComponents.ENTITY_DATA) == null) return !write(stack, kept) || !kept.equals(read(stack)) ? kept : null;
            return super.settle(stack, kept);
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            CompoundTag old = ((CompoundTag) value).copy();
            String id = old.getStringOr("id", "");
            EntityType<?> type = id.isEmpty() || stack.is(Items.ARMOR_STAND) ? own(stack) : entityType(id);
            if (type == null) return false;
            SpawnEggItem egg = SpawnEggItem.byId(type);
            if (egg != null && egg != stack.getItem() && stack.getItem() instanceof SpawnEggItem)
                org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.adoptInPlace(stack, stack.transmuteCopy(egg, stack.getCount()));
            old.remove("id");
            boolean itself = type == own(stack);
            CompoundTag made = null;
            if (!old.isEmpty() || !itself) {
                old.putString("id", EntityType.getKey(type).toString());
                made = entity(old);
            }
            set(stack, DataComponents.ENTITY_DATA, made == null ? null : CustomData.of(made));
            return true;
        }
    }
}
