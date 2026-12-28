package legacyconnector.v1_20_1.net.minecraftforge.fml.loading.targets;

import net.neoforged.api.distmarker.Dist;

/** Forge 1.20.1's launch target object ({@code FMLLoader.getLaunchHandler()}); FancyModLoader 11 has none. Answers what a release game's did. */
public class CommonLaunchHandler {
    public static final CommonLaunchHandler INSTANCE = new CommonLaunchHandler();

    protected CommonLaunchHandler() {}

    public Dist getDist() {
        return net.neoforged.fml.loading.FMLLoader.getCurrent().getDist();
    }

    public boolean isProduction() {
        return true;
    }

    public boolean isData() {
        return false;
    }
}
