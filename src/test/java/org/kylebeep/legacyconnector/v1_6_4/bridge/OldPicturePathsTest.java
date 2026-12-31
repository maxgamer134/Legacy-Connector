package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.ComposedSheetsForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;

/**
 * The pictures of the 1.4.7 client by their paths there, each with the 1.6.4 / 1.7.10 name of the same picture (compared pixel for pixel);
 * {@code item/chests/trap_large} is 1.5's, named by the chest renderer where 1.6.4's names the trapped double.
 * A mob's eyes, the End's two skies or a leather cap asked for by the old path drew the missing texture.
 */
class OldPicturePathsTest {
    @org.junit.jupiter.api.BeforeAll
    static void gameFolder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static final String PICTURES = """
            armor/chain_1 models/armor/chainmail_layer_1
            armor/chain_2 models/armor/chainmail_layer_2
            armor/cloth_1 models/armor/leather_layer_1
            armor/cloth_1_b models/armor/leather_layer_1_overlay
            armor/cloth_2 models/armor/leather_layer_2
            armor/cloth_2_b models/armor/leather_layer_2_overlay
            armor/diamond_1 models/armor/diamond_layer_1
            armor/iron_2 models/armor/iron_layer_2
            armor/power entity/creeper/creeper_armor
            armor/witherarmor entity/wither/wither_armor
            environment/clouds environment/clouds
            environment/rain environment/rain
            environment/snow environment/snow
            font/alternate font/ascii_sga
            gui/allitems gui/container/creative_inventory/tabs
            gui/creative_inv/list_items gui/container/creative_inventory/tab_items
            gui/creative_inv/search gui/container/creative_inventory/tab_item_search
            gui/creative_inv/survival_inv gui/container/creative_inventory/tab_inventory
            gui/demo_bg gui/demo_background
            gui/slot gui/container/stats_icons
            gui/trading gui/container/villager
            gui/unknown_pack misc/unknown_pack
            item/boat entity/boat
            item/chests/trap_large entity/chest/trapped_double
            item/largexmaschest entity/chest/christmas_double
            item/xmaschest entity/chest/christmas
            misc/beam entity/beacon_beam
            misc/explosion entity/explosion
            misc/foliagecolor colormap/foliage
            misc/footprint particle/footprint
            misc/glint misc/enchanted_item_glint
            misc/grasscolor colormap/grass
            misc/mapicons map/map_icons
            misc/particlefield entity/end_portal
            misc/pumpkinblur misc/pumpkinblur
            misc/tunnel environment/end_sky
            misc/vignette misc/vignette
            misc/water misc/underwater
            mob/enderdragon/beam entity/endercrystal/endercrystal_beam
            mob/enderdragon/crystal entity/endercrystal/endercrystal
            mob/enderdragon/ender entity/enderdragon/dragon
            mob/enderdragon/ender_eyes entity/enderdragon/dragon_eyes
            mob/enderdragon/shuffle entity/enderdragon/dragon_exploding
            mob/enderman_eyes entity/enderman/enderman_eyes
            mob/silverfish entity/silverfish
            mob/spider_eyes entity/spider_eyes
            mob/villager/butcher entity/villager/butcher
            mob/villager/farmer entity/villager/farmer
            mob/villager/librarian entity/villager/librarian
            mob/villager/priest entity/villager/priest
            mob/villager/smith entity/villager/smith
            mob/villager/witch entity/witch
            mob/wolf_collar entity/wolf/wolf_collar
            mob/zombie_villager entity/zombie/zombie_villager
            terrain/moon_phases environment/moon_phases
            terrain/sun environment/sun
            title/bg/panorama0 gui/title/background/panorama_0
            title/bg/panorama5 gui/title/background/panorama_5
            """;

    @Test
    void theOldPathNamesTheSamePicture() {
        List<String> wrong = new ArrayList<>();
        for (String line : PICTURES.strip().split("\n")) {
            String[] pair = line.strip().split(" ");
            String named = Textures152.location("/" + pair[0] + ".png").getResourcePath();
            if (!named.equals("textures/" + pair[1] + ".png")) wrong.add(pair[0] + " -> " + named);
        }
        assertEquals(List.of(), wrong);
    }

    /** And what 1.21.1 draws for that name is there: the game's own file or one the layer composes. */
    @Test
    void thePictureIsThereToday() {
        List<String> missing = new ArrayList<>();
        for (String line : PICTURES.strip().split("\n")) {
            String old = line.strip().split(" ")[0];
            var named = Textures152.location("/" + old + ".png");
            var now = TextureLocations.modern(named.getResourceDomain(), named.getResourcePath());
            if (net.minecraft.client.Minecraft.class.getResource("/assets/" + now.getNamespace() + "/" + now.getPath()) == null
                    && !ComposedSheetsForTests.composes(now.getPath())) missing.add(old + " -> " + now);
        }
        assertEquals(List.of(), missing);
    }
}
