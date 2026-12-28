package org.kylebeep.legacyconnector.compat.kubejs;

import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Wrapper;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;

/**
 * What a KubeJS 6 script read from saved data ({@code player.persistentData.flag}, {@code nbt.list[0]}): numbers and strings. KubeJS 7 gives the tag object: a
 * stored {@code false} or 0 counts as true, and in a text a number reads {@code 3.0d} and a string has quotes. Only the scripts that a hosted mod of
 * that time brought along ({@link #register}) get the old values; the pack's own scripts are written for KubeJS 7.
 */
public final class LegacyScriptValues {
    private static final Set<String> PACKS = ConcurrentHashMap.newKeySet();

    private LegacyScriptValues() {}

    /** The scripts of this KubeJS script pack ({@code <pack>:<path>} in KubeJS's log) are KubeJS 6 ones. */
    public static void register(String pack) {
        PACKS.add(pack);
    }

    /** The value a script gets for {@code read}, a member of a map or list as Rhino wrapped it. */
    public static Object read(Context cx, Object read) {
        if (PACKS.isEmpty() || !(read instanceof Wrapper wrapper)) return read;
        Object value = wrapper.unwrap();
        if (!(value instanceof NumericTag) && !(value instanceof StringTag)) return read;
        if (!legacy(Context.getSourcePositionFromStack(cx, new int[1]))) return read;
        return value instanceof NumericTag number ? number.box() : org.kylebeep.legacyconnector.core.OldNbt.string(((StringTag) value));
    }

    private static boolean legacy(String script) {
        int colon = script == null ? -1 : script.indexOf(':');
        return colon > 0 && PACKS.contains(script.substring(0, colon));
    }
}
