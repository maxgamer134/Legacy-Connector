package legacyconnector.v1_12_2.net.minecraftforge.client;

/** Forge's client enum extensions: new music situations for a mod's own {@code MusicTicker}. */
public class EnumHelperClient extends legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper {
    /** A new game mode constant (id, name, short name); the modern game keeps its own modes, so it is the mod's own value. */
    public static legacyconnector.v1_12_2.net.minecraft.world.GameType addGameType(String name, int id, String displayName, String shortName) {
        return org.kylepitcock.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.world.GameType.class, name,
                new Class<?>[] {int.class, String.class, String.class}, new Object[] {id, displayName, shortName});
    }

    /** A new option row (a mod's own settings screen reads and writes it through its own option handling). */
    public static legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.Options addOptions(String name, String langName, boolean isSlider,
            boolean isToggle) {
        return org.kylepitcock.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.Options.class, name,
                new Class<?>[] {String.class, boolean.class, boolean.class}, new Object[] {langName, isSlider, isToggle});
    }

    /** A new slider option with its range and step. */
    public static legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.Options addOptions(String name, String langName, boolean isSlider,
            boolean isToggle, float valMin, float valMax, float valStep) {
        return org.kylepitcock.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.Options.class, name,
                new Class<?>[] {String.class, boolean.class, boolean.class, float.class, float.class, float.class},
                new Object[] {langName, isSlider, isToggle, valMin, valMax, valStep});
    }

    /** A new operating system constant ({@code Util.getOSType()} still reports the one the game runs on). */
    public static legacyconnector.v1_12_2.net.minecraft.util.Util.EnumOS addOS2(String name) {
        return org.kylepitcock.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.util.Util.EnumOS.class, name, new Class<?>[0],
                new Object[0]);
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType addMusicType(String name,
            legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, int minDelay, int maxDelay) {
        return new legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType(name, sound, minDelay, maxDelay);
    }
}
