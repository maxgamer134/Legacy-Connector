package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Item tag keys of a mod whose native build keeps the value in a data component: 1.20.1 code that reads or writes the key reads and writes the component, so
 * the native mod sees what an add-on stored and the other way round. The loader does the same for data files ({@code ModData1201}).
 */
public final class ModTagKeys {
    private ModTagKeys() {}

    /** How the value was written in the tag. */
    public enum Form {
        /** The component's own saved form. */
        SAME(t -> t, t -> t),
        /** A text in upper case; the component's is in lower case. */
        UPPER(t -> t instanceof StringTag s ? StringTag.valueOf(s.getAsString().toLowerCase(Locale.ROOT)) : null,
                t -> StringTag.valueOf(t.getAsString().toUpperCase(Locale.ROOT))),
        /** A flag; the component is there or not. */
        FLAG(t -> t instanceof NumericTag n && n.getAsByte() != 0 ? new CompoundTag() : null, t -> ByteTag.ONE);

        private final UnaryOperator<Tag> now, old;

        Form(UnaryOperator<Tag> now, UnaryOperator<Tag> old) {
            this.now = now;
            this.old = old;
        }
    }

    /** The key is the component; nothing happens without the native build, whose component is missing then. */
    public static void add(String key, String component, Form form) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse(component));
        if (type != null) ItemTagKeys.add(key, type, form.now, form.old);
    }

    /** A value the component holds a part of only, and the rest of it, which stays in the custom data under the key. */
    public interface Split<T> {
        /** The old value; {@code component} and {@code rest} are null when the stack has none. Null when there is no value. */
        Tag old(T component, Tag rest);

        /** The component of an old value; null when it is no value of this key. */
        T component(Tag old);

        /** What the component cannot hold of an old value it takes, or null. */
        Tag rest(Tag old);
    }

    /** A key that is the component on the stacks {@code on} names; on any other stack it is a mod's own. */
    public static <T> void add(String key, DataComponentType<T> component, Predicate<ItemStack> on, Split<T> form) {
        ItemTagKeys.addSplit(key, component, on, form);
    }

    /** An earlier name of a key, which the 1.20.1 build still read: a value written under it reaches the component; {@code renamed} is {@code old, new} fields. */
    public static void addEarlier(String key, String component, String... renamed) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse(component));
        if (type == null) return;
        ItemTagKeys.add(key, type, t -> {
            if (!(t instanceof CompoundTag c) || renamed.length == 0) return t;
            CompoundTag out = c.copy();
            for (int i = 0; i < renamed.length; i += 2) {
                Tag value = out.get(renamed[i]);
                if (value == null) continue;
                out.remove(renamed[i]);
                out.put(renamed[i + 1], value);
            }
            return out;
        }, null);
    }
}
