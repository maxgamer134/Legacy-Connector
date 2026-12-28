package legacyconnector.v1_20_1.net.minecraftforge.versions.mcp;

/** Forge 1.20.1's MCP version holder; answers with the running Minecraft's version. */
public final class MCPVersion {
    private MCPVersion() {
    }

    public static String getMCVersion() {
        try {
            return net.minecraft.SharedConstants.getCurrentVersion().getName();
        } catch (IllegalStateException notYet) {
            // asked during early loading (a mixin plugin or a static initializer run by the mixin audit), before Minecraft detected its version
            try {
                return net.neoforged.fml.loading.FMLLoader.getCurrent().getVersionInfo().mcVersion();
            } catch (Throwable t) {
                return "1.21.1";
            }
        }
    }

    public static String getMCPVersion() {
        return getMCVersion();
    }

    public static String getMCPandMCVersion() {
        return getMCVersion();
    }
}
