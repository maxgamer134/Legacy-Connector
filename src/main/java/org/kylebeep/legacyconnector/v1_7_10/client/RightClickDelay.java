package org.kylebeep.legacyconnector.v1_7_10.client;

import java.lang.reflect.Field;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** The modern client's {@code rightClickDelay}: ticks until a held right click uses the item again. */
public final class RightClickDelay {
    private RightClickDelay() {}

    /** Loaded with the first use on a client only. */
    private static final class Client {
        static final Field DELAY = find();

        private static Field find() {
            try {
                return ObfuscationReflectionHelper.findField(net.minecraft.client.Minecraft.class, "rightClickDelay");
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    public static int get() {
        if (!FMLEnvironment.getDist().isClient() || Client.DELAY == null) return 0;
        try {
            return Client.DELAY.getInt(net.minecraft.client.Minecraft.getInstance());
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    public static void set(int ticks) {
        if (!FMLEnvironment.getDist().isClient() || Client.DELAY == null) return;
        try {
            Client.DELAY.setInt(net.minecraft.client.Minecraft.getInstance(), ticks);
        } catch (IllegalAccessException e) {
            // the game keeps its own delay
        }
    }
}
