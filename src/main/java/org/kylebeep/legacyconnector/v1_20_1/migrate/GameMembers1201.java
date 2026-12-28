package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.mojang.brigadier.StringReader;
import java.lang.reflect.Field;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.StatType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

/** Members of game classes 1.17.1 to 1.20.1 had and 1.21.1 dropped or changed (forward/1.20.1/mc-calls.tsv); each does what the original's bytecode does. */
public final class GameMembers1201 {
    private GameMembers1201() {
    }

    /** {@code new VillagerTrades.ItemsAndEmeraldsToItems(from, fromCount, to, toCount, maxUses, xp)}: one emerald. */
    public static VillagerTrades.ItemsAndEmeraldsToItems itemsAndEmeraldsToItems(ItemLike from, int fromCount, Item to, int toCount, int maxUses, int xp) {
        return Round11Compat.itemsAndEmeraldsToItems(from, fromCount, 1, to, toCount, maxUses, xp);
    }

    /** {@code StatType.getTranslationKey()}. */
    public static String statTypeKey(StatType<?> type) {
        return "stat_type." + BuiltInRegistries.STAT_TYPE.getKey(type).toString().replace(':', '.');
    }

    /**
     * {@code Component.Serializer.fromJson(StringReader)}: reads one JSON value from the reader's rest, strictly, and moves the cursor past it. The cursor
     * goes one further than the value, as it did (1.21.1's {@code ParserUtils.parseJson} dropped that one), and stays where it was when the text is bad.
     */
    public static MutableComponent componentFromJson(StringReader reader) {
        JsonReader json = new JsonReader(new java.io.StringReader(reader.getRemaining()));
        json.setLenient(false);
        try {
            JsonElement value = com.google.gson.internal.Streams.parse(json);
            MutableComponent component = MiscCompat.fromJson(value);
            reader.setCursor(reader.getCursor() + JsonReaderFields.POS.getInt(json) - JsonReaderFields.LINE_START.getInt(json) + 1);
            return component;
        } catch (StackOverflowError e) {
            throw new JsonParseException(e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Couldn't read position of JsonReader", e);
        }
    }

    private static final class JsonReaderFields {
        static final Field POS = field("pos");
        static final Field LINE_START = field("lineStart");

        private static Field field(String name) {
            try {
                Field f = JsonReader.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException("Couldn't get field '" + name + "' for JsonReader", e);
            }
        }
    }

    /** The range of a subtitle that is shown at any distance. */
    public static float everywhere() {
        return Float.POSITIVE_INFINITY;
    }

    public static EquipmentSlot bodySlot() {
        return EquipmentSlot.BODY;
    }

    /** {@code canUseSlot(slot)} of a mod's horse: its {@code canWearArmor()} for the armour, and yes for the others, as {@code Mob} answers. */
    public static boolean canUseSlot(Object horse, EquipmentSlot slot) {
        return slot != EquipmentSlot.BODY || ((LegacyHorseArmor1201) horse).canWearArmor();
    }

    /**
     * {@code DiggerItem.blocks}: the tag the tool is fast on and mines, which 1.21.1 keeps in the rule of the item's tool component that says both. A tool
     * whose component names no tag there (another mod's own rules) answers a tag nothing is in: the field was never null.
     */
    public static TagKey<Block> diggerBlocks(DiggerItem item) {
        Tool tool = item.components().get(DataComponents.TOOL);
        if (tool != null) {
            for (Tool.Rule rule : tool.rules()) {
                if (rule.speed().isEmpty()) continue;
                Optional<TagKey<Block>> tag = rule.blocks().unwrapKey();
                if (tag.isPresent()) return tag.get();
            }
        }
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("legacyconnector", "no_tool_tag"));
    }

    /**
     * The chest columns 1.21.1's horse screen is told: those of a chested horse with a chest, else 0. The old screens asked {@code hasChest()} themselves
     * before {@code getInventoryColumns()}, which may be a plain number in a mod's horse.
     * Only the screen a mod opens itself asks here: {@code ServerPlayer.openHorseInventory} takes the plain number, so such a horse still shows chest slots
     * without a chest when it is opened the game's way (no local mod has one).
     */
    public static int horseColumns(net.minecraft.world.entity.animal.equine.AbstractHorse horse) {
        return horse instanceof net.minecraft.world.entity.animal.equine.AbstractChestedHorse chested && chested.hasChest() ? chested.getInventoryColumns() : 0;
    }

    /** {@code ServerboundCustomPayloadPacket.BRAND} (and the client bound one): the channel of the brand payload. */
    public static net.minecraft.resources.Identifier brandChannel() {
        return net.minecraft.network.protocol.common.custom.BrandPayload.TYPE.id();
    }
}
