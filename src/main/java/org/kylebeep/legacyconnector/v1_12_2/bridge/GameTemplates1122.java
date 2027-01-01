package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;

/**
 * The structure templates 1.9 to 1.12.2 shipped (fossils, igloo, End city, woodland mansion) under the names they had: a mod asks the template manager
 * for {@code fossils/fossil_spine_01}, which is {@code fossil/spine_1} today. One of the 113 is gone, {@code endcity/third_floor_b}, which 1.12.2 itself
 * never built.
 */
public final class GameTemplates1122 {
    private static final Pattern FOSSIL = Pattern.compile("fossils/fossil_(spine|skull)_0([1-4])(_coal)?");
    /** What was renamed by more than its folder. */
    private static final Map<String, String> RENAMED = Map.of(
            "igloo/igloo_top", "igloo/top",
            "igloo/igloo_middle", "igloo/middle",
            "igloo/igloo_bottom", "igloo/bottom",
            "endcity/second_floor", "end_city/second_floor_1",
            "endcity/third_floor", "end_city/third_floor_1",
            "endcity/third_floor_c", "end_city/third_floor_2",
            "mansion/carpet_south", "woodland_mansion/carpet_south_1",
            "mansion/carpet_west", "woodland_mansion/carpet_west_1",
            "mansion/indoors_door", "woodland_mansion/indoors_door_1",
            "mansion/indoors_wall", "woodland_mansion/indoors_wall_1");

    private GameTemplates1122() {}

    /** Today's name of the game's template {@code old}, or null when it cannot be one. */
    public static String today(String old) {
        String renamed = RENAMED.get(old);
        if (renamed != null) return renamed;
        var fossil = FOSSIL.matcher(old);
        if (fossil.matches()) return "fossil/" + fossil.group(1) + "_" + fossil.group(2) + (fossil.group(3) == null ? "" : fossil.group(3));
        if (old.startsWith("endcity/")) return "end_city/" + old.substring("endcity/".length());
        if (old.startsWith("mansion/")) return "woodland_mansion/" + old.substring("mansion/".length());
        return null;
    }

    /** The game's own file for an old name, or null when the game has none. */
    public static InputStream open(String old) throws IOException {
        String name = today(old);
        var id = name == null ? null : ResourceLocation.tryBuild("minecraft", "structure/" + name + ".nbt");
        var file = id == null ? null : ServerPacksSource.createVanillaPackSource().getResource(PackType.SERVER_DATA, id);
        return file == null ? null : file.get();
    }

    /** Whether the old file listed air among the full blocks (the older files) or among those placed last (the mansion's). */
    public static boolean airFirst(String old) {
        return !old.startsWith("mansion/");
    }
}
