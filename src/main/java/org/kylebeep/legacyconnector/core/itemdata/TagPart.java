package org.kylebeep.legacyconnector.core.itemdata;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * One piece of item data that an old version kept in the stack's tag and the game keeps in a component: where it is in the tag, how the component reads in
 * the old form, and how an old value becomes the component.
 *
 * <p>The component is the truth. A value it cannot hold, or not exactly, stays in the custom data under its old key ("kept") and is what legacy code sees for
 * as long as the component still says what that value says.</p>
 */
public abstract class TagPart {
    /** The compound the keys are in ({@code display}), or null for the tag itself. */
    private final String parent;
    private final String[] keys;
    /** Whether the value is several keys together (a book's title, author and pages): a compound of those there are. */
    private final boolean several;
    /** The keys of the compound that are other parts' or no part's, when this one's are all the others; else null. */
    private final Set<String> except;
    final DataComponentType<?> type;

    protected TagPart(DataComponentType<?> type, String parent, String key) {
        this(type, parent, false, key);
    }

    protected TagPart(DataComponentType<?> type, String parent, boolean several, String... keys) {
        this.type = type;
        this.parent = parent;
        this.several = several;
        this.keys = keys;
        this.except = null;
    }

    /** A part for everything in the compound {@code parent} that is not in {@code except}, key by key. */
    protected TagPart(DataComponentType<?> type, String parent, Set<String> except) {
        this.type = type;
        this.parent = parent;
        this.several = true;
        this.keys = new String[0];
        this.except = except;
    }

    /** The keys to look at in these compounds (null: none). */
    private Collection<String> keys(Tag... at) {
        if (except == null) return List.of(keys);
        Set<String> out = new LinkedHashSet<>();
        for (Tag tag : at) if (tag instanceof CompoundTag c) out.addAll(c.getAllKeys());
        out.removeAll(except);
        return out;
    }

    // ------------------------------------------------------------------ what each kind of data says

    /** Whether the key is vanilla's on this stack; on another item a key with an everyday name is the mod's own. */
    protected boolean on(ItemStack stack) {
        return true;
    }

    /** The stack's own component in the old form, or null when there is nothing to say. */
    protected abstract Tag read(ItemStack stack);

    /** Makes the old value the component. @return false when it is no value for the component, which is then left alone */
    protected abstract boolean write(ItemStack stack, Tag value);

    /** Takes away what {@link #read} reads. */
    protected void clear(ItemStack stack) {
        set(stack, type, null);
    }

    /** Whether {@link #read} can have anything to say, from the stack's changed components: most stacks have next to none, and are asked very often. */
    protected boolean in(DataComponentPatch changed) {
        return changed.get(type) != null;
    }

    /** Every component {@link #in} looks for. */
    protected List<DataComponentType<?>> types() {
        return List.of(type);
    }

    /** The keys of the whole tag this part's value can be under. */
    final List<String> roots() {
        return parent == null ? List.of(keys) : List.of(parent);
    }

    // ------------------------------------------------------------------ the rules

    /** The value legacy code sees; {@code kept}: what the custom data has under the key. */
    protected Tag show(ItemStack stack, Tag kept) {
        Tag now = read(stack);
        return kept == null || now != null && !says(stack, kept, now) ? now : kept.copy();
    }

    /** Writes a value legacy code changed (null: it took it away). @return what has to stay in the custom data, or null */
    protected Tag apply(ItemStack stack, Tag value) {
        if (value != null && write(stack, value)) return same(value, read(stack)) ? null : value.copy();
        clear(stack);
        return value == null ? null : value.copy();
    }

    /** A value found in the custom data: written there before the layer knew the key, or kept. @return what still has to stay there, or null */
    protected Tag settle(ItemStack stack, Tag kept) {
        Tag now = read(stack);
        if (now != null) return says(stack, kept, now) && !same(kept, now) ? kept : null;
        return !write(stack, kept) || !same(kept, read(stack)) ? kept : null;
    }

    /** Whether the tag's value says no more than the one made from the component, so it need not be kept beside it. */
    protected boolean same(Tag value, Tag now) {
        return value.equals(now);
    }

    /** Whether the component is what {@code kept} becomes. */
    private boolean says(ItemStack stack, Tag kept, Tag now) {
        ItemStack fresh = new ItemStack(stack.getItemHolder());
        return write(fresh, kept) && now.equals(read(fresh));
    }

    /** Whether the old form says all the stack's component says, so nothing has to be carried beside it. */
    public boolean saysAll(ItemStack stack) {
        Tag now = read(stack);
        ItemStack fresh = new ItemStack(stack.getItemHolder());
        return now != null && write(fresh, now) && Objects.equals(fresh.get(type), stack.get(type));
    }

    final boolean sets(DataComponentPatch patch) {
        var held = patch.get(type);
        return held != null && held.isPresent();
    }

    // ------------------------------------------------------------------ the place in the tag

    final Tag get(CompoundTag tag) {
        CompoundTag at = parent == null ? tag : tag.get(parent) instanceof CompoundTag c ? c : null;
        if (at == null) return null;
        if (!several) return at.get(keys[0]);
        CompoundTag out = null;
        for (String key : keys(at)) {
            Tag value = at.get(key);
            if (value == null) continue;
            if (out == null) out = new CompoundTag();
            out.put(key, value);
        }
        return out;
    }

    /** Puts the value (null: none) in its place, touching only what differs. {@code tidy}: a parent left empty by it goes too. */
    final void put(CompoundTag tag, Tag value, boolean tidy) {
        CompoundTag at = tag;
        if (parent != null) {
            Tag there = tag.get(parent);
            if (there == null ? value == null : !(there instanceof CompoundTag)) return;
            at = there == null ? new CompoundTag() : (CompoundTag) there;
            if (there == null) tag.put(parent, at);
        }
        boolean removed = false;
        for (String key : keys(at, value)) {
            Tag now = several ? value == null ? null : ((CompoundTag) value).get(key) : value, was = at.get(key);
            if (Objects.equals(was, now)) continue;
            if (now != null) at.put(key, now);
            else {
                at.remove(key);
                removed = true;
            }
        }
        if (tidy && removed && parent != null && at.isEmpty()) tag.remove(parent);
    }

    /** {@code mine} where it differs from {@code base}, else {@code current}: key by key for a value of several. */
    final Tag merge(Tag base, Tag mine, Tag current) {
        if (!several || mine == null) return mine;
        CompoundTag out = new CompoundTag();
        for (String key : keys(base, mine, current)) {
            Tag was = base instanceof CompoundTag b ? b.get(key) : null, is = ((CompoundTag) mine).get(key);
            Tag value = Objects.equals(was, is) && current instanceof CompoundTag c ? c.get(key) : is;
            if (value != null) out.put(key, value);
        }
        return out;
    }

    // ------------------------------------------------------------------ components

    /** The stack's component when it is not just the item's default. */
    protected static <T> T own(ItemStack stack, DataComponentType<T> type) {
        T value = stack.get(type);
        return value == null || value.equals(stack.getPrototype().get(type)) ? null : value;
    }

    /** Sets a component; null gives the item's default back and leaves no mark, so the stack stacks with a fresh one again. */
    protected static <T> void set(ItemStack stack, DataComponentType<T> type, T value) {
        T target = value != null ? value : stack.getPrototype().get(type);
        if (Objects.equals(target, stack.get(type))) return;
        if (target == null) stack.remove(type);
        else stack.set(type, target);
    }
}
