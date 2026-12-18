package legacyconnector.v1_7_10.net.minecraftforge.client;

import legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_7_10.net.minecraft.util.Util;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper;
import org.kylepitcock.legacyconnector.core.LegacyEnums;

/**
 * Forge 1.7.10's {@code EnumHelperClient}: new game types, options and operating systems. Only shim types are referenced, so the class
 * loads on a dedicated server too. Like Forge's, it extends {@code EnumHelper}, so mods reach its statics through this class.
 */
public class EnumHelperClient extends EnumHelper {
    /** Forge's table of the client enums' constructor parameters (its own spelling). */
    @SuppressWarnings("rawtypes")
    private static Class[][] clentTypes = {
            {WorldSettings.GameType.class, int.class, String.class},
            {GameSettings.Options.class, String.class, boolean.class, boolean.class},
            {Util.EnumOS.class}
    };

    protected EnumHelperClient() {}

    public static WorldSettings.GameType addGameType(String name, int id, String displayName) {
        return addEnum(WorldSettings.GameType.class, name, id, displayName);
    }

    /** {@code langName} is the option's translation key; a slider is a float option, a toggle a boolean one. */
    public static GameSettings.Options addOptions(String name, String langName, boolean isSlider, boolean isToggle) {
        return addEnum(GameSettings.Options.class, name, langName, isSlider, isToggle);
    }

    public static Util.EnumOS addOS2(String name) {
        return addEnum(Util.EnumOS.class, name);
    }

    /** Client enums use Forge's table; any other enum gets its constructor inferred from the values (Forge returned null). */
    public static <T extends Enum<?>> T addEnum(Class<T> enumType, String enumName, Object... paramValues) {
        for (Class<?>[] row : clentTypes) {
            if (row[0] == enumType) return LegacyEnums.add(clentTypes, enumType, enumName, paramValues);
        }
        return EnumHelper.addEnum(enumType, enumName, paramValues);
    }
}
