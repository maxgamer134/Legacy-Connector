package org.kylebeep.legacyconnector.compat.multipart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;

class MultipartSaves1122Test {
    /** The fields of {@code Blocks} that had our metadata property in 0.6.3 and have a class of their own since (from that release's source). */
    private static final String SINCE_063 = "ACACIA_FENCE ACACIA_FENCE_GATE AIR ANVIL BARRIER BEDROCK BIRCH_FENCE BIRCH_FENCE_GATE BLACK_GLAZED_TERRACOTTA BLUE_GLAZED_TERRACOTTA " +
            "BREWING_STAND BROWN_GLAZED_TERRACOTTA CARPET CHAIN_COMMAND_BLOCK CHORUS_FLOWER CHORUS_PLANT COAL_ORE COBBLESTONE_WALL COMMAND_BLOCK " +
            "CRAFTING_TABLE CYAN_GLAZED_TERRACOTTA DARK_OAK_FENCE DARK_OAK_FENCE_GATE DIAMOND_ORE DRAGON_EGG EMERALD_ORE END_GATEWAY GLASS GLASS_PANE " +
            "GOLD_ORE GRAY_GLAZED_TERRACOTTA GREEN_GLAZED_TERRACOTTA HARDENED_CLAY HAY_BLOCK HEAVY_WEIGHTED_PRESSURE_PLATE IRON_BARS IRON_ORE " +
            "JUNGLE_FENCE JUNGLE_FENCE_GATE LADDER LAPIS_ORE LEVER LIGHT_BLUE_GLAZED_TERRACOTTA LIGHT_WEIGHTED_PRESSURE_PLATE LIME_GLAZED_TERRACOTTA " +
            "LIT_REDSTONE_ORE MAGENTA_GLAZED_TERRACOTTA MELON_BLOCK NETHERRACK NETHER_BRICK NETHER_BRICK_FENCE OAK_FENCE OAK_FENCE_GATE " +
            "ORANGE_GLAZED_TERRACOTTA PINK_GLAZED_TERRACOTTA PURPLE_GLAZED_TERRACOTTA PURPUR_PILLAR QUARTZ_ORE REDSTONE_ORE REDSTONE_TORCH " +
            "RED_GLAZED_TERRACOTTA RED_NETHER_BRICK REPEATING_COMMAND_BLOCK SEA_LANTERN SILVER_GLAZED_TERRACOTTA SLIME_BLOCK SNOW SOUL_SAND SPRUCE_FENCE " +
            "SPRUCE_FENCE_GATE STANDING_SIGN STONE_BUTTON STONE_PRESSURE_PLATE STRUCTURE_BLOCK STRUCTURE_VOID TNT TRIPWIRE UNLIT_REDSTONE_TORCH WALL_SIGN " +
            "WEB WHITE_GLAZED_TERRACOTTA WOODEN_BUTTON WOODEN_PRESSURE_PLATE YELLOW_GLAZED_TERRACOTTA";

    /** What Forge Multipart 2.6.1.81 lists of the game's blocks (its DefaultContent): a block by its default state, or the states of metadata 0 to the number. */
    private static final String LISTED = "STONE:6 GRASS DIRT:1 COBBLESTONE PLANKS:5 SAND:1 GRAVEL GOLD_ORE IRON_ORE COAL_ORE SPONGE GLASS LAPIS_ORE LAPIS_BLOCK SANDSTONE:2 WOOL:15 GOLD_BLOCK " +
            "IRON_BLOCK BRICK_BLOCK BOOKSHELF MOSSY_COBBLESTONE OBSIDIAN DIAMOND_ORE DIAMOND_BLOCK REDSTONE_ORE ICE SNOW CLAY NETHERRACK SOUL_SAND GLOWSTONE " +
            "STAINED_GLASS:15 STONEBRICK:3 NETHER_BRICK MYCELIUM END_STONE EMERALD_ORE EMERALD_BLOCK REDSTONE_BLOCK QUARTZ_ORE QUARTZ_BLOCK:2 " +
            "STAINED_HARDENED_CLAY:15 PRISMARINE:2 HARDENED_CLAY COAL_BLOCK PACKED_ICE RED_SANDSTONE:2 PURPUR_BLOCK PURPUR_PILLAR END_BRICKS MAGMA " +
            "NETHER_WART_BLOCK RED_NETHER_BRICK";

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** As the mod writes a state: the bare name, or the properties with each value's toString. */
    private static String key(IBlockState state) {
        var out = new StringBuilder(state.getBlock().getRegistryName().toString());
        if (state.getProperties().isEmpty()) return out.toString();
        char before = '[';
        for (var e : state.getProperties().entrySet()) {
            out.append(before).append(e.getKey().getName()).append('=').append(e.getValue());
            before = ',';
        }
        return out.append(']').toString();
    }

    /** With a mod that lists every state by its metadata. */
    private static Map<String, String> names() {
        return names(name -> true);
    }

    private static Map<String, String> names(java.util.function.Predicate<String> known) {
        var names = new HashMap<String, String>();
        MultipartSaves1122.renames(MultipartSaves1122.vanilla(), MultipartSaves1122Test::key, known, (saved, now) -> assertNull(names.put(saved, now), saved));
        return names;
    }

    private static Block field(String name) throws ReflectiveOperationException {
        return (Block) legacyconnector.v1_12_2.net.minecraft.init.Blocks.class.getField(name).get(null);
    }

    @Test
    void everyBlockThatLostOurPropertyIsReadOnByItsMetadata() throws ReflectiveOperationException {
        var names = names();
        var fields = new java.util.ArrayList<>(List.of(SINCE_063.split(" ")));
        assertEquals(84, fields.size());
        fields.addAll(Vanilla1122.PLAIN);
        for (String field : fields) {
            Block block = field(field);
            for (int meta = 0; meta < 16; meta++) {
                String now = names.get(block.getRegistryName() + "[meta=" + meta + "]");
                assertNotNull(now, field + " " + meta);
                IBlockState state = null;
                try {
                    state = block.getStateFromMeta(meta);
                } catch (RuntimeException e) {
                    // a number the block never had
                }
                assertEquals(key(state == null ? block.getDefaultState() : state), now, field + " " + meta);
                assertFalse(now.contains("[meta="), now);
            }
        }
    }

    @Test
    void aVariantOrADirectionStaysWhatItWas() {
        var names = names();
        assertEquals("minecraft:gold_block", names.get("minecraft:gold_block[meta=0]"));
        assertEquals("minecraft:glass", names.get("minecraft:glass[meta=0]"));
        assertEquals("minecraft:iron_ore", names.get("minecraft:iron_ore[meta=0]"));
        assertEquals("minecraft:purpur_pillar[axis=y]", names.get("minecraft:purpur_pillar[meta=0]"));
        assertEquals("minecraft:purpur_pillar[axis=x]", names.get("minecraft:purpur_pillar[meta=4]"));
        assertEquals("minecraft:hay_block[axis=z]", names.get("minecraft:hay_block[meta=8]"));
        assertEquals("minecraft:carpet[color=red]", names.get("minecraft:carpet[meta=14]"));
        assertEquals("minecraft:cobblestone_wall[east=false,north=false,south=false,up=false,variant=mossy_cobblestone,west=false]", sorted(names.get("minecraft:cobblestone_wall[meta=1]")));
        assertEquals("minecraft:black_glazed_terracotta[facing=west]", names.get("minecraft:black_glazed_terracotta[meta=1]"));
    }

    /** Every material the mod lists by itself is found again under the name 0.6.3 gave it, and no old name of those blocks leads to one the mod does not have. */
    @Test
    void everyMaterialOfTheModsOwnListIsFoundAgain() throws ReflectiveOperationException {
        var since = new java.util.HashSet<>(List.of(SINCE_063.split(" ")));
        since.addAll(Vanilla1122.PLAIN);
        var listed = new HashMap<String, String>(); // the name of 0.6.3, the name now
        var known = new java.util.HashSet<String>();
        for (String entry : LISTED.split(" ")) {
            String[] part = entry.split(":");
            Block block = field(part[0]);
            for (int meta = 0; meta <= (part.length == 1 ? 0 : Integer.parseInt(part[1])); meta++) {
                String now = key(part.length == 1 ? block.getDefaultState() : block.getStateFromMeta(meta));
                known.add(now);
                if (since.contains(part[0])) listed.put(block.getRegistryName() + "[meta=" + meta + "]", now);
            }
        }
        assertTrue(listed.size() > 20, listed.toString());
        var names = names(known::contains);
        listed.forEach((saved, now) -> assertEquals(now, names.get(saved), saved));
    }

    /** Forge Multipart lists the purpur pillar without metadata: the default state, which lies on its side in 1.12.2. */
    @Test
    void aBlockListedWithoutMetadataIsItsDefaultState() throws ReflectiveOperationException {
        var fields = new java.util.ArrayList<>(List.of(SINCE_063.split(" ")));
        fields.addAll(Vanilla1122.PLAIN);
        var listed = new java.util.HashSet<String>();
        for (String field : fields) listed.add(key(field(field).getDefaultState()));
        var names = names(listed::contains);
        for (String field : fields) {
            Block block = field(field);
            String now = names.get(block.getRegistryName() + "[meta=0]");
            // where the mod lists the state of metadata 0 as well, the metadata decides; here it lists the default only
            assertEquals(key(block.getDefaultState()), now, field);
        }
        assertEquals("minecraft:purpur_pillar[axis=x]", names.get("minecraft:purpur_pillar[meta=0]"));
        assertEquals("minecraft:black_glazed_terracotta[facing=north]", names.get("minecraft:black_glazed_terracotta[meta=0]"));
        assertEquals("minecraft:purpur_pillar[axis=z]", names.get("minecraft:purpur_pillar[meta=8]"), "other numbers were never a default");
        assertEquals("minecraft:purpur_pillar[axis=y]", names(name -> false).get("minecraft:purpur_pillar[meta=0]"), "a block the mod does not list at all");
    }

    private static String sorted(String name) {
        int at = name.indexOf('[');
        var parts = name.substring(at + 1, name.length() - 1).split(",");
        java.util.Arrays.sort(parts);
        return name.substring(0, at) + "[" + String.join(",", parts) + "]";
    }

    /** A block that still has the old text keeps it: nothing is renamed to itself. */
    @Test
    void namesThatDidNotChangeAreLeftAlone() {
        names().forEach((saved, now) -> assertNotEquals(saved, now));
    }

    /** Without the mod's registry beside it nothing is thrown into the loading. */
    @Test
    void aModWithoutThatListLoadsOn() {
        assertDoesNotThrow(() -> MultipartSaves1122.afterPostInit(MultipartSaves1122Test.class));
    }
}
