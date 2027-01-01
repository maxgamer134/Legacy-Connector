package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A hook at the start of a question about smelting runs in the shim's method, unless its coremod keeps the whole list itself. */
class SmeltingQuestionsTest {
    private static final String TYPE = "net/minecraft/item/crafting/FurnaceRecipes.", ASKS = TYPE + "func_151398_b(Lnet/minecraft/item/ItemStack;)F#head",
            PUTS = TYPE + "func_151394_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;F)V#replace:put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";

    @Test
    @SuppressWarnings("unchecked")
    void onlyTheOwnerOfAListIsLeftOut() throws Exception {
        var ready = CoremodSites.class.getDeclaredField("ready");
        var made = CoremodSites.class.getDeclaredField("allMade");
        var listed = CoremodSites.class.getDeclaredField("LISTED");
        for (var f : List.of(ready, made, listed)) f.setAccessible(true);
        Object readyBefore = ready.get(null), madeBefore = made.get(null);
        var list = (Map<String, List<CoremodSites.Listed>>) listed.get(null);
        var puts = list.get(PUTS);
        try {
            ready.set(null, true);
            made.set(null, true);
            list.put(PUTS, List.of(new CoremodSites.Listed(PUTS, "fast/lists/Smelting", "put", "()V", "")));
            assertEquals(true, CoremodSites.taken(ASKS, "fast/lists/Questions", "asked", "()V"));
            assertEquals(false, CoremodSites.taken(ASKS, "other/Hooks", "asked", "()V"));
            assertEquals(true, CoremodSites.taken("net/minecraft/stats/StatList.<clinit>()V#tail", "other/Hooks", "asked", "()V"), "the game does it");
        } finally {
            if (puts == null) list.remove(PUTS);
            else list.put(PUTS, puts);
            ready.set(null, readyBefore);
            made.set(null, madeBefore);
        }
    }
}
