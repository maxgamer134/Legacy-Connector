package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * Every 1.19.2 row that names {@link LinkGaps1192}, {@link Tooltips1192}, {@link PlayerInfo1192}, {@link GuiGaps1192} or {@link EntityData1192} (members a whole-pack audit found missing) names a public static helper with exactly the row's helper
 * descriptor, and the descriptor fits the call: a static call keeps its arguments, an instance call adds the receiver first, a constructor returns an object.
 */
class LinkGaps1192RowsTest {
    /** 1.16 to 1.19.2 had {@code InteractWith.of} with one filter, of the other mob; the row named the form with two, which only 1.19.3 has. */
    @Test
    void meetingAnotherMobTakesOneFilter() throws Exception {
        String head = "(Lnet/minecraft/world/entity/EntityType;ILjava/util/function/Predicate;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;FI)L";
        String[] row = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.19.2/mc-calls.tsv")).stream()
                .filter(l -> l.startsWith("net/minecraft/world/entity/ai/behavior/InteractWith\tof\t" + head)).map(l -> l.split("\t", -1)).findFirst().orElseThrow();
        assertTrue(Arrays.stream(BrainTasks1192.class.getMethods()).anyMatch(m -> m.getName().equals(row[4]) && Type.getMethodDescriptor(m).equals(row[5])), row[5]);
    }

    @Test
    void everyRowHasItsHelper() throws Exception {
        int checked = 0;
        // the 1.19.2 stage's rows and those 1.20.1 holds for both (a row lives in the newest stage whose source still has the shape)
        java.util.List<String> lines = new java.util.ArrayList<>(Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.19.2/mc-calls.tsv")));
        lines.addAll(Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mc-calls.tsv")));
        for (String l : lines) {
            String[] f = l.split("\t", -1);
            if (f.length < 6 || !f[3].endsWith("/LinkGaps1192") && !f[3].endsWith("/Tooltips1192") && !f[3].endsWith("/PlayerInfo1192")
                    && !f[3].endsWith("/GuiGaps1192") && !f[3].endsWith("/EntityData1192")) continue;
            String desc = f[2].replace("@special", "").replace("@default", "").replace("@virtual", "");
            String helperDesc = f[5];
            if (helperDesc.equals("-")) continue;   // a descriptor derived at the call site (some 1.20.1 rows): nothing to compare
            String args = desc.substring(1, desc.indexOf(')'));
            String helperArgs = helperDesc.substring(1, helperDesc.indexOf(')'));
            if (f[1].equals("<init>")) {
                assertEquals(args, helperArgs, l);
                assertTrue(helperDesc.endsWith(";"), "a constructor helper returns the object: " + l);
            } else {
                assertTrue(helperArgs.equals(args) || helperArgs.endsWith(args), "the call's arguments come last: " + l);
                assertEquals(desc.substring(desc.indexOf(')') + 1), helperDesc.substring(helperDesc.indexOf(')') + 1), "same result: " + l);
            }
            Class<?> helper = f[3].endsWith("/Tooltips1192") ? Tooltips1192.class : f[3].endsWith("/PlayerInfo1192") ? PlayerInfo1192.class
                    : f[3].endsWith("/GuiGaps1192") ? GuiGaps1192.class
                    : f[3].endsWith("/EntityData1192") ? EntityData1192.class : LinkGaps1192.class;
            Method m = Arrays.stream(helper.getMethods())
                    .filter(x -> x.getName().equals(f[4]) && Type.getMethodDescriptor(x).equals(helperDesc))
                    .findFirst().orElseThrow(() -> new AssertionError("no helper " + f[4] + helperDesc));
            assertTrue(Modifier.isStatic(m.getModifiers()), f[4]);
            checked++;
        }
        // 137: DiggerItem.speed read/write rows go to DiggerSpeed1201 (the item's default Tool component), not to LinkGaps1192
        // 142: 135 rows of 1.19.2, and 7 of 1.20.1 with a descriptor (2 that both stages share, 5 of 1.20.1 alone)
        // 150: and the 8 Quaternion i/j/k/r field rows of 1.19.2 (gaps1165 top3)
        // 151: and the super call of a falling block's own getFallDamageSource()
        // 152: and the super call of a screen's own renderTooltipInternal
        // 154: and the reads of FolderRepositorySource.folder and ChunkGenerator.placementsForStructure
        // 155: and Forge's getTooltipFont
        // 154: PlaceRecipe.placeRecipe goes by the row of 1.20.1, which keeps the super call (BridgedSuperCallTest)
        // 155: and the entity data packet's own list
        // 157: and oωo's screen focus and registry mapping
        assertEquals(157, checked);
    }
}
