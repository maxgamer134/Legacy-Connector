package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The NBT of a Forge fluid stack (1.14.4 to 1.20.1): {@code getTag} and {@code getOrCreateTag} handed out the stack's own tag, so
 * {@code stack.getOrCreateTag().putString("Potion", id)} changed the stack. In 1.21.1 it is the immutable {@code CUSTOM_DATA} component. This tag stores
 * itself in the component after each write; a compound inside it ({@code getCompound}, {@code getOrCreateChildTag}) does so through its parent. Copies of
 * the stack keep their own data, since the component's value is replaced and never changed in place. A stack without data gets none from being asked for
 * its tag, only from a write. Limit: a list taken out of the tag and changed in place is stored with the next write only.
 */
public final class LiveFluidTag extends CompoundTag {
    /** The data the stack has now (a copy), or null while it is still what this tag stored or read last. */
    private final Supplier<CompoundTag> changedElsewhere;
    private final Consumer<CompoundTag> store;

    LiveFluidTag(CompoundTag content, Supplier<CompoundTag> changedElsewhere, Consumer<CompoundTag> store) {
        super(content.tags);
        this.changedElsewhere = changedElsewhere;
        this.store = store;
    }

    private static final class Slot {
        final FluidStack stack;
        CustomData last;

        Slot(FluidStack stack, CustomData last) {
            this.stack = stack;
            this.last = last;
        }

        CompoundTag changed() {
            CustomData now = stack.get(DataComponents.CUSTOM_DATA);
            if (now == last) return null;
            last = now;
            return now == null ? new CompoundTag() : now.copyTag();
        }

        void store(CompoundTag tag) {
            if (stack == FluidStack.EMPTY) return; // shared by the whole game
            last = CustomData.of(tag);
            stack.set(DataComponents.CUSTOM_DATA, last);
        }
    }

    /** {@code FluidStack.getTag()}: null when the stack has no data. */
    public static CompoundTag getTag(FluidStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : view(stack, data);
    }

    /** {@code FluidStack.getOrCreateTag()}. */
    public static CompoundTag getOrCreateTag(FluidStack stack) {
        return view(stack, stack.get(DataComponents.CUSTOM_DATA));
    }

    /** {@code FluidStack.getChildTag(key)}: null when the stack has no data, an empty compound when only the key is absent. */
    public static CompoundTag getChildTag(FluidStack stack, String key) {
        CompoundTag tag = getTag(stack);
        return tag == null ? null : tag.getCompoundOrEmpty(key);
    }

    /** {@code FluidStack.getOrCreateChildTag(key)}. */
    public static CompoundTag getOrCreateChildTag(FluidStack stack, String key) {
        return child(getOrCreateTag(stack), key);
    }

    static CompoundTag child(CompoundTag tag, String key) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, key, Tag.TAG_COMPOUND)) tag.put(key, new CompoundTag());
        return tag.getCompoundOrEmpty(key);
    }

    private static LiveFluidTag view(FluidStack stack, CustomData data) {
        Slot slot = new Slot(stack, data);
        return new LiveFluidTag(data == null ? new CompoundTag() : data.copyTag(), slot::changed, slot::store);
    }

    /** Before a write: takes over what another tag of the same stack stored meanwhile. */
    private void refresh() {
        CompoundTag now = changedElsewhere.get();
        if (now == null) return;
        tags.clear();
        tags.putAll(now.tags);
    }

    @Override
    public CompoundTag getCompound(String key) {
        CompoundTag inner = super.getCompoundOrEmpty(key);
        // an absent key answers a new compound that belongs to no tag, as it always did
        return super.get(key) != inner ? inner : new LiveFluidTag(inner, () -> null, t -> store.accept(this));
    }

    @Override
    public Tag get(String key) {
        return super.get(key) instanceof CompoundTag ? getCompoundOrEmpty(key) : super.get(key);
    }

    @Override
    public Tag put(String key, Tag value) {
        refresh();
        Tag old = super.put(key, value);
        store.accept(this);
        return old;
    }

    @Override
    public void putByte(String key, byte value) {
        refresh();
        super.putByte(key, value);
        store.accept(this);
    }

    @Override
    public void putShort(String key, short value) {
        refresh();
        super.putShort(key, value);
        store.accept(this);
    }

    @Override
    public void putInt(String key, int value) {
        refresh();
        super.putInt(key, value);
        store.accept(this);
    }

    @Override
    public void putLong(String key, long value) {
        refresh();
        super.putLong(key, value);
        store.accept(this);
    }

    @Override
    public void putUUID(String key, java.util.UUID value) {
        refresh();
        org.kylebeep.legacyconnector.core.OldNbt.putUuid(super, key, value);
        store.accept(this);
    }

    @Override
    public void putFloat(String key, float value) {
        refresh();
        super.putFloat(key, value);
        store.accept(this);
    }

    @Override
    public void putDouble(String key, double value) {
        refresh();
        super.putDouble(key, value);
        store.accept(this);
    }

    @Override
    public void putString(String key, String value) {
        refresh();
        super.putString(key, value);
        store.accept(this);
    }

    @Override
    public void putByteArray(String key, byte[] value) {
        refresh();
        super.putByteArray(key, value);
        store.accept(this);
    }

    @Override
    public void putByteArray(String key, java.util.List<Byte> value) {
        refresh();
        super.putByteArray(key, value);
        store.accept(this);
    }

    @Override
    public void putIntArray(String key, int[] value) {
        refresh();
        super.putIntArray(key, value);
        store.accept(this);
    }

    @Override
    public void putIntArray(String key, java.util.List<Integer> value) {
        refresh();
        super.putIntArray(key, value);
        store.accept(this);
    }

    @Override
    public void putLongArray(String key, long[] value) {
        refresh();
        super.putLongArray(key, value);
        store.accept(this);
    }

    @Override
    public void putLongArray(String key, java.util.List<Long> value) {
        refresh();
        super.putLongArray(key, value);
        store.accept(this);
    }

    @Override
    public void putBoolean(String key, boolean value) {
        refresh();
        super.putBoolean(key, value);
        store.accept(this);
    }

    @Override
    public void remove(String key) {
        refresh();
        if (!contains(key)) return;
        super.remove(key);
        store.accept(this);
    }
}
