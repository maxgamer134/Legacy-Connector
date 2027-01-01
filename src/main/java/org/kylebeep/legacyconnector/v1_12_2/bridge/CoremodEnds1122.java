package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.advancements.FunctionManager;
import legacyconnector.v1_12_2.net.minecraft.client.settings.KeyBinding;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.Method;

/**
 * Where the modern game does what a short method of 1.12.2 did that coremods put code at the start and the end of: the tick of the functions, a key asked
 * whether it is down, a biome asked whether it rains there. Code in methods only legacy mods call needs no place: it runs in the shim's method
 * ({@code CoremodShimPlaces}). The mixins that ask are applied only when a coremod hooks the method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
public final class CoremodEnds1122 {
    private CoremodEnds1122() {}

    static void touch() {
    }

    /** FunctionManager.update; the shim's own goes through the modern tick. Value: the function manager. */
    public static final Method FUNCTIONS = new Method("functions tick", Set.of("net/minecraft/advancements/FunctionManager.func_73660_a()V"), null, null, FunctionManager.class);
    /** Biome.canRain. Value: the biome. */
    public static final Method RAINS = new Method("biome rains", Set.of("net/minecraft/world/biome/Biome.func_76738_d()Z"), boolean.class, boolean.class,
            legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class).besideShim();

    public static void functionsTick(boolean start) {
        if (!FUNCTIONS.listed()) return;
        FunctionManager manager = legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance().getFunctionManager();
        if (start) FUNCTIONS.start(manager);
        else FUNCTIONS.end(manager);
    }

    /** 1.12.2 asked a biome whether it rains where it was not cold enough for snow. */
    public static Biome.Precipitation rains(Biome biome, Biome.Precipitation own) {
        if (own == Biome.Precipitation.SNOW || !RAINS.listed()) return own;
        var key = CoremodAsked1122.biomeKey(biome);
        if (key == null) return own;
        boolean rain = own == Biome.Precipitation.RAIN;
        if (!(RAINS.answer(rain, BiomeBridge1122.legacy(key)) instanceof Boolean now) || now == rain) return own;
        return now ? Biome.Precipitation.RAIN : Biome.Precipitation.NONE;
    }

    /** Client places (named on the client only). */
    public static final class Client {
        private Client() {}

        static void touch() {
        }

        /** KeyBinding.isKeyDown; the shim's own asks the modern mapping. Value: the key binding. */
        public static final Method KEY_DOWN = new Method("key down", Set.of("net/minecraft/client/settings/KeyBinding.func_151470_d()Z"), boolean.class, boolean.class, KeyBinding.class);

        public static boolean keyDown(Object mapping, boolean own) {
            if (!KEY_DOWN.listed()) return own;
            KeyBinding key = KeyBinding.mcc$of(mapping);
            return key != null && KEY_DOWN.answer(own, key) instanceof Boolean now ? now : own; // a key 1.12.2 had no binding for was asked by nobody
        }
    }
}
