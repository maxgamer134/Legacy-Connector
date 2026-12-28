package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * 1.16's {@code ItemParser} (the loader renames the class to this one for 1.16 mods): reads 1.16's item syntax, {@code namespace:item{nbt}} or, when tags
 * are allowed, {@code #namespace:tag{nbt}}. 1.20.5 changed the syntax to data components ({@code item[component=value]}), so 1.21.1's parser cannot read
 * the strings a 1.16 mod keeps (configs, its own data); this one reads them as 1.16 did, with 1.16's errors.
 */
public class ItemParser1165 {
    public static final DynamicCommandExceptionType ERROR_UNKNOWN_ITEM = new DynamicCommandExceptionType(id -> Component.translatable("argument.item.id.invalid", id));
    public static final DynamicCommandExceptionType ERROR_UNKNOWN_TAG = new DynamicCommandExceptionType(id -> Component.translatable("arguments.item.tag.unknown", id));

    private final StringReader reader;
    private final boolean forTesting;
    private Item item;
    private CompoundTag nbt;
    private TagKey<Item> tag;
    private Identifier tagId;

    public ItemParser1165(StringReader reader, boolean forTesting) {
        this.reader = reader;
        this.forTesting = forTesting;
    }

    public ItemParser1165 parse() throws CommandSyntaxException {
        if (forTesting && reader.canRead() && reader.peek() == '#') readTag();
        else readItem();
        if (reader.canRead() && reader.peek() == '{') nbt = new TagParser(reader).readStruct();
        return this;
    }

    private void readItem() throws CommandSyntaxException {
        int start = reader.getCursor();
        Identifier id = Identifier.read(reader);
        item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> {
            reader.setCursor(start);
            return ERROR_UNKNOWN_ITEM.createWithContext(reader, id.toString());
        });
    }

    private void readTag() throws CommandSyntaxException {
        int start = reader.getCursor();
        reader.expect('#');
        tagId = Identifier.read(reader);
        tag = TagKey.create(Registries.ITEM, tagId);
        if (tagsBound() && BuiltInRegistries.ITEM.getTag(tag).isEmpty()) {
            reader.setCursor(start);
            throw ERROR_UNKNOWN_TAG.createWithContext(reader, tagId.toString());
        }
    }

    /** Tags are bound only once data packs load: before that (mod setup) any tag name is accepted, as the tag may be filled later. */
    private static boolean tagsBound() {
        return BuiltInRegistries.ITEM.getTagNames().findAny().isPresent();
    }

    public Item getItem() {
        return item;
    }

    public CompoundTag getNbt() {
        return nbt;
    }

    /** The tag named by {@code #id} (1.16 answered its tag object; the key names the same set). */
    public TagKey<Item> getTagKey() {
        return tag;
    }

    public Identifier getTagId() {
        return tagId;
    }
}
