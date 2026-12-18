package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** Every 1.19.2 recipe builder row (factories without a RecipeCategory) names a static {@link Recipes1192} helper with the row's own descriptor. */
class RecipeBuilders1192RowsTest {
    @Test
    void everyRecipeBuilderRowHasItsHelper() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.19.2/mc-calls.tsv"))) {
            String[] f = l.split("\t", -1);
            if (f.length < 6 || !f[0].startsWith("net/minecraft/data/recipes/") || !f[3].endsWith("/Recipes1192")) continue;
            assertEquals("-", f[5], "static calls keep their descriptor: " + l);
            Method m = Arrays.stream(Recipes1192.class.getMethods())
                    .filter(x -> x.getName().equals(f[4]) && Type.getMethodDescriptor(x).equals(f[2]))
                    .findFirst().orElseThrow(() -> new AssertionError("no helper " + f[4] + f[2]));
            assertTrue(Modifier.isStatic(m.getModifiers()), f[4]);
            checked++;
        }
        assertEquals(7, checked);
    }
}
