package org.kylebeep.legacyconnector.v1_13_2.migrate;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_13_2.client.Particle1132;

/**
 * A 1.13 particle that has no drawing of its own and is not on the layer's {@link Particle1132}: the game drew it from the sprite given to {@code setParticleTexture}, on the sheet its
 * {@code getFXLayer} numbered (0 particle atlas, 1 block atlas). 1.21.1 leaves both to the particle. A particle that drew itself in its own
 * {@code renderParticle} gets the plain sprite instead; one on a sheet of its own (3) is not drawn.
 */
public final class Particles1132 {
    private static final Map<Object, TextureAtlasSprite> SPRITES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Field X = field("x"), Y = field("y"), Z = field("z"), OLD_X = field("xo"), OLD_Y = field("yo"), OLD_Z = field("zo"),
            WIDTH = field("bbWidth"), RED = field("rCol"), GREEN = field("gCol"), BLUE = field("bCol"), ALPHA = field("alpha");

    private Particles1132() {}

    /** A mod's particle on the layer's {@link Particle1132} has 1.13's method and draws by itself; the others are drawn here. */
    public static void setSprite(Particle particle, TextureAtlasSprite sprite) {
        if (particle instanceof Particle1132 own) own.func_187117_a(sprite);
        else if (sprite != null) SPRITES.put(particle, sprite);
    }

    public static ParticleRenderType renderType(Object particle) {
        int layer = 0;
        try {
            Method own = Declared.publicMethod(particle.getClass(), "func_70537_b");
            own.setAccessible(true);
            layer = (Integer) own.invoke(particle);
        } catch (NoSuchMethodException e) {
            // the game's default: the particle atlas
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(particle.getClass(), "the particle could not tell its layer, it is not drawn", e);
            return ParticleRenderType.NO_RENDER;
        }
        if (layer == 0) return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        return layer == 1 ? ParticleRenderType.TERRAIN_SHEET : ParticleRenderType.NO_RENDER;
    }

    /** A square facing the camera, as the game's own sprite particles draw. */
    public static void render(Object particle, VertexConsumer consumer, Camera camera, float partialTicks) {
        TextureAtlasSprite sprite = SPRITES.get(particle);
        if (sprite == null) return;
        Vec3 eye = camera.getPosition();
        double px = Mth.lerp(partialTicks, number(OLD_X, particle), number(X, particle));
        double py = Mth.lerp(partialTicks, number(OLD_Y, particle), number(Y, particle));
        double pz = Mth.lerp(partialTicks, number(OLD_Z, particle), number(Z, particle));
        // scale() grows the box from 0.2: the sizes 1.13 drew at are around three quarters of the box
        float half = 0.75F * (float) number(WIDTH, particle);
        Level level = net.minecraft.client.Minecraft.getInstance().level;
        int light = level == null ? 0xF000F0 : LevelRenderer.getLightColor(level, BlockPos.containing(px, py, pz));
        float r = (float) number(RED, particle), g = (float) number(GREEN, particle), b = (float) number(BLUE, particle), a = (float) number(ALPHA, particle);
        float[][] corners = {{1, -1, sprite.getU1(), sprite.getV1()}, {1, 1, sprite.getU1(), sprite.getV0()},
                {-1, 1, sprite.getU0(), sprite.getV0()}, {-1, -1, sprite.getU0(), sprite.getV1()}};
        for (float[] c : corners) {
            Vector3f at = new Vector3f(c[0], c[1], 0).rotate(camera.rotation()).mul(half)
                    .add((float) (px - eye.x), (float) (py - eye.y), (float) (pz - eye.z));
            consumer.addVertex(at.x(), at.y(), at.z()).setUv(c[2], c[3]).setColor(r, g, b, a).setLight(light);
        }
    }

    private static Field field(String name) {
        try {
            Field f = Particle.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    private static double number(Field field, Object particle) {
        try {
            return ((Number) field.get(particle)).doubleValue();
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
