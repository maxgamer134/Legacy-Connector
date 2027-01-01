package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What mods kept in stacks, players and creatures of a world made by Forge 1.16.5 or 1.20.1, with the layer's mixins in the game's classes and without. */
class OriginalForgeItemsMixinTest {
    private static final String FIXES = "net.minecraft.util.datafix.fixes.", TANKS = "net.neoforged.neoforge.fluids.capability.templates.";
    private static final String[][] MIXINS = {
        {"OldForgeStackCapsMixin", FIXES + "ItemStackComponentizationFix$ItemStackData"},
        {"OldEffectModifiersMixin", FIXES + "AttributeModifierIdFix"},
        {"AttributeInstanceOldIdsMixin", "net.minecraft.world.entity.ai.attributes.AttributeInstance"},
        {"FluidHandlerItemTag1201Mixin", TANKS + "FluidHandlerItemStack"},
        {"FluidHandlerItemTagSimple1201Mixin", TANKS + "FluidHandlerItemStackSimple"},
        {"NbtUtilsSavedStatesMixin", "net.minecraft.nbt.NbtUtils"},
        {"ItemStackOldEntriesMixin", "net.minecraft.world.item.ItemStack"},
        {"FluidStackOldEntriesMixin", "net.neoforged.neoforge.fluids.FluidStack"},
        {"FluidTankOldTagMixin", TANKS + "FluidTank"},
    };

    /** Both versions' lines, in the order the run prints them. */
    private static List<String> lines(List<String> versioned, List<String> once) {
        List<String> out = new ArrayList<>();
        for (int from : new int[] {2586, 3465}) for (String l : versioned) out.add(l.replaceFirst(":", " " + from + ":"));
        out.addAll(once);
        return out;
    }

    @Test
    void theOldDataIsThereOnceAndStaysAsTheModLeavesIt(@TempDir Path dir) throws Exception {
        Path root = dir.resolve("game");
        for (String[] m : MIXINS) {
            Path own = Files.createDirectory(dir.resolve(m[0])), target = root.resolve(m[1].replace('.', '/') + ".class");
            PutBackHooks1165MixinTest.applied(own, m[0], m[1]);
            Files.createDirectories(target.getParent());
            Files.copy(own.resolve("out.class"), target);
        }
        List<String> expected = new ArrayList<>(List.of("no mod of these versions: caps 0"));
        expected.addAll(lines(List.of(
                "stack: own 1 left over false read 7 nested 3 with 2 again 7 changed 5 emptied 0 true",
                "player: slot 3 7 box 7 ender chest 7",
                "entity: held 7 mob 4",
                "fluid: read water 750 mark true drained water 250 left water 500 tag minecraft:water 500 again water 500 emptied none tag - filled lava 300 tag minecraft:lava 300 component false own 1",
                "modifier: old 24/1 found true has true removed 20/0 added 26/1 removed 20/0",
                "effects: mod 16/1 ended 20/0 game 16/1 ended 20/0",
                "item modifier: same true 2.0"), List.of(
                "real staff: holds steaming_focus tag true again steaming_focus tag true taken out - again -",
                "real wand: holds recall_focus name true again recall_focus name true",
                "real mob: 300.0/2 found 14.0 266.0 again 300.0/2 one removed 286.0/1 again 286.0/1",
                "real effect: 9.5/2 again 9.5/2 ended 6.5/1 again 6.5/1",
                "tag of an earlier build: component 9 changed by a mod 4",
                "chunk: chunk 6 chest 8 in it 7",
                "empty data: caps false",
                "nested in a mod's data: read 7 written 5 again 5",
                "tag written again: read 0 another item false false",
                "fluid of an earlier build: tag minecraft:lava 200 read lava 200 component false emptied none saved as empty none tag -",
                "full or empty: read water 750 drained water 750 tag - container bucket",
                "another mod's handler: read none filled lava 300 tag minecraft:water 750",
                "modifier doubled by an earlier build: 26/1",
                "modifier added unasked: 26/1 27/1",
                "modifier of worn equipment: 24/1 found true taken off 20/0",
                "block state: minecraft:water_cauldron 3 minecraft:cauldron",
                "item handler: 5 own 7, 2 counter 7, 0 again 5 own 7, 2 counter 7, 0",
                "original chests 1.16.5: box 23:5,2 can water 750 in the shulker box 23:5,2 again 23:5,2 water 750",
                "original chests 1.20.1: box 23:5,2 can water 750 in the shulker box 23:5,2 again 23:5,2 water 750",
                "readers: stack 5/7 container 5/7 simple 5/7 again 5/7 today's 3/0 older 1/0 unknown none empty none",
                "fluid readers: stack 750 tank 750 nested 750 today's 300 none 0",
                "offers: 3/0 for 5/7 second false",
                "round trips: 81 right",
                "changed by a mod: right",
                "not 1.12.2's: today's own 64/7, 1.20.1's own 64/7, 1.7.10's own 64/7, the original's own SHORT",
                "name taken out of 1.7.10's tag: in the tag true, read 64/7 true true, read 64/7 false true",
                "a present mod's own number: 1/0 and 2/0, in the layer's 5/7",
                "unmarked 1.12.2 entries: 1/0 hosted 5/7 again 5/7 worn 12 today's 3/0",
                "plain stacks: 207 right")));
        assertEquals(String.join("\n", expected), run(dir, root));
    }

    /** The control: the same data in the game's own classes. What the layer's helpers do without a mixin is the same in both. */
    @Test
    void theGameItselfLosesIt(@TempDir Path dir) throws Exception {
        List<String> expected = new ArrayList<>(List.of("no mod of these versions: caps 0"));
        expected.addAll(lines(List.of(
                "stack: own 1 left over true read 0 nested 0 with -1 again 0 changed 5 emptied 0 true",
                "player: slot 3 0 box 0 ender chest 0",
                "entity: held 0 mob 4",
                "fluid: read none mark false drained none left none tag minecraft:water 750 again none emptied none tag minecraft:water 750 filled lava 300 tag minecraft:lava 300 component false own 1",
                "modifier: old 24/1 found false has false removed 24/1 added 30/2 removed 24/1",
                "effects: mod 16/1 ended 16/1 game 16/1 ended 20/0",
                "item modifier: same true 2.0"), List.of(
                "real staff: holds - tag true again - tag true taken out - again -",
                "real wand: holds - name false again - name false",
                "real mob: 300.0/2 found none none again 300.0/2 one removed 300.0/2 again 300.0/2",
                "real effect: 9.5/2 again 9.5/2 ended 9.5/2 again 9.5/2",
                "tag of an earlier build: component 9 changed by a mod 4",
                "chunk: chunk 6 chest 8 in it 0",
                "empty data: caps false",
                "nested in a mod's data: read 7 written 5 again 5",
                "tag written again: read 0 another item false false",
                "fluid of an earlier build: tag minecraft:lava 200 read none component false emptied none saved as empty none tag -",
                "full or empty: read none drained none tag minecraft:water 750 container stick",
                "another mod's handler: read none filled lava 300 tag minecraft:water 750",
                "modifier doubled by an earlier build: 30/2",
                "modifier added unasked: 30/2 31/2",
                "modifier of worn equipment: 24/1 found false taken off 20/0",
                "block state: minecraft:cauldron - minecraft:cauldron",
                "item handler: 1 own 0, 1 counter 0, 1 again 1 own 0, 1 counter 0, 1",
                "original chests 1.16.5: box - can none in the shulker box - again - none",
                "original chests 1.20.1: box - can none in the shulker box - again - none",
                "readers: stack 1/0 container 1/0 simple 1/0 again 1/0 today's 3/0 older 1/0 unknown none empty 1/0",
                "fluid readers: stack 0 tank 0 nested 0 today's 300 none 0",
                "offers: 3/0 for 5/7 second false",
                "round trips: wrong",
                "changed by a mod: wrong",
                "not 1.12.2's: today's own 64/7, 1.20.1's own 64/7, 1.7.10's own 64/7, the original's own SHORT",
                "name taken out of 1.7.10's tag: in the tag true, read 64/7 true true, read 64/7 false true",
                "a present mod's own number: 1/0 and 2/0, in the layer's 64/7",
                "unmarked 1.12.2 entries: 1/0 hosted 1/0 again 1/0 worn 0 today's 3/0",
                "plain stacks: wrong")));
        assertEquals(String.join("\n", expected), run(dir, Files.createDirectory(dir.resolve("game"))).replaceAll("(?m)^(round trips|changed by a mod|plain stacks): wrong.*$", "$1: wrong"));
    }

    private static String run(Path dir, Path root) throws Exception {
        Path out = dir.resolve("lines.txt"), log = dir.resolve("lines.log"), argFile = dir.resolve("lines.args");
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, OriginalForgeItemsRun.class.getName(),
                out.toString()).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(240, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log));
        String lines = String.join("\n", Files.readAllLines(out));
        if (lines.contains("Exception") || lines.contains("Error")) throw new AssertionError(lines + "\n" + Files.readString(log));
        return lines;
    }
}
