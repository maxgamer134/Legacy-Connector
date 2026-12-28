package legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher;

/** Which side the game runs on. */
public class FMLLaunchHandler {
    public static Side side() {
        return net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() ? Side.CLIENT : Side.SERVER;
    }

    /** False as in a player's game ({@code Launch.blackboard} says the same): true is a mod developer's workspace. */
    public static boolean isDeobfuscatedEnvironment() {
        return false;
    }
}
