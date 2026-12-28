package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonSerializationContext;
import java.lang.reflect.Type;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Legacy code handing an object to Gson ({@code context.serialize(stack.getTag())}, {@code gson.toJsonTree(tag)}). Gson picks the adapter by the
 * object's exact class: a mod registers its NBT adapter for {@code CompoundTag}, and on 1.20.1 {@code getTag()} answered exactly that. The layer's stack
 * tag is a live view (a subclass holding its stack), so Gson fell back to its reflective adapter, walked into the stack and recursed back into the
 * mod's stack adapter until the stack overflowed. A layer tag view goes to Gson as the plain tag it reads as; every other object is passed on as it is.
 */
public final class GsonTags1201 {
    private GsonTags1201() {}

    /** The plain tag a layer tag view reads as; any other object unchanged. */
    static Object plain(Object src) {
        if (src instanceof LiveItemTag live) return live.plain();
        if (src instanceof CompoundTag tag && src.getClass() != CompoundTag.class && src.getClass().getName().startsWith("org.kylebeep.")) {
            CompoundTag out = new CompoundTag();
            for (String k : tag.keySet()) {
                Tag t = tag.get(k);
                if (t != null) out.put(k, t.copy());
            }
            return out;
        }
        if (src instanceof net.minecraft.nbt.ListTag list && LiveItemTag.isView(list)) return list.copy();
        return src;
    }

    public static JsonElement serialize(JsonSerializationContext context, Object src) {
        return context.serialize(plain(src));
    }

    public static JsonElement serialize(JsonSerializationContext context, Object src, Type type) {
        Object p = plain(src);
        return context.serialize(p, p != src && type == src.getClass() ? p.getClass() : type);
    }

    public static JsonElement toJsonTree(Gson gson, Object src) {
        return gson.toJsonTree(plain(src));
    }

    public static String toJson(Gson gson, Object src) {
        return gson.toJson(plain(src));
    }
}
