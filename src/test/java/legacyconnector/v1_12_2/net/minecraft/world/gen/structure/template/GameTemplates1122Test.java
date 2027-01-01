package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Every template of 1.12.2's own jar, asked for by its old name, has the original's size and the original's blocks in the original's order. The resource
 * holds what the original classes read: size, a hash over the list (place, block, metadata) and how often each block occurs. Left out on both sides: a structure
 * block's mode and a flower pot's number (both stand in the tile entity too), and whether a leaf that never decays is also marked for a check.
 */
class GameTemplates1122Test {
    /** Blocks today's files have otherwise: template and place, and what stood there. */
    private static final Map<String, String> OTHERWISE = new HashMap<>();

    static {
        for (String at : List.of("2 2 6", "4 2 6", "2 2 8", "4 2 10")) OTHERWISE.put("mansion/1x2_a7 " + at, "brown_mushroom:0");
        for (String at : List.of("3 2 6", "2 2 7", "4 2 7", "4 2 8", "2 2 9", "4 2 9", "2 2 10")) OTHERWISE.put("mansion/1x2_a7 " + at, "red_mushroom:0");
        for (String at : List.of("4 2 8", "5 2 12")) OTHERWISE.put("mansion/1x2_a2 " + at, "wheat:1");
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void everyOldNameGivesTheOldTemplate(@TempDir Path world) throws Exception {
        var manager = new TemplateManager(world.toString(), null);
        List<String> wrong = new ArrayList<>();
        int same = 0, lines = 0;
        for (String line : new String(getClass().getResourceAsStream("/legacyconnector/game-templates/1.12.2.txt").readAllBytes(), StandardCharsets.UTF_8).split("\r?\n")) {
            String[] told = line.split(" ");
            lines++;
            Template template = manager.get(null, new ResourceLocation(told[0]));
            if (told[0].equals("endcity/third_floor_b")) {
                if (template != null) wrong.add(told[0] + " is there after all");
                continue;
            }
            if (template == null) {
                wrong.add(told[0] + " is not found");
                continue;
            }
            String ours = read(told[0], template);
            if (told[0].equals("endcity/tower_base")) {
                // today's file leaves the air around the stairs out, the old one had it: everything else is there
                assertEquals(withoutAir(line), withoutAir(told[0] + " " + ours));
                same++;
            } else if ((told[0] + " " + ours).equals(line)) {
                same++;
            } else {
                Map<String, Integer> counts = counts(line);
                counts(ours).forEach((block, n) -> counts.merge(block, -n, Integer::sum));
                counts.values().removeIf(n -> n == 0);
                wrong.add(told[0] + " " + told[1] + " old minus ours " + counts);
            }
        }
        System.out.println("TEMPLATES " + lines + " same " + same + " wrong " + wrong.size());
        wrong.forEach(w -> System.out.println("TEMPLATES " + w));
        assertEquals(List.of(), wrong);
        assertEquals(113, lines);
        assertEquals(112, same);
    }

    @Test
    void anotherNamespaceAndOtherNamesAreNotTheGames(@TempDir Path world) {
        var manager = new TemplateManager(world.toString(), null);
        assertFalse(manager.readTemplate(new ResourceLocation("lc_test", "fossils/fossil_spine_01")));
        assertFalse(manager.readTemplate(new ResourceLocation("fossils/fossil_spine_05")));
        assertFalse(manager.readTemplate(new ResourceLocation("mansion/../igloo/top")));
        assertTrue(manager.readTemplate(new ResourceLocation("fossils/fossil_spine_01")));
    }

    @Test
    void theIgloosMarkerIsRead(@TempDir Path world) {
        Template igloo = new TemplateManager(world.toString(), null).get(null, new ResourceLocation("igloo/igloo_bottom"));
        assertEquals(List.of("chest"), new ArrayList<>(igloo.getDataBlocks(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN, new PlacementSettings()).values()));
    }

    private static String read(String name, Template template) throws Exception {
        var list = new StringBuilder();
        Map<String, Integer> counts = new TreeMap<>();
        for (var info : template.mcc$blocks()) {
            var at = info.pos.getX() + " " + info.pos.getY() + " " + info.pos.getZ();
            Block block = info.blockState.getBlock();
            String what = OTHERWISE.get(name + " " + at);
            if (what == null) what = then(info.mcc$modern, Block.REGISTRY.getNameForObject(block).getPath() + ":" + block.getMetaFromState(info.blockState));
            counts.merge(what, 1, Integer::sum);
            list.append(at).append(' ').append(what).append('\n');
        }
        var size = template.getSize();
        var out = new StringBuilder(size.getX() + "x" + size.getY() + "x" + size.getZ() + " "
                + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(list.toString().getBytes(StandardCharsets.UTF_8)), 0, 8));
        counts.forEach((block, n) -> out.append(' ').append(block).append('=').append(n));
        return out.toString();
    }

    /** The old block and metadata of what is a block of its own today, or has lost its direction. */
    private static String then(BlockState today, String read) {
        if (today.is(Blocks.STRUCTURE_BLOCK)) return "structure_block:0";
        if (today.getBlock() instanceof FlowerPotBlock) return "flower_pot:0";
        if (today.getBlock() instanceof WallBannerBlock) return "wall_banner:" + today.getValue(WallBannerBlock.FACING).get3DDataValue();
        if (today.is(Blocks.PUMPKIN)) return "pumpkin:2";
        if (today.is(Blocks.ATTACHED_PUMPKIN_STEM)) return "pumpkin_stem:7";
        if (today.is(Blocks.ATTACHED_MELON_STEM)) return "melon_stem:7";
        return read;
    }

    private static Map<String, Integer> counts(String line) {
        Map<String, Integer> out = new TreeMap<>();
        for (String word : line.split(" ")) if (word.contains("=")) out.put(word.substring(0, word.indexOf('=')), Integer.parseInt(word.substring(word.indexOf('=') + 1)));
        return out;
    }

    /** Name, size and block counts without the hash and the air. */
    private static String withoutAir(String line) {
        String[] words = line.split(" ");
        Map<String, Integer> counts = counts(line);
        counts.remove("air:0");
        return words[0] + " " + words[1] + " " + counts;
    }
}
