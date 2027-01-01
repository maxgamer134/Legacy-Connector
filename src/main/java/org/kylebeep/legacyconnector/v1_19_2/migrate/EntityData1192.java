package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.DataItem;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import org.jetbrains.annotations.Nullable;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round11Compat;

/**
 * 1.19.2 entity data sync: values travelled as {@code DataItem}s (accessor + value); 1.19.3 split the wire form off into {@code DataValue}s
 * (id + serializer + value). Mods that send entity data in their own packets (multipart bosses, copies of another entity's data) call the 1.19.2 forms;
 * these keep the same wire format (id byte, serializer id, value, then 255) and hand back {@code DataItem}s where 1.19.2 did.
 */
public final class EntityData1192 {
    private static final int EOF_MARKER = 255;

    private EntityData1192() {}

    /** {@code SynchedEntityData.getAll()}: copies of every item, or null when the entity defines none (1.19.2). */
    @Nullable
    public static List<DataItem<?>> getAll(SynchedEntityData data) {
        List<DataItem<?>> all = null;
        for (DataItem<?> item : data.itemsById) {
            if (item == null) continue;
            if (all == null) all = new ArrayList<>();
            all.add(copy(item));
        }
        return all;
    }

    /** {@code DataItem.copy()}: the same accessor with a copy of the value. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DataItem<?> copy(DataItem<?> item) {
        EntityDataAccessor accessor = item.getAccessor();
        return new DataItem(accessor, accessor.serializer().copy(item.getValue()));
    }

    /** 1.19.2 {@code packDirty()}: the dirty values as items (1.21.1 hands out wire values), null when nothing changed. */
    @Nullable
    public static List<DataItem<?>> packDirty(SynchedEntityData data) {
        return items(data.packDirty());
    }

    /** 1.19.2 {@code assignValues(items)}: a 1.19.2 list holds items, which 1.21.1 takes as wire values. */
    public static void assignValues(SynchedEntityData data, List<?> values) {
        if (values == null) return;
        List<DataValue<?>> wire = new ArrayList<>(values.size());
        for (Object v : values) wire.add(value(v));
        data.assignValues(wire);
    }

    /** What a mod's own {@code packDirty()} answers, as the wire values the game sends; null (nothing changed) stays null. */
    @Nullable
    public static List<?> wire(@Nullable List<?> items) {
        if (items == null) return null;
        List<DataValue<?>> wire = new ArrayList<>(items.size());
        for (Object item : items) wire.add(value(item));
        return wire;
    }

    /** {@code SynchedEntityData.assignValue(target, source)}: the source's value in the target item. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void assignValue(SynchedEntityData data, DataItem target, DataItem source) {
        target.setValue(source.getValue());
    }

    /** {@code SynchedEntityData.pack(items, buffer)}: every item, then the end marker. */
    public static void pack(@Nullable List<?> items, FriendlyByteBuf buffer) {
        if (items != null) {
            for (Object item : items) Round11Compat.dataValueWrite(value(item), buffer);
        }
        buffer.writeByte(EOF_MARKER);
    }

    /** {@code SynchedEntityData.unpack(buffer)}: the items up to the end marker, or null when there are none. */
    @Nullable
    public static List<DataItem<?>> unpack(FriendlyByteBuf buffer) {
        List<DataItem<?>> items = null;
        int id;
        while ((id = buffer.readUnsignedByte()) != EOF_MARKER) {
            if (items == null) items = new ArrayList<>();
            items.add(item(Round11Compat.dataValueRead(buffer, id)));
        }
        return items;
    }

    @Nullable
    static List<DataItem<?>> items(@Nullable List<DataValue<?>> values) {
        if (values == null) return null;
        List<DataItem<?>> items = new ArrayList<>(values.size());
        for (DataValue<?> v : values) items.add(item(v));
        return items;
    }

    /** 1.19.2 {@code packet.getUnpackedData()}: the packet's own list, which 1.19.3 and later fill with wire values ({@link #live}). */
    public static List<DataItem<?>> unpackedData(ClientboundSetEntityDataPacket packet) {
        return live(packet.packedItems());
    }

    /**
     * A list of wire values as 1.19.2's items. What a mod removes, adds or replaces is removed, added or replaced in the list itself: Debugify takes the
     * player's own pose out of the packet before the game reads it (its repair of MC-159163).
     */
    static List<DataItem<?>> live(List<DataValue<?>> values) {
        return new AbstractList<>() {
            @Override
            public DataItem<?> get(int index) {
                return item(values.get(index));
            }

            @Override
            public int size() {
                return values.size();
            }

            @Override
            public DataItem<?> set(int index, DataItem<?> item) {
                return item(values.set(index, value(item)));
            }

            @Override
            public void add(int index, DataItem<?> item) {
                values.add(index, value(item));
                modCount++;
            }

            @Override
            public DataItem<?> remove(int index) {
                modCount++;
                return item(values.remove(index));
            }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static DataItem<?> item(DataValue<?> v) {
        return new DataItem(new EntityDataAccessor(v.id(), v.serializer()), v.value());
    }

    static DataValue<?> value(Object o) {
        return o instanceof DataItem<?> item ? item.value() : (DataValue<?>) o;
    }
}
