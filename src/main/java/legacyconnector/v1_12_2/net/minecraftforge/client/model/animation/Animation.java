package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Forge 1.12.2 animation clock: world time in seconds, with the partial tick of the frame being drawn. */
public enum Animation {
    INSTANCE;

    private float clientPartialTickTime = Float.NaN;
    private static java.lang.ref.WeakReference<World> world = new java.lang.ref.WeakReference<>(null);
    private static long epochTime;

    public static float getWorldTime(World world) {
        return getWorldTime(world, 0.0F);
    }

    public static float getWorldTime(World world, float tickProgress) {
        if (world == null) return tickProgress / 20.0F;
        return ((float) (world.getTotalWorldTime() - epoch(world)) + tickProgress) / 20.0F;
    }

    /** The clock starts at a world's first question: the time of an old world leaves a float no room for parts of a tick. */
    private static synchronized long epoch(World asked) {
        if (world.get() != asked) {
            world = new java.lang.ref.WeakReference<>(asked);
            epochTime = asked.getTotalWorldTime();
        }
        return epochTime;
    }

    public static void setClientPartialTickTime(float clientPartialTickTime) {
        INSTANCE.clientPartialTickTime = clientPartialTickTime;
    }

    public static float getPartialTickTime() {
        try {
            return net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        } catch (RuntimeException | LinkageError e) {
            return Float.isNaN(INSTANCE.clientPartialTickTime) ? 0.0F : INSTANCE.clientPartialTickTime;
        }
    }
}
