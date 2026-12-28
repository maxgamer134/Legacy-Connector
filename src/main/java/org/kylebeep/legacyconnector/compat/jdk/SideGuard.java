package org.kylebeep.legacyconnector.compat.jdk;

/** Side checks the loader puts into legacy code (see the loader's ClientOnlyMethodGuard). */
public final class SideGuard {
    private static final boolean DEDICATED = net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER;

    private SideGuard() {}

    /** Thrown where legacy code asks for the client on a dedicated server; the method it is in catches it and returns. */
    public static final class ServerSkip extends RuntimeException {
        static final ServerSkip INSTANCE = new ServerSkip();

        private ServerSkip() {
            super("client asked for on a dedicated server", null, false, false);
        }
    }

    /** Inserted before Minecraft.getMinecraft() / FMLClientHandler.instance() in legacy void methods. */
    public static void clientOnly() {
        if (DEDICATED) throw ServerSkip.INSTANCE;
    }

    /** True on a dedicated server, where client classes cannot load. */
    public static boolean dedicatedServer() {
        return DEDICATED;
    }
}
