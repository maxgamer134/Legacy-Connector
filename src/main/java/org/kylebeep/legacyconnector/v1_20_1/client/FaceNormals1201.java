package org.kylebeep.legacyconnector.v1_20_1.client;

import com.google.common.collect.MapMaker;
import com.google.gson.JsonElement;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * The normal of a baked model face as Forge 1.20.1 wrote it: that of the face's direction ({@code ForgeHooksClient.fillNormal}), unless the face says
 * {@code "forge_data": {"calculate_normals": true}}. (Forge's client option {@code calculateAllNormals}, off by default, has no counterpart.) NeoForge 1.21.1
 * calculates the true normal of every face, as Forge 1.16.5 to 1.19.2 did, so an element turned by 45 degrees took other light in a slot, in the hand and
 * on the ground than in 1.20.1. Applies to the models of 1.20.1 mods only.
 *
 * <p>A model's bake says whose model it is ({@link #begin}). A face baked outside one (Mantle's connected and retextured models bake while they are drawn,
 * a menu element bakes its own model) belongs to the mod whose code asked for it.
 */
public final class FaceNormals1201 {
    private FaceNormals1201() {}

    private static final ThreadLocal<Boolean> BY_DIRECTION = new ThreadLocal<>();
    private static final Map<String, Boolean> OWNERS = new ConcurrentHashMap<>();
    /** Face data read with {@code calculate_normals}, which 1.21.1's record has no field for (weak, by identity). */
    private static final Set<ExtraFaceData> CALCULATED = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    /** Begins the bake of the model {@code name}; an unnamed one (a part inside another model) belongs to the model around it. Answers what {@link #end} restores. */
    public static Boolean begin(String name) {
        Boolean outer = BY_DIRECTION.get();
        int colon = name == null ? -1 : name.indexOf(':');
        if (colon > 0) BY_DIRECTION.set(OWNERS.computeIfAbsent(name.substring(0, colon), FaceNormals1201::from1201));
        return outer;
    }

    public static void end(Boolean outer) {
        if (outer == null) BY_DIRECTION.remove();
        else BY_DIRECTION.set(outer);
    }

    private static boolean from1201(String modId) {
        return Forge1201Runtime.modIds().contains(modId) && "1.20.1".equals(Forge1201Runtime.sourceVersion(modId));
    }

    /** Remembers {@code data}, just read from {@code json}, when it asks for calculated normals. */
    public static void read(JsonElement json, ExtraFaceData data) {
        if (json != null && json.isJsonObject() && json.getAsJsonObject().get("calculate_normals") instanceof com.google.gson.JsonPrimitive p && p.isBoolean() && p.getAsBoolean())
            CALCULATED.add(data);
    }

    /** Whether the face being baked with {@code data} has the normal of its direction. */
    public static boolean byDirection(ExtraFaceData data) {
        Boolean of1201 = BY_DIRECTION.get();
        return (of1201 != null ? of1201 : callerFrom1201()) && !CALCULATED.contains(data);
    }

    /** {@code ForgeHooksClient.fillNormal(faceData, facing)} called by a mod: 1.20.1's wrote the direction's normal, the one of older versions calculated it. */
    public static void fillNormal(int[] vertices, Direction facing) {
        fillNormal(vertices, facing, !callerFrom1201());
    }

    /** Forge 1.20.1's {@code fillNormal(faceData, facing, calculateNormals)}, which NeoForge does not have. */
    public static void fillNormal(int[] vertices, Direction facing, boolean calculate) {
        if (calculate) ClientHooks.fillNormal(vertices, facing);
        else fill(vertices, facing);
    }

    /** Whether the nearest code on the stack that is neither the game's, the JDK's nor the layer's was written for 1.20.1. The walk ends at that frame. */
    private static boolean callerFrom1201() {
        Module game = Direction.class.getModule(), neo = ClientHooks.class.getModule(), layer = FaceNormals1201.class.getModule();
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> ofAMod(c.getModule(), game, neo, layer)).findFirst().map(c -> "1.20.1".equals(LegacyCallers.writtenFor(c))).orElse(false));
    }

    private static boolean ofAMod(Module m, Module game, Module neo, Module layer) {
        if (m == game || m == neo || m == layer) return false;
        String name = m.getName();
        return name == null || !name.startsWith("java.") && !name.startsWith("jdk.");
    }

    /** {@code fillNormal(faceData, facing, false)} of Forge 1.20.1 (47.4.0). */
    public static void fill(int[] vertices, Direction facing) {
        Vec3i n = facing.getUnitVec3i();
        int packed = (n.getX() * 127 & 255) | (n.getY() * 127 & 255) << 8 | (n.getZ() * 127 & 255) << 16;
        for (int i = 0; i < 4; i++) vertices[i * 8 + 7] = packed;
    }
}
