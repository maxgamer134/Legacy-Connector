package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Every vanilla block answers the material the original made it with. The lists were read from the constructors and {@code Block.registerBlocks} of 1.7.10 and
 * 1.12.2, not from the layer's own tables. Mods compare materials by identity, so the shared constant is asked for.
 */
class OldMaterialsTest {
    private static final String MADE_1710 = """
            air air
            anvil anvil
            cactus cactus
            cake cake
            carpet carpet
            circuits activator_rail detector_rail flower_pot golden_rail ladder lever powered_comparator powered_repeater rail redstone_torch redstone_wire skull
            = stone_button torch tripwire tripwire_hook unlit_redstone_torch unpowered_comparator unpowered_repeater wooden_button
            clay clay monster_egg
            cloth bed wool
            craftedSnow snow
            dragonEgg dragon_egg
            fire fire
            glass beacon glass glass_pane glowstone stained_glass stained_glass_pane
            gourd lit_pumpkin melon_block pumpkin
            grass grass hay_block mycelium
            ground dirt farmland
            ice ice
            iron brewing_stand cauldron command_block diamond_block emerald_block gold_block heavy_weighted_pressure_plate hopper iron_bars iron_block iron_door
            = lapis_block light_weighted_pressure_plate redstone_block
            lava flowing_lava lava
            leaves leaves leaves2
            packedIce packed_ice
            piston piston piston_extension piston_head sticky_piston
            plants brown_mushroom carrots cocoa double_plant melon_stem nether_wart potatoes pumpkin_stem red_flower red_mushroom reeds sapling waterlily wheat
            = yellow_flower
            portal end_portal portal
            redstoneLight lit_redstone_lamp redstone_lamp
            rock bedrock brick_block brick_stairs coal_block coal_ore cobblestone cobblestone_wall diamond_ore dispenser double_stone_slab dropper emerald_ore
            = enchanting_table end_portal_frame end_stone ender_chest furnace gold_ore hardened_clay iron_ore lapis_ore lit_furnace lit_redstone_ore mob_spawner
            = mossy_cobblestone nether_brick nether_brick_fence nether_brick_stairs netherrack obsidian quartz_block quartz_ore quartz_stairs redstone_ore sandstone
            = sandstone_stairs stained_hardened_clay stone stone_brick_stairs stone_pressure_plate stone_slab stone_stairs stonebrick
            sand gravel sand soul_sand
            snow snow_layer
            sponge sponge
            tnt tnt
            vine deadbush tallgrass vine
            water flowing_water water
            web web
            wood acacia_stairs birch_stairs bookshelf brown_mushroom_block chest crafting_table dark_oak_stairs daylight_detector double_wooden_slab fence fence_gate
            = jukebox jungle_stairs log log2 noteblock oak_stairs planks red_mushroom_block spruce_stairs standing_sign trapdoor trapped_chest wall_sign wooden_door
            = wooden_pressure_plate wooden_slab
            """;
    private static final String MADE_1122 = """
            AIR air
            ANVIL anvil
            BARRIER barrier
            CACTUS cactus
            CAKE cake
            CARPET carpet
            CIRCUITS activator_rail detector_rail end_rod flower_pot golden_rail ladder lever powered_comparator powered_repeater rail redstone_torch redstone_wire skull
            = stone_button torch tripwire tripwire_hook unlit_redstone_torch unpowered_comparator unpowered_repeater wooden_button
            CLAY clay monster_egg slime
            CLOTH bed wool
            CRAFTED_SNOW snow
            DRAGON_EGG dragon_egg
            FIRE fire
            GLASS beacon glass glass_pane glowstone sea_lantern stained_glass stained_glass_pane
            GOURD lit_pumpkin melon_block pumpkin
            GRASS grass hay_block mycelium nether_wart_block
            GROUND dirt farmland grass_path
            ICE frosted_ice ice
            IRON brewing_stand cauldron chain_command_block command_block diamond_block emerald_block gold_block heavy_weighted_pressure_plate hopper iron_bars
            = iron_block iron_door iron_trapdoor lapis_block light_weighted_pressure_plate redstone_block repeating_command_block structure_block
            LAVA flowing_lava lava
            LEAVES leaves leaves2
            PACKED_ICE packed_ice
            PISTON piston piston_extension piston_head sticky_piston
            PLANTS beetroots brown_mushroom carrots chorus_flower chorus_plant cocoa melon_stem nether_wart potatoes pumpkin_stem red_flower red_mushroom reeds sapling
            = waterlily wheat yellow_flower
            PORTAL end_gateway end_portal portal
            REDSTONE_LIGHT lit_redstone_lamp redstone_lamp
            ROCK bedrock black_glazed_terracotta black_shulker_box blue_glazed_terracotta blue_shulker_box bone_block brick_block brick_stairs brown_glazed_terracotta
            = brown_shulker_box coal_block coal_ore cobblestone cobblestone_wall concrete cyan_glazed_terracotta cyan_shulker_box diamond_ore dispenser
            = double_stone_slab double_stone_slab2 dropper emerald_ore enchanting_table end_bricks end_portal_frame end_stone ender_chest furnace gold_ore
            = gray_glazed_terracotta gray_shulker_box green_glazed_terracotta green_shulker_box hardened_clay iron_ore lapis_ore light_blue_glazed_terracotta
            = light_blue_shulker_box lime_glazed_terracotta lime_shulker_box lit_furnace lit_redstone_ore magenta_glazed_terracotta magenta_shulker_box magma
            = mob_spawner mossy_cobblestone nether_brick nether_brick_fence nether_brick_stairs netherrack observer obsidian orange_glazed_terracotta
            = orange_shulker_box pink_glazed_terracotta pink_shulker_box prismarine purple_glazed_terracotta purple_shulker_box purpur_block purpur_double_slab
            = purpur_pillar purpur_slab purpur_stairs quartz_block quartz_ore quartz_stairs red_glazed_terracotta red_nether_brick red_sandstone
            = red_sandstone_stairs red_shulker_box redstone_ore sandstone sandstone_stairs silver_glazed_terracotta silver_shulker_box stained_hardened_clay stone
            = stone_brick_stairs stone_pressure_plate stone_slab stone_slab2 stone_stairs stonebrick white_glazed_terracotta white_shulker_box
            = yellow_glazed_terracotta yellow_shulker_box
            SAND concrete_powder gravel sand soul_sand
            SNOW snow_layer
            SPONGE sponge
            STRUCTURE_VOID structure_void
            TNT tnt
            VINE deadbush double_plant tallgrass vine
            WATER flowing_water water
            WEB web
            WOOD acacia_door acacia_fence acacia_fence_gate acacia_stairs birch_door birch_fence birch_fence_gate birch_stairs bookshelf brown_mushroom_block chest
            = crafting_table dark_oak_door dark_oak_fence dark_oak_fence_gate dark_oak_stairs daylight_detector daylight_detector_inverted double_wooden_slab fence
            = fence_gate jukebox jungle_door jungle_fence jungle_fence_gate jungle_stairs log log2 noteblock oak_stairs planks red_mushroom_block spruce_door
            = spruce_fence spruce_fence_gate spruce_stairs standing_banner standing_sign trapdoor trapped_chest wall_banner wall_sign wooden_door
            = wooden_pressure_plate wooden_slab
            """;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Block to material; a line that begins with = goes on with the material above it. */
    private static Map<String, String> made(String list) {
        var out = new TreeMap<String, String>();
        String material = null;
        for (String line : list.strip().split("\\R")) {
            String[] words = line.strip().split(" ");
            if (!words[0].equals("=")) material = words[0];
            for (int i = 1; i < words.length; i++) out.put(words[i], material);
        }
        return out;
    }

    private static String nameOf(Class<?> materials, Object material) throws IllegalAccessException {
        for (var f : materials.getFields()) if (f.getType() == materials && f.get(null) == material) return f.getName();
        return "another: " + material;
    }

    @Test
    void of1710() throws Exception {
        var made = made(MADE_1710);
        assertEquals(171, made.size());
        var now = new TreeMap<String, String>();
        for (String name : made.keySet()) {
            var block = legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromName(name);
            now.put(name, block == null ? "no block" : nameOf(legacyconnector.v1_7_10.net.minecraft.block.material.Material.class, block.getMaterial()));
        }
        assertEquals("", differences(made, now));
    }

    /** For each metadata: 1.12.2 asks the state. */
    @Test
    void of1122() throws Exception {
        var made = made(MADE_1122);
        assertEquals(254, made.size());
        var now = new TreeMap<String, String>();
        for (String name : made.keySet()) {
            var block = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(name);
            var all = new java.util.TreeSet<String>();
            if (block == null) all.add("no block");
            else for (int meta = 0; meta < 16; meta++) {
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state;
                try {
                    state = block.getStateFromMeta(meta);
                } catch (RuntimeException e) {
                    continue; // a metadata the block has no state for
                }
                all.add(nameOf(legacyconnector.v1_12_2.net.minecraft.block.material.Material.class, block.getMaterial(state)));
            }
            now.put(name, String.join(" ", all));
        }
        assertEquals("", differences(made, now));
    }

    private static String differences(Map<String, String> made, Map<String, String> now) {
        var out = new StringBuilder();
        made.forEach((name, material) -> {
            if (!material.equals(now.get(name))) out.append(name).append(": ").append(material).append(", now ").append(now.get(name)).append("\n");
        });
        return out.toString();
    }
}
