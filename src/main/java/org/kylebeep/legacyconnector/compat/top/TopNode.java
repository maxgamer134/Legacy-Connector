package org.kylebeep.legacyconnector.compat.top;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * What a The One Probe provider built, reduced to what the Jade tooltip shows and able to cross the network: the server runs the (legacy) providers
 * and sends this tree in Jade's server data, the client turns it into tooltip lines. Texts keep TOP's markers ({@code {=i=}} style classes,
 * {@code {*key*}} translations): the client resolves them with its own language.
 */
public sealed interface TopNode {
    /** Largest tree a provider can send: a runaway provider cannot flood the data packet. */
    int MAX_NODES = 96;
    int MAX_TEXT = 256;
    /** Largest custom element, in bytes. */
    int MAX_CUSTOM = 8192;

    record Text(String text) implements TopNode {}

    /** An item icon; {@code stack} is one of the modern stack saved as NBT (empty tag: nothing to draw), {@code count} how many the mod had in it. */
    record Item(CompoundTag stack, int count, int width, int height) implements TopNode {}

    /** An item shown as its name. */
    record ItemLabel(CompoundTag stack) implements TopNode {}

    record Progress(long current, long max, int filled, int alternate, int border, int background, boolean showText, int format, String prefix,
            String suffix, boolean life, boolean armor, int width, int height) implements TopNode {}

    /** A picture of an entity: {@code saved} makes it again on the client (empty: {@code name} is the kind), {@code player} is the id of a player there. */
    record Entity(String name, CompoundTag saved, int player, float scale, int width, int height) implements TopNode {}

    /** A piece of a texture ({@code u} -1: the block atlas' picture of that name), {@code w} x {@code h} of it in room for {@code width} x {@code height}. */
    record Icon(String icon, int u, int v, int w, int h, int width, int height, int textureWidth, int textureHeight) implements TopNode {}

    /** An element of a mod's own kind: the id its factory was registered under and what it wrote about itself; the client's factory makes it again. */
    record Custom(int id, byte[] data) implements TopNode {}

    /** {@code alignment}: 0 at the top or left, 1 in the middle, 2 at the bottom or right; {@code border}: its colour, null for none. */
    record Layout(boolean vertical, int spacing, int alignment, Integer border, List<TopNode> children) implements TopNode {}

    // ------------------------------------------------------------------ wire format

    static CompoundTag encode(TopNode node) {
        int[] budget = {MAX_NODES};
        CompoundTag tag = encode(node, budget);
        return tag == null ? new CompoundTag() : tag;
    }

    private static CompoundTag encode(TopNode node, int[] budget) {
        if (budget[0]-- <= 0) return null;
        CompoundTag t = new CompoundTag();
        if (node instanceof Text n) {
            t.putString("k", "t");
            t.putString("s", clip(n.text()));
        } else if (node instanceof Item n) {
            t.putString("k", "i");
            t.put("i", n.stack());
            t.putInt("n", n.count());
            size(t, n.width(), n.height());
        } else if (node instanceof ItemLabel n) {
            t.putString("k", "l");
            t.put("i", n.stack());
        } else if (node instanceof Progress n) {
            t.putString("k", "p");
            t.putLong("c", n.current());
            t.putLong("m", n.max());
            t.putInt("f", n.filled());
            t.putInt("a", n.alternate());
            t.putInt("b", n.border());
            t.putInt("g", n.background());
            t.putBoolean("x", n.showText());
            t.putInt("n", n.format());
            t.putString("pre", clip(n.prefix()));
            t.putString("suf", clip(n.suffix()));
            t.putBoolean("lf", n.life());
            t.putBoolean("ar", n.armor());
            size(t, n.width(), n.height());
        } else if (node instanceof Entity n) {
            t.putString("k", "e");
            t.putString("s", clip(n.name()));
            if (n.saved().sizeInBytes() <= MAX_CUSTOM) t.put("e", n.saved());
            t.putInt("p", n.player());
            t.putFloat("sc", n.scale());
            size(t, n.width(), n.height());
        } else if (node instanceof Icon n) {
            t.putString("k", "x");
            t.putString("s", clip(n.icon()));
            t.putIntArray("d", new int[] {n.u(), n.v(), n.w(), n.h(), n.textureWidth(), n.textureHeight()});
            size(t, n.width(), n.height());
        } else if (node instanceof Custom n) {
            t.putString("k", "c");
            t.putInt("n", n.id());
            t.putByteArray("d", n.data());
        } else if (node instanceof Layout n) {
            t.putString("k", n.vertical() ? "v" : "h");
            t.putInt("sp", n.spacing());
            t.putInt("al", n.alignment());
            if (n.border() != null) t.putInt("b", n.border());
            ListTag list = new ListTag();
            for (TopNode child : n.children()) {
                CompoundTag c = encode(child, budget);
                if (c != null) list.add(c);
            }
            t.put("c", list);
        }
        return t;
    }

    private static void size(CompoundTag t, int width, int height) {
        t.putInt("w", width);
        t.putInt("h", height);
    }

    /** The tree in {@code tag}, or null when it is not one. */
    static TopNode decode(CompoundTag tag) {
        if (tag == null || !tag.contains("k")) return null;
        switch (tag.getString("k")) {
            case "t":
                return new Text(tag.getString("s"));
            case "i":
                return new Item(tag.getCompound("i"), tag.getInt("n"), tag.getInt("w"), tag.getInt("h"));
            case "l":
                return new ItemLabel(tag.getCompound("i"));
            case "p":
                return new Progress(tag.getLong("c"), tag.getLong("m"), tag.getInt("f"), tag.getInt("a"), tag.getInt("b"), tag.getInt("g"),
                        tag.getBoolean("x"), tag.getInt("n"), tag.getString("pre"), tag.getString("suf"), tag.getBoolean("lf"), tag.getBoolean("ar"),
                        tag.getInt("w"), tag.getInt("h"));
            case "e":
                return new Entity(tag.getString("s"), tag.getCompound("e"), tag.getInt("p"), tag.getFloat("sc"), tag.getInt("w"), tag.getInt("h"));
            case "x": {
                int[] d = tag.getIntArray("d");
                return d.length != 6 ? null : new Icon(tag.getString("s"), d[0], d[1], d[2], d[3], tag.getInt("w"), tag.getInt("h"), d[4], d[5]);
            }
            case "c":
                return new Custom(tag.getInt("n"), tag.getByteArray("d"));
            case "v":
            case "h": {
                List<TopNode> children = new ArrayList<>();
                for (Tag c : tag.getList("c", Tag.TAG_COMPOUND)) {
                    TopNode child = decode((CompoundTag) c);
                    if (child != null) children.add(child);
                }
                return new Layout(tag.getString("k").equals("v"), tag.getInt("sp"), tag.getInt("al"), tag.contains("b") ? tag.getInt("b") : null, children);
            }
            default:
                return null;
        }
    }

    /** The text without TOP's style markers and section-sign codes. */
    static String visible(String text) {
        return text.replaceAll("\\{=.?=}", "").replaceAll("\u00a7.", "");
    }

    private static String clip(String s) {
        if (s == null) return "";
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    /** Whether the tree shows nothing (no text, item, bar or portrait anywhere in it). */
    static boolean isEmpty(TopNode node) {
        if (node instanceof Layout l) {
            for (TopNode c : l.children()) if (!isEmpty(c)) return false;
            return true;
        }
        if (node instanceof Text t) return visible(t.text()).isBlank();
        return false;
    }
}
