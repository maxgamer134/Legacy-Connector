package legacyconnector.v1_12_2.net.minecraft.profiler;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 1.8.9's usage snooper as a source of environment facts ({@code Minecraft.getPlayerUsageSnooper()}): the modern game collects no such
 * statistics and nothing is sent, so it never runs. The facts are 1.8.9's under its names, worked out when asked; the lists of OpenGL
 * extensions are left out.
 */
public class PlayerUsageSnooper {
    /** The client's snooper (not a 1.8.9 member). */
    public static final PlayerUsageSnooper mcc$CLIENT = new PlayerUsageSnooper();
    private final Map<String, Object> snooperStats = new java.util.HashMap<>();
    private final Map<String, Object> clientStats = new java.util.HashMap<>();
    private final String uniqueID = java.util.UUID.randomUUID().toString();
    private final long minecraftStartTimeMilis = System.currentTimeMillis();

    private PlayerUsageSnooper() {
    }

    /** Does nothing: there is nowhere to send to. */
    public void startSnooper() {
    }

    public void stopSnooper() {
    }

    public boolean isSnooperRunning() {
        return false;
    }

    public void addMemoryStatsToSnooper() {
        Runtime runtime = Runtime.getRuntime();
        addStatToSnooper("memory_total", runtime.totalMemory());
        addStatToSnooper("memory_max", runtime.maxMemory());
        addStatToSnooper("memory_free", runtime.freeMemory());
        addStatToSnooper("cpu_cores", runtime.availableProcessors());
    }

    public void addClientStat(String name, Object value) {
        synchronized (this) {
            clientStats.put(name, value);
        }
    }

    public void addStatToSnooper(String name, Object value) {
        synchronized (this) {
            snooperStats.put(name, value);
        }
    }

    public Map<String, String> getCurrentStats() {
        addMemoryStatsToSnooper();
        addClientStat("snooper_token", uniqueID);
        addStatToSnooper("snooper_token", uniqueID);
        addStatToSnooper("os_name", System.getProperty("os.name"));
        addStatToSnooper("os_version", System.getProperty("os.version"));
        addStatToSnooper("os_architecture", System.getProperty("os.arch"));
        addStatToSnooper("java_version", System.getProperty("java.version"));
        addClientStat("version", "1.8.9");
        addClientStat("run_time", (System.currentTimeMillis() - minecraftStartTimeMilis) / 60L * 1000L); // 1.8.9's own arithmetic
        addClientStat("endianness", java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN ? "little" : "big");
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) Client.addTo(this);
        Map<String, String> out = new LinkedHashMap<>();
        synchronized (this) {
            snooperStats.forEach((name, value) -> out.put(name, String.valueOf(value)));
            clientStats.forEach((name, value) -> out.put(name, String.valueOf(value)));
        }
        return out;
    }

    public String getUniqueID() {
        return uniqueID;
    }

    public long getMinecraftStartTimeMillis() {
        return minecraftStartTimeMilis;
    }

    /** Client facts, in a class of their own so that a dedicated server never loads the client's classes. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Client {
        static void addTo(PlayerUsageSnooper snooper) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.getWindow() == null) return;
            snooper.addClientStat("fps", mc.getFps());
            snooper.addClientStat("vsync_enabled", mc.options.enableVsync().get());
            snooper.addClientStat("display_frequency", mc.getWindow().getRefreshRate());
            snooper.addClientStat("display_type", mc.getWindow().isFullscreen() ? "fullscreen" : "windowed");
            snooper.addStatToSnooper("client_brand", net.minecraft.client.ClientBrandRetriever.getClientModName());
            snooper.addStatToSnooper("launched_version", mc.getLaunchedVersion());
            // the GL strings can only be read on the render thread
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
                snooper.addStatToSnooper("opengl_version", com.mojang.blaze3d.platform.GlUtil.getOpenGLVersion());
                snooper.addStatToSnooper("opengl_vendor", com.mojang.blaze3d.platform.GlUtil.getVendor());
                snooper.addStatToSnooper("gl_max_texture_size", com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize());
            }
        }
    }
}
