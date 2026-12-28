package legacyconnector.v1_12_2.mezz.jei;

/** JEI 4's (1.12.2) mod class: plugins with their own recipe transfer handler send JEI's transfer packet through its proxy. */
public class JustEnoughItems {
    /** The client's proxy is JEI's client class: plugins cast it to read the starter from it. */
    private static final legacyconnector.v1_12_2.mezz.jei.startup.ProxyCommon PROXY = net.neoforged.fml.loading.FMLEnvironment.getDist() != null && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()
            ? new legacyconnector.v1_12_2.mezz.jei.startup.ProxyCommonClient() : new legacyconnector.v1_12_2.mezz.jei.startup.ProxyCommon();

    public static legacyconnector.v1_12_2.mezz.jei.startup.ProxyCommon getProxy() {
        return PROXY;
    }
}
