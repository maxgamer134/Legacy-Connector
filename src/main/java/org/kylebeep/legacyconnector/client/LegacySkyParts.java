package org.kylebeep.legacyconnector.client;

import java.util.Random;

/**
 * The three meshes {@code RenderGlobal} built when it was made and drew its sky with, which mods' own sky renderers draw too: the plane above, the plane
 * below and the stars. 1.7.10 and 1.12.2 have the same vertices in the same order (read from both versions' {@code RenderGlobal}); all are quads.
 */
public final class LegacySkyParts {
    private LegacySkyParts() {}

    public interface Vertices {
        void add(double x, double y, double z);
    }

    /** The plane at {@code y}: 13 by 13 quads of 64 blocks, seen from below, or from above when {@code reverse}. */
    public static void plane(float y, boolean reverse, Vertices out) {
        for (int x = -384; x <= 384; x += 64) {
            for (int z = -384; z <= 384; z += 64) {
                int first = reverse ? x + 64 : x, second = reverse ? x : x + 64;
                out.add(first, y, z);
                out.add(second, y, z);
                out.add(second, y, z + 64);
                out.add(first, y, z + 64);
            }
        }
    }

    /** The stars: 1500 tries with a fixed seed, each a small turned square on a sphere of 100 blocks. */
    public static void stars(Vertices out) {
        Random random = new Random(10842L);
        for (int i = 0; i < 1500; i++) {
            double x = random.nextFloat() * 2.0F - 1.0F;
            double y = random.nextFloat() * 2.0F - 1.0F;
            double z = random.nextFloat() * 2.0F - 1.0F;
            double size = 0.15F + random.nextFloat() * 0.1F;
            double length = x * x + y * y + z * z;
            if (!(length < 1.0 && length > 0.01)) continue;
            length = 1.0 / Math.sqrt(length);
            x *= length;
            y *= length;
            z *= length;
            double yaw = Math.atan2(x, z), sinYaw = Math.sin(yaw), cosYaw = Math.cos(yaw);
            double pitch = Math.atan2(Math.sqrt(x * x + z * z), y), sinPitch = Math.sin(pitch), cosPitch = Math.cos(pitch);
            double roll = random.nextDouble() * Math.PI * 2.0, sinRoll = Math.sin(roll), cosRoll = Math.cos(roll);
            for (int corner = 0; corner < 4; corner++) {
                double a = ((corner & 2) - 1) * size, b = ((corner + 1 & 2) - 1) * size;
                double up = a * cosRoll - b * sinRoll, side = b * cosRoll + a * sinRoll, depth = -up * cosPitch;
                out.add(x * 100.0 + (depth * sinYaw - side * cosYaw), y * 100.0 + up * sinPitch, z * 100.0 + (side * sinYaw + depth * cosYaw));
            }
        }
    }
}
