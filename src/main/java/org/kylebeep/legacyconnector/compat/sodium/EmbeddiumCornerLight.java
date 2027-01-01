package org.kylebeep.legacyconnector.compat.sodium;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.kylebeep.legacyconnector.v1_12_2.client.CornerLight1122;
import org.slf4j.LoggerFactory;

/**
 * PACK COMPAT (Embeddium 1.0, mod id "embeddium"): what {@code SodiumCornerLight} does for Sodium. Embeddium's quads are the game's, and its light of a face has
 * two public arrays. With NeoForge's own lighting chosen in its settings, Embeddium's faces have Forge's light already. Read in Embeddium 1.0.15.
 */
public final class EmbeddiumCornerLight {
    private static final String SMOOTH = "org.embeddedt.embeddium.impl.model.light.smooth.SmoothLightPipeline", FLAT = "org.embeddedt.embeddium.impl.model.light.flat.FlatLightPipeline";
    private static volatile Access access;
    private static volatile boolean failed;

    private EmbeddiumCornerLight() {}

    /** Embeddium starts with a block in one of its layers: what is known about the places around the last one is forgotten. */
    public static void nextBlock(BlockState state) {
        if (!failed && CornerLight1122.applies(state)) CornerLight1122.nextBlock();
    }

    /** After Embeddium lit a face: writes Forge's light over it where that differs. {@code lighter}: the one it used; {@code data}: its {@code QuadLightData}. */
    public static void light(Object lighter, Object quad, Object data, DrawnBlock block) {
        if (failed || !(quad instanceof BakedQuad baked) || !CornerLight1122.applies(block.state())) return;
        Boolean smooth = smooth(lighter.getClass().getName());
        if (smooth == null) return;
        try {
            Access a = access;
            if (a == null) access = a = new Access(data.getClass());
            light(a, baked, data, smooth, block.localSlice(), block.state(), block.pos());
        } catch (Throwable e) {
            failed = true;
            LoggerFactory.getLogger("LegacyConnector/Render").warn("Slanted and inset faces of old mods' models keep Embeddium's light: this build of it has"
                    + " other members", e);
        }
    }

    /** Whether the lighter of the class lights corner by corner; null for one that is neither of the two (Forge's). */
    static Boolean smooth(String lighter) {
        return lighter.equals(SMOOTH) ? Boolean.TRUE : lighter.equals(FLAT) ? Boolean.FALSE : null;
    }

    static boolean light(Access a, BakedQuad quad, Object data, boolean smooth, BlockAndTintGetter level, BlockState state, BlockPos pos) throws Throwable {
        return CornerLight1122.light(quad.getVertices(), quad.getDirection(), quad.isShade(), smooth, level, state, pos,
                (float[]) a.brightness.invokeExact(data), (int[]) a.lightmap.invokeExact(data));
    }

    /** The two arrays of Embeddium's light of a face. */
    static final class Access {
        final MethodHandle brightness, lightmap;

        Access(Class<?> light) throws ReflectiveOperationException {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            brightness = lookup.unreflectGetter(light.getField("br")).asType(MethodType.methodType(float[].class, Object.class));
            lightmap = lookup.unreflectGetter(light.getField("lm")).asType(MethodType.methodType(int[].class, Object.class));
        }
    }
}
