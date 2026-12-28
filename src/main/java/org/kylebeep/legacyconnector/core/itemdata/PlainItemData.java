package org.kylebeep.legacyconnector.core.itemdata;

import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.MapItemColor;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.kylebeep.legacyconnector.core.LegacyText;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;

/** The item data keys of the versions that kept names and lore as plain text (up to 1.12.2). */
public final class PlainItemData {
    private static final String DISPLAY = "display";

    private PlainItemData() {}

    /** The strings of a list, or null when the tag is no list of strings (an empty list is one). */
    private static List<String> strings(Tag tag) {
        if (!(tag instanceof ListTag list) || !list.isEmpty() && org.kylebeep.legacyconnector.core.OldNbt.elementType(list) != Tag.TAG_STRING) return null;
        List<String> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) out.add(org.kylebeep.legacyconnector.core.OldNbt.string(list, i));
        return out;
    }

    private static ListTag list(List<String> strings) {
        ListTag out = new ListTag();
        for (String s : strings) out.add(StringTag.valueOf(s));
        return out;
    }

    // ------------------------------------------------------------------ display

    /** {@code display.Name}. {@code text}: how the version's text becomes a component. */
    public static TagPart name(Function<String, Component> text) {
        return new TagPart(DataComponents.CUSTOM_NAME, DISPLAY, "Name") {
            @Override
            protected Tag read(ItemStack stack) {
                Component name = own(stack, DataComponents.CUSTOM_NAME);
                return name == null ? null : StringTag.valueOf(LegacyText.of(name));
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof StringTag s)) return false;
                set(stack, DataComponents.CUSTOM_NAME, text.apply(org.kylebeep.legacyconnector.core.OldNbt.string(s)));
                return true;
            }
        };
    }

    /** {@code display.Lore}. */
    public static TagPart lore(Function<String, Component> text) {
        return new TagPart(DataComponents.LORE, DISPLAY, "Lore") {
            @Override
            protected Tag read(ItemStack stack) {
                ItemLore lore = own(stack, DataComponents.LORE);
                return lore == null ? null : list(lore.lines().stream().map(LegacyText::of).toList());
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                List<String> lines = strings(value);
                if (lines == null) return false;
                set(stack, DataComponents.LORE, new ItemLore(lines.stream().limit(ItemLore.MAX_LINES).map(text).toList()));
                return true;
            }
        };
    }

    /** {@code display.color}, of dyed leather. */
    public static TagPart colour() {
        return new TagPart(DataComponents.DYED_COLOR, DISPLAY, "color") {
            @Override
            protected Tag read(ItemStack stack) {
                DyedItemColor colour = own(stack, DataComponents.DYED_COLOR);
                return colour == null ? null : IntTag.valueOf(colour.rgb());
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof NumericTag n)) return false;
                DyedItemColor old = stack.get(DataComponents.DYED_COLOR);
                set(stack, DataComponents.DYED_COLOR, new DyedItemColor(n.intValue(), old == null || old.showInTooltip()));
                return true;
            }
        };
    }

    /** {@code display.LocName}: the language key an item without a custom name is called by (from 1.11 on). */
    public static TagPart locName() {
        return new TagPart(DataComponents.ITEM_NAME, DISPLAY, "LocName") {
            @Override
            protected Tag read(ItemStack stack) {
                Component name = own(stack, DataComponents.ITEM_NAME);
                return name != null && name.getContents() instanceof TranslatableContents t && t.getArgs().length == 0 && name.getSiblings().isEmpty() ? StringTag.valueOf(t.getKey()) : null;
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof StringTag s)) return false;
                set(stack, DataComponents.ITEM_NAME, Component.translatable(org.kylebeep.legacyconnector.core.OldNbt.string(s)));
                return true;
            }
        };
    }

    // ------------------------------------------------------------------ hidden tooltip parts

    /**
     * {@code HideFlags}: one bit for each part of the tooltip, which the game keeps with the component that part shows. The number stays in the custom data
     * too: a bit can be written before there is anything to hide, and hides it when it comes.
     */
    public static TagPart hideFlags() {
        return new HideFlags();
    }

    private static final class HideFlags extends TagPart {
        /** What {@code HideFlags} bit i hides. Bit 5 (all else, an enchanted book's list too) is a component of its own. */
        private static final List<DataComponentType<?>> HIDES = List.of(DataComponents.ENCHANTMENTS, DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.UNBREAKABLE,
                DataComponents.CAN_BREAK, DataComponents.CAN_PLACE_ON);
        private static final int OTHER = 32;

        HideFlags() {
            super(DataComponents.HIDE_ADDITIONAL_TOOLTIP, null, "HideFlags");
        }

        private static <T> void hide(ItemStack stack, DataComponentType<T> type, boolean hide) {
            Object now = stack.get(type);
            Object next = now instanceof ItemEnchantments e ? e.withTooltip(!hide) : now instanceof ItemAttributeModifiers m ? m.withTooltip(!hide)
                    : now instanceof Unbreakable u ? u.withTooltip(!hide) : now instanceof AdventureModePredicate p ? p.withTooltip(!hide) : null;
            @SuppressWarnings("unchecked") T value = (T) next;
            if (value != null) set(stack, type, value);
        }

        private static boolean hidden(Object value) {
            return value instanceof ItemEnchantments e ? !e.equals(e.withTooltip(true)) : value instanceof ItemAttributeModifiers m ? !m.showInTooltip()
                    : value instanceof Unbreakable u ? !u.showInTooltip() : value instanceof AdventureModePredicate p && !p.showInTooltip();
        }

        private static int bits(Tag tag) {
            return tag instanceof NumericTag n ? n.intValue() : 0;
        }

        @Override
        protected boolean in(DataComponentPatch changed) {
            for (DataComponentType<?> type : HIDES) if (changed.getPatch(type) != null) return true;
            return super.in(changed);
        }

        @Override
        protected List<DataComponentType<?>> types() {
            List<DataComponentType<?>> out = new ArrayList<>(HIDES);
            out.add(DataComponents.HIDE_ADDITIONAL_TOOLTIP);
            return out;
        }

        /** The bits of the components there are. */
        private static int present(ItemStack stack) {
            int out = OTHER;
            for (int i = 0; i < HIDES.size(); i++) if (stack.has(HIDES.get(i))) out |= 1 << i;
            return out;
        }

        @Override
        protected Tag read(ItemStack stack) {
            int out = stack.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP) ? OTHER : 0;
            for (int i = 0; i < HIDES.size(); i++) if (hidden(stack.get(HIDES.get(i)))) out |= 1 << i;
            return out == 0 ? null : IntTag.valueOf(out);
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof NumericTag)) return false;
            int bits = bits(value);
            for (int i = 0; i < HIDES.size(); i++) hide(stack, HIDES.get(i), (bits & 1 << i) != 0);
            set(stack, DataComponents.HIDE_ADDITIONAL_TOOLTIP, (bits & OTHER) != 0 ? Unit.INSTANCE : null);
            return true;
        }

        @Override
        protected void clear(ItemStack stack) {
            write(stack, IntTag.valueOf(0));
        }

        @Override
        protected Tag show(ItemStack stack, Tag kept) {
            Tag now = read(stack);
            return kept instanceof NumericTag && bits(now) == (bits(kept) & present(stack)) ? kept.copy() : kept == null ? now : IntTag.valueOf(bits(now) | bits(kept) & ~present(stack));
        }

        @Override
        protected Tag apply(ItemStack stack, Tag value) {
            if (value == null) clear(stack);
            else if (!write(stack, value)) return value.copy();
            return value == null || value.equals(read(stack)) ? null : value.copy();
        }

        /** A kept bit hides what has come since; the game never shows a part again by itself. */
        @Override
        protected Tag settle(ItemStack stack, Tag kept) {
            if (!(kept instanceof NumericTag)) return kept;
            return apply(stack, IntTag.valueOf(bits(read(stack)) | bits(kept))) == null ? null : kept;
        }
    }

    // ------------------------------------------------------------------ books

    /** The title, author and pages of a signed book whose pages are plain text (1.7.10 and older). */
    public static TagPart plainSignedBook() {
        return new TagPart(DataComponents.WRITTEN_BOOK_CONTENT, null, true, "title", "author", "pages", "generation") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.WRITTEN_BOOK);
            }

            @Override
            protected Tag read(ItemStack stack) {
                WrittenBookContent book = own(stack, DataComponents.WRITTEN_BOOK_CONTENT);
                if (book == null || book.equals(WrittenBookContent.EMPTY)) return null;
                CompoundTag out = new CompoundTag();
                out.putString("title", book.title().raw());
                out.putString("author", book.author());
                out.put("pages", list(book.pages().stream().map(p -> LegacyText.of(p.raw())).toList()));
                if (book.generation() != 0) out.putInt("generation", book.generation());
                return out;
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof CompoundTag c) || !org.kylebeep.legacyconnector.core.OldNbt.contains(c, "title", Tag.TAG_STRING) || !org.kylebeep.legacyconnector.core.OldNbt.contains(c, "author", Tag.TAG_STRING)) return false;
                List<String> pages = strings(c.get("pages"));
                if (pages == null) return false;
                String title = c.getStringOr("title", "");
                if (title.length() > WrittenBookContent.TITLE_MAX_LENGTH) title = title.substring(0, WrittenBookContent.TITLE_MAX_LENGTH);
                var book = new WrittenBookContent(Filterable.passThrough(title), c.getStringOr("author", ""),
                        Math.clamp(c.getIntOr("generation", 0), 0, WrittenBookContent.MAX_GENERATION),
                        pages.stream().map(p -> Filterable.<Component>passThrough(Component.literal(p))).toList(), true);
                // a stack whose component cannot be encoded cannot be saved at all
                if (WrittenBookContent.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, book).result().isEmpty()) return false;
                set(stack, DataComponents.WRITTEN_BOOK_CONTENT, book);
                return true;
            }
        };
    }

    /** The {@code pages} of a book and quill. */
    public static TagPart quill() {
        return new TagPart(DataComponents.WRITABLE_BOOK_CONTENT, null, "pages") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.WRITABLE_BOOK);
            }

            @Override
            protected Tag read(ItemStack stack) {
                WritableBookContent book = own(stack, DataComponents.WRITABLE_BOOK_CONTENT);
                return book == null ? null : list(book.pages().stream().map(Filterable::raw).toList());
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                List<String> pages = strings(value);
                if (pages == null) return false;
                set(stack, DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(pages.stream().limit(WritableBookContent.MAX_PAGES)
                        .map(p -> Filterable.passThrough(p.length() > WritableBookContent.PAGE_EDIT_LENGTH ? p.substring(0, WritableBookContent.PAGE_EDIT_LENGTH) : p)).toList()));
                return true;
            }
        };
    }

    // ------------------------------------------------------------------ fireworks

    /** {@code Explosion}, of a firework star. */
    public static TagPart star() {
        return new TagPart(DataComponents.FIREWORK_EXPLOSION, null, "Explosion") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.FIREWORK_STAR);
            }

            @Override
            protected Tag read(ItemStack stack) {
                FireworkExplosion e = own(stack, DataComponents.FIREWORK_EXPLOSION);
                return e == null ? null : explosionTag(e);
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof CompoundTag c)) return false;
                set(stack, DataComponents.FIREWORK_EXPLOSION, explosion(c));
                return true;
            }
        };
    }

    /** {@code Fireworks}, of a rocket. */
    public static TagPart rocket() {
        return new TagPart(DataComponents.FIREWORKS, null, "Fireworks") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.FIREWORK_ROCKET);
            }

            @Override
            protected boolean in(DataComponentPatch changed) {
                return true;
            }

            /** The item's default too: a plain rocket had its flight time in the tag. */
            @Override
            protected Tag read(ItemStack stack) {
                Fireworks f = stack.get(DataComponents.FIREWORKS);
                if (f == null) return null;
                CompoundTag out = new CompoundTag();
                out.putByte("Flight", (byte) f.flightDuration());
                ListTag list = new ListTag();
                for (FireworkExplosion e : f.explosions()) list.add(explosionTag(e));
                out.put("Explosions", list);
                return out;
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof CompoundTag c)) return false;
                List<FireworkExplosion> explosions = new ArrayList<>();
                ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(c, "Explosions", Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size() && i < Fireworks.MAX_EXPLOSIONS; i++) explosions.add(explosion(list.getCompoundOrEmpty(i)));
                set(stack, DataComponents.FIREWORKS, new Fireworks(c.getByteOr("Flight", (byte) 0) & 0xFF, explosions));
                return true;
            }
        };
    }

    /** The game's rocket with the {@code Fireworks} of a legacy tag, which may be a mod item's; without them (or for null) it neither explodes nor flies longer. */
    public static ItemStack rocketOf(CompoundTag legacy) {
        ItemStack out = new ItemStack(Items.FIREWORK_ROCKET);
        out.set(DataComponents.FIREWORKS, new Fireworks(0, List.of()));
        if (legacy != null && legacy.get("Fireworks") instanceof CompoundTag c) rocket().write(out, c);
        return out;
    }

    private static CompoundTag explosionTag(FireworkExplosion e) {
        CompoundTag out = new CompoundTag();
        out.putByte("Type", (byte) e.shape().getId());
        out.putIntArray("Colors", e.colors().toIntArray());
        if (!e.fadeColors().isEmpty()) out.putIntArray("FadeColors", e.fadeColors().toIntArray());
        out.putByte("Flicker", (byte) (e.hasTwinkle() ? 1 : 0));
        out.putByte("Trail", (byte) (e.hasTrail() ? 1 : 0));
        return out;
    }

    private static FireworkExplosion explosion(CompoundTag c) {
        return new FireworkExplosion(FireworkExplosion.Shape.byId(c.getByteOr("Type", (byte) 0)), new IntArrayList(c.getIntArray("Colors").orElseGet(() -> new int[0])),
                new IntArrayList(c.getIntArray("FadeColors").orElseGet(() -> new int[0])), c.getBooleanOr("Trail", false), c.getBooleanOr("Flicker", false));
    }

    // ------------------------------------------------------------------ numbers

    /** {@code RepairCost}. */
    public static TagPart repairCost() {
        return new TagPart(DataComponents.REPAIR_COST, null, "RepairCost") {
            @Override
            protected Tag read(ItemStack stack) {
                Integer cost = own(stack, DataComponents.REPAIR_COST);
                return cost == null ? null : IntTag.valueOf(cost);
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof NumericTag n) || n.intValue() < 0) return false;
                set(stack, DataComponents.REPAIR_COST, n.intValue());
                return true;
            }
        };
    }

    /** {@code Unbreakable}. */
    public static TagPart unbreakable() {
        return new TagPart(DataComponents.UNBREAKABLE, null, "Unbreakable") {
            @Override
            protected Tag read(ItemStack stack) {
                return own(stack, DataComponents.UNBREAKABLE) == null ? null : ByteTag.valueOf(true);
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof NumericTag n) || n.byteValue() == 0) return false;
                Unbreakable old = stack.get(DataComponents.UNBREAKABLE);
                set(stack, DataComponents.UNBREAKABLE, old != null ? old : new Unbreakable(true));
                return true;
            }
        };
    }

    // ------------------------------------------------------------------ attribute modifiers

    /**
     * {@code AttributeModifiers}: the stack's own modifiers, which replace the item's.
     *
     * @param names the version's attributes by their names in it
     * @param slots whether a modifier has a slot (from 1.9 on); before, it worked in the hand and worn
     */
    public static TagPart modifiers(Map<String, Holder<Attribute>> names, boolean slots) {
        Map<Holder<Attribute>, String> old = new HashMap<>();
        names.forEach((name, attribute) -> old.put(attribute, name));
        return new TagPart(DataComponents.ATTRIBUTE_MODIFIERS, null, "AttributeModifiers") {
            @Override
            protected Tag read(ItemStack stack) {
                ItemAttributeModifiers own = own(stack, DataComponents.ATTRIBUTE_MODIFIERS);
                if (own == null || own.modifiers().equals(defaults(stack).modifiers())) return null; // the item's, at most hidden
                ListTag out = new ListTag();
                for (ItemAttributeModifiers.Entry e : own.modifiers()) {
                    String name = old.get(e.attribute());
                    if (name == null) continue;
                    UUID id = MiddleCompat.modifierUuid(e.modifier());
                    CompoundTag c = new CompoundTag();
                    c.putString("AttributeName", name);
                    c.putString("Name", e.modifier().id().toString());
                    c.putDouble("Amount", e.modifier().amount());
                    c.putInt("Operation", e.modifier().operation().id());
                    c.putLong("UUIDMost", id.getMostSignificantBits());
                    c.putLong("UUIDLeast", id.getLeastSignificantBits());
                    if (slots && e.slot() != EquipmentSlotGroup.ANY) c.putString("Slot", e.slot().getSerializedName());
                    out.add(c);
                }
                return out;
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof ListTag list) || !list.isEmpty() && org.kylebeep.legacyconnector.core.OldNbt.elementType(list) != Tag.TAG_COMPOUND) return false;
                ItemAttributeModifiers now = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
                List<ItemAttributeModifiers.Entry> known = now.modifiers(), entries = new ArrayList<>();
                for (int i = 0; i < list.size(); i++) {
                    var entry = entry(list.getCompoundOrEmpty(i), known);
                    if (entry != null) entries.add(entry);
                }
                for (var e : known) if (!old.containsKey(e.attribute())) entries.add(e); // no key can say it, so nobody took it away (a weapon's attack speed before 1.9)
                set(stack, DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(entries, now.showInTooltip()));
                return true;
            }

            private static ItemAttributeModifiers defaults(ItemStack stack) {
                return stack.getPrototype().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            }

            @Override
            protected void clear(ItemStack stack) {
                ItemAttributeModifiers now = own(stack, DataComponents.ATTRIBUTE_MODIFIERS);
                if (now != null) set(stack, DataComponents.ATTRIBUTE_MODIFIERS, stack.getPrototype().has(DataComponents.ATTRIBUTE_MODIFIERS) ? defaults(stack).withTooltip(now.showInTooltip()) : null);
            }

            private ItemAttributeModifiers.Entry entry(CompoundTag c, List<ItemAttributeModifiers.Entry> known) {
                Holder<Attribute> attribute = names.get(c.getStringOr("AttributeName", ""));
                UUID uuid = new UUID(c.getLongOr("UUIDMost", 0L), c.getLongOr("UUIDLeast", 0L));
                int operation = c.getIntOr("Operation", 0);
                // the old versions skipped a modifier with half an id
                if (attribute == null || operation < 0 || operation > 2 || uuid.getMostSignificantBits() == 0 || uuid.getLeastSignificantBits() == 0) return null;
                Identifier id = HolderCompat.modifierId(uuid);
                EquipmentSlotGroup slot = EquipmentSlotGroup.ANY;
                for (var e : known) {
                    if (!e.attribute().equals(attribute) || !MiddleCompat.modifierUuid(e.modifier()).equals(uuid)) continue;
                    id = e.modifier().id(); // one the game made keeps its own id
                    if (!slots) slot = e.slot();
                }
                if (slots && org.kylebeep.legacyconnector.core.OldNbt.contains(c, "Slot", Tag.TAG_STRING)) {
                    slot = null;
                    for (EquipmentSlotGroup g : EquipmentSlotGroup.values()) if (g.getSerializedName().equals(c.getStringOr("Slot", ""))) slot = g;
                    if (slot == null) return null;
                }
                return new ItemAttributeModifiers.Entry(attribute, new AttributeModifier(id, c.getDoubleOr("Amount", 0.0), AttributeModifier.Operation.BY_ID.apply(operation)), slot);
            }
        };
    }

    // ------------------------------------------------------------------ heads

    /** {@code SkullOwner}: a player's name, or the profile. */
    public static TagPart head() {
        return new TagPart(DataComponents.PROFILE, null, "SkullOwner") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.PLAYER_HEAD);
            }

            @Override
            protected Tag read(ItemStack stack) {
                ResolvableProfile profile = own(stack, DataComponents.PROFILE);
                if (profile == null) return null;
                if (profile.id().isEmpty() && profile.properties().isEmpty()) return profile.name().map(StringTag::valueOf).orElse(null);
                CompoundTag out = new CompoundTag();
                profile.name().ifPresent(name -> out.putString("Name", name));
                profile.id().ifPresent(id -> out.putString("Id", id.toString()));
                CompoundTag properties = new CompoundTag();
                for (String key : profile.properties().keySet()) {
                    ListTag list = new ListTag();
                    for (Property p : profile.properties().get(key)) {
                        CompoundTag c = new CompoundTag();
                        c.putString("Value", p.value());
                        if (p.hasSignature()) c.putString("Signature", p.signature());
                        list.add(c);
                    }
                    properties.put(key, list);
                }
                if (!properties.isEmpty()) out.put("Properties", properties);
                return out;
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                Optional<String> name = Optional.empty();
                Optional<UUID> id = Optional.empty();
                PropertyMap properties = new PropertyMap();
                if (value instanceof StringTag s) {
                    name = Optional.of(org.kylebeep.legacyconnector.core.OldNbt.string(s));
                } else if (value instanceof CompoundTag c) {
                    name = Optional.of(c.getStringOr("Name", ""));
                    try {
                        if (!c.getStringOr("Id", "").isEmpty()) id = Optional.of(UUID.fromString(c.getStringOr("Id", "")));
                    } catch (IllegalArgumentException e) {
                        // known by name only, as before
                    }
                    CompoundTag all = c.getCompoundOrEmpty("Properties");
                    for (String key : all.keySet()) {
                        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(all, key, Tag.TAG_COMPOUND);
                        for (int i = 0; i < list.size(); i++) {
                            CompoundTag p = list.getCompoundOrEmpty(i);
                            properties.put(key, org.kylebeep.legacyconnector.core.OldNbt.contains(p, "Signature", Tag.TAG_STRING) ? new Property(key, p.getStringOr("Value", ""), p.getStringOr("Signature", ""))
                                    : new Property(key, p.getStringOr("Value", "")));
                        }
                    }
                }
                name = name.filter(n -> !n.isEmpty());
                if (name.isEmpty() && id.isEmpty() && properties.isEmpty()) return false;
                var profile = new ResolvableProfile(name, id, properties);
                // a stack whose component cannot be encoded (a name no player can have) cannot be saved at all
                if (ResolvableProfile.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, profile).result().isEmpty()) return false;
                set(stack, DataComponents.PROFILE, profile);
                return true;
            }
        };
    }

    // ------------------------------------------------------------------ maps

    /**
     * The mark a map has between the recipe that enlarges it and the moment it is taken out: {@code map_is_scaling} up to 1.8.9, {@code map_scale_direction}
     * after. Either is understood and {@code key} is shown. It is never kept beside the component: the game takes that away when it has made the bigger map.
     */
    public static TagPart mapScale(String key) {
        return new TagPart(DataComponents.MAP_POST_PROCESSING, null, true, "map_is_scaling", "map_scale_direction") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.FILLED_MAP);
            }

            @Override
            protected Tag read(ItemStack stack) {
                if (own(stack, DataComponents.MAP_POST_PROCESSING) != MapPostProcessing.SCALE) return null;
                CompoundTag out = new CompoundTag();
                if (key.equals("map_is_scaling")) out.putBoolean(key, true);
                else out.putInt(key, 1);
                return out;
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                CompoundTag c = (CompoundTag) value;
                if (!c.getBooleanOr("map_is_scaling", false) && c.getIntOr("map_scale_direction", 0) <= 0) return false;
                set(stack, DataComponents.MAP_POST_PROCESSING, MapPostProcessing.SCALE);
                return true;
            }

            @Override
            protected Tag apply(ItemStack stack, Tag value) {
                Tag left = super.apply(stack, value);
                return read(stack) != null ? null : left;
            }

            @Override
            protected Tag settle(ItemStack stack, Tag kept) {
                return write(stack, kept) ? null : kept;
            }
        };
    }

    /** {@code display.MapColor}: the colour of the drawing on a map's icon. */
    public static TagPart mapColour() {
        return new TagPart(DataComponents.MAP_COLOR, DISPLAY, "MapColor") {
            @Override
            protected boolean on(ItemStack stack) {
                return stack.is(Items.FILLED_MAP);
            }

            @Override
            protected Tag read(ItemStack stack) {
                MapItemColor colour = own(stack, DataComponents.MAP_COLOR);
                return colour == null ? null : IntTag.valueOf(colour.rgb());
            }

            @Override
            protected boolean write(ItemStack stack, Tag value) {
                if (!(value instanceof NumericTag n)) return false;
                set(stack, DataComponents.MAP_COLOR, new MapItemColor(n.intValue()));
                return true;
            }
        };
    }
}
