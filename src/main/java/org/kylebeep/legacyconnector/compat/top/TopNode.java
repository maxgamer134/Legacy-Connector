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

    /** An item icon; {@code stack} is the modern stack saved as NBT (empty tag: nothing to draw). */
    record Item(CompoundTag stack) implements TopNode {}

    /** An item shown as its name. */
    record ItemLabel(CompoundTag stack) implements TopNode {}

    record Progress(long current, long max, int filled, int alternate, int border, int background, boolean showText, int format, String prefix,
            String suffix, boolean life, boolean armor) implements TopNode {}

    /** A mob portrait; Jade cannot draw one in a tooltip line, so it is shown as the name. */
    record Entity(String name) implements TopNode {}

    /** An element of a mod's own kind: the id its factory was registered under and what it wrote about itself; the client's factory makes it again. */
    record Custom(int id, byte[] data) implements TopNode {}

    record Layout(boolean vertical, int spacing, List<TopNode> children) implements TopNode {}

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
        } else if (node instanceof Entity n) {
            t.putString("k", "e");
            t.putString("s", clip(n.name()));
        } else if (node instanceof Custom n) {
            t.putString("k", "c");
            t.putInt("n", n.id());
            t.putByteArray("d", n.data());
        } else if (node instanceof Layout n) {
            t.putString("k", n.vertical() ? "v" : "h");
            t.putInt("sp", n.spacing());
            ListTag list = new ListTag();
            for (TopNode child : n.children()) {
                CompoundTag c = encode(child, budget);
                if (c != null) list.add(c);
            }
            t.put("c", list);
        }
        return t;
    }

    /** The tree in {@code tag}, or null when it is not one. */
    static TopNode decode(CompoundTag tag) {
        if (tag == null || !tag.contains("k")) return null;
        switch (tag.getStringOr("k", "")) {
            case "t":
                return new Text(tag.getStringOr("s", ""));
            case "i":
                return new Item(tag.getCompoundOrEmpty("i"));
            case "l":
                return new ItemLabel(tag.getCompoundOrEmpty("i"));
            case "p":
                return new Progress(tag.getLongOr("c", 0L), tag.getLongOr("m", 0L), tag.getIntOr("f", 0), tag.getIntOr("a", 0), tag.getIntOr("b", 0), tag.getIntOr("g", 0),
                        tag.getBooleanOr("x", false), tag.getIntOr("n", 0), tag.getStringOr("pre", ""), tag.getStringOr("suf", ""), tag.getBooleanOr("lf", false), tag.getBooleanOr("ar", false));
            case "e":
                return new Entity(tag.getStringOr("s", ""));
            case "c":
                return new Custom(tag.getIntOr("n", 0), tag.getByteArray("d").orElseGet(() -> new byte[0]));
            case "v":
            case "h": {
                List<TopNode> children = new ArrayList<>();
                for (Tag c : org.kylebeep.legacyconnector.core.OldNbt.list(tag, "c", Tag.TAG_COMPOUND)) {
                    TopNode child = decode((CompoundTag) c);
                    if (child != null) children.add(child);
                }
                return new Layout(tag.getStringOr("k", "").equals("v"), tag.getIntOr("sp", 0), children);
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
