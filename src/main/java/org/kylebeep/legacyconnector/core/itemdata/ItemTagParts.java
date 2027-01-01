package org.kylebeep.legacyconnector.core.itemdata;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The {@link TagPart}s a hosted version has: the tag legacy code sees made from a stack, and a changed tag written back. */
public final class ItemTagParts {
    private final TagPart[] parts;
    /** The parts that speak for an item's default too, and what the others need to have anything to say. */
    private final TagPart[] always;
    private final Set<DataComponentType<?>> types = new HashSet<>();
    private final Set<String> roots = new HashSet<>();

    public ItemTagParts(TagPart... parts) {
        this.parts = parts;
        this.always = Arrays.stream(parts).filter(p -> p.in(DataComponentPatch.EMPTY)).toArray(TagPart[]::new);
        for (TagPart part : parts) {
            types.addAll(part.types());
            roots.addAll(part.roots());
        }
    }

    /** Whether no part has anything to say about a stack with this tag: true for most stacks, and one look at what they do have tells. */
    private boolean silent(ItemStack stack, DataComponentPatch changed, CompoundTag tag) {
        for (TagPart part : always) if (part.on(stack)) return false;
        if (!changed.isEmpty()) for (var e : changed.entrySet()) if (types.contains(e.getKey())) return false;
        if (!tag.isEmpty()) for (String key : tag.getAllKeys()) if (roots.contains(key)) return false;
        return true;
    }

    /** Whether any part is made from this component, on whatever stack. */
    public boolean knows(DataComponentType<?> type) {
        return types.contains(type);
    }

    /** The part a component is shown by on this stack, or null. */
    public TagPart of(ItemStack stack, DataComponentType<?> type) {
        for (TagPart part : parts) if (part.type == type && part.on(stack)) return part;
        return null;
    }

    /** The components the parts are made from: equal as long as {@link #show} gives the same for the same custom data. */
    public Object[] sources(ItemStack stack) {
        Object[] out = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = stack.get(parts[i].type);
        return out;
    }

    /** Values found in the custom data become components. Cheap for a stack without custom data. */
    public void adopt(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) return;
        CompoundTag changed = null;
        for (TagPart part : parts) {
            Tag kept = part.get(data.getUnsafe());
            if (kept == null || !part.on(stack)) continue;
            Tag left = part.settle(stack, kept);
            if (Objects.equals(left, kept)) continue;
            if (changed == null) changed = data.copyTag();
            part.put(changed, left, true);
        }
        if (changed == null) return;
        if (changed.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(changed));
    }

    /** Puts what the components say into a tag made from the stack's custom data. */
    public CompoundTag show(ItemStack stack, CompoundTag data) {
        DataComponentPatch changed = stack.getComponentsPatch();
        if (silent(stack, changed, data)) return data;
        for (TagPart part : parts) {
            Tag kept = part.get(data);
            if ((kept != null || part.in(changed)) && part.on(stack)) part.put(data, part.show(stack, kept), true);
        }
        return data;
    }

    /** The values of all parts in a tag, copied, to tell later which of them legacy code changed. */
    public Tag[] values(ItemStack stack, CompoundTag tag) {
        Tag[] out = new Tag[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Tag value = parts[i].on(stack) ? parts[i].get(tag) : null;
            out[i] = value == null ? null : value.copy();
        }
        return out;
    }

    /** The tag without the parts' values: the same object when it has none. */
    public CompoundTag strip(ItemStack stack, CompoundTag tag) {
        CompoundTag out = tag;
        for (TagPart part : parts) {
            if (part.get(tag) == null || !part.on(stack)) continue;
            if (out == tag) out = tag.copy();
            part.put(out, null, true);
        }
        return out;
    }

    /**
     * Writes the parts of {@code shown} that differ from {@code base} (null: all of them) to the stack.
     *
     * @param applied components just put on the stack that a tag without the old key does not take away again, or null
     * @param kept    the stack's custom data
     * @param data    receives what the custom data has to hold for the parts
     * @return which parts were written
     */
    public boolean[] write(ItemStack stack, CompoundTag shown, Tag[] base, DataComponentPatch applied, CompoundTag kept, CompoundTag data) {
        boolean[] own = new boolean[parts.length];
        DataComponentPatch changed = stack.getComponentsPatch();
        for (int i = 0; i < parts.length; i++) {
            TagPart part = parts[i];
            Tag mine = part.get(shown), left = kept == null ? null : part.get(kept);
            if (mine == null && left == null && !part.in(changed) && (base == null || base[i] == null) || !part.on(stack)) continue;
            own[i] = base == null || !Objects.equals(mine, base[i]);
            if (own[i] && !(mine == null && applied != null && part.sets(applied))) {
                Tag current = part.show(stack, left);
                Tag value = base == null ? mine : part.merge(base[i], mine, current);
                if (!Objects.equals(value, current)) left = part.apply(stack, value);
            }
            if (left != null) part.put(data, left.copy(), false);
        }
        return own;
    }

    /** Brings the parts of a tag legacy code holds up to date, those it just wrote excepted. */
    public void refresh(ItemStack stack, CompoundTag shown, CustomData data, boolean[] own) {
        for (int i = 0; i < parts.length; i++) {
            if (!own[i] && parts[i].on(stack)) parts[i].put(shown, parts[i].show(stack, data == null ? null : parts[i].get(data.getUnsafe())), false);
        }
    }

    /**
     * Brings a tag legacy code holds up to the components, in place: a value that is still as in {@code seen} (the tag when it last matched the stack) becomes
     * the current one, a value legacy code changed since stays. {@code seen} becomes what the stack says now.
     */
    public void follow(ItemStack stack, CompoundTag held, CompoundTag seen, CustomData data) {
        DataComponentPatch changed = stack.getComponentsPatch();
        for (TagPart part : parts) {
            Tag kept = data == null ? null : part.get(data.getUnsafe()), was = part.get(seen);
            if (kept == null && was == null && !part.in(changed) || !part.on(stack)) continue;
            Tag now = part.show(stack, kept);
            if (Objects.equals(part.get(held), was)) part.put(held, now == null ? null : now.copy(), true);
            part.put(seen, now, true);
        }
    }

    /** Whether two tags have the same values for all parts, wherever they mean something. */
    public boolean same(CompoundTag a, CompoundTag b) {
        for (TagPart part : parts) if (!Objects.equals(part.get(a), part.get(b))) return false;
        return true;
    }

    /** Whether the tag has a value of any part. */
    public boolean any(CompoundTag tag) {
        for (TagPart part : parts) if (part.get(tag) != null) return true;
        return false;
    }

    /** Takes every part's component off the stack, as when its tag is removed. */
    public void clear(ItemStack stack) {
        for (TagPart part : parts) if (part.on(stack)) part.apply(stack, null);
    }
}
