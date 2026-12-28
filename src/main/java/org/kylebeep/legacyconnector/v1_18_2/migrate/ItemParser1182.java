package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * 1.18.2's {@code ItemParser} ({@code new ItemParser(reader, allowTags).parse()}, then {@code getItem()} / {@code getNbt()}): an item id or (when
 * allowed) a {@code #tag}, followed by an optional NBT compound. 1.20.5 parses item components instead of NBT, which would refuse the strings 1.18.2
 * mods keep in their configs and data ({@code minecraft:diamond_sword{Damage:5}}), so this reads 1.18.2's syntax itself.
 */
public class ItemParser1182 {
    private static final SimpleCommandExceptionType ERROR_NO_TAGS_ALLOWED = new SimpleCommandExceptionType(Component.translatable("argument.item.tag.disallowed"));
    private static final DynamicCommandExceptionType ERROR_UNKNOWN_ITEM = new DynamicCommandExceptionType(
            id -> Component.translatableEscape("argument.item.id.invalid", id));

    private final StringReader reader;
    private final boolean forTesting;
    private Item item;
    private CompoundTag nbt;
    private TagKey<Item> tag;

    public ItemParser1182(StringReader reader, boolean forTesting) {
        this.reader = reader;
        this.forTesting = forTesting;
    }

    public Item getItem() {
        return item;
    }

    public CompoundTag getNbt() {
        return nbt;
    }

    public TagKey<Item> getTag() {
        return tag;
    }

    public ItemParser1182 parse() throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '#') {
            if (!forTesting) throw ERROR_NO_TAGS_ALLOWED.createWithContext(reader);
            reader.skip();
            tag = TagKey.create(Registries.ITEM, Identifier.read(reader));
        } else {
            int start = reader.getCursor();
            Identifier id = Identifier.read(reader);
            var found = BuiltInRegistries.ITEM.getOptional(id);
            if (found.isEmpty()) {
                reader.setCursor(start);
                throw ERROR_UNKNOWN_ITEM.createWithContext(reader, id.toString());
            }
            item = found.get();
        }
        if (reader.canRead() && reader.peek() == '{') nbt = new TagParser(reader).readStruct();
        return this;
    }
}
