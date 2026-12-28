package org.kylebeep.legacyconnector.compat.kubejs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.kubejs.ZenHarness.FakeHost;
import org.kylebeep.legacyconnector.core.scripts.ScriptFunctions;

/** Script functions kept by a run and called later, as the native hooks call them: recipe functions, conditions, transformers, tooltips. */
class ZenFunctionsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack withData(ItemStack stack, String key, int value) {
        CompoundTag t = new CompoundTag();
        t.putInt(key, value);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return stack;
    }

    @Test
    void keptFunctionsRunFromTheirHooks() throws Exception {
        FakeHost host = new FakeHost();
        ZenHarness.Loaded loaded = ZenHarness.load(host, Map.of("1.12.2/test.zs", String.join("\n",
                "recipes.addShapeless(\"charged\", <minecraft:diamond_sword>, [<minecraft:paper>, <minecraft:stick>.marked(\"s\")],",
                "    function(out, ins, cInfo) { return ins.s.hasTag ? out.withTag({power: ins.s.tag.charge}) : null; });",
                "recipes.addShapeless(\"plain\", <minecraft:diamond>, [<minecraft:stick>.only(function(item) { return !item.hasTag; })]);",
                "<minecraft:apple>.addAdvancedTooltip(function(item) { return \"count \" + item.amount; });",
                "recipes.addShaped(\"bowl\", <minecraft:diamond>, [[null, null], [null, <minecraft:bowl>.transformNew(function(item) { return <minecraft:stick> * 2; })]]);",
                "recipes.addShaped(\"marks\", <minecraft:diamond>, [[null, null, null], [null, <minecraft:dirt>, <minecraft:stone>.marked(\"st\")]],",
                "    function(out, ins, cInfo) { return out; });")));
        ZenChanges c = loaded.run();
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("recipe", "condition", "tooltip", "transformNew", "recipe"),
                c.functions.values().stream().map(ZenChanges.Handed::kind).toList());

        JsonObject charged = c.recipes.get("1.12.2/test/charged").json();
        assertEquals("legacyconnector:script_shapeless", charged.get("type").getAsString());
        assertEquals("1.12.2/test.zs#1", charged.get("function").getAsString());
        assertEquals(1, charged.getAsJsonObject("marks").get("s").getAsInt());
        // the grid without its empty outer rows and columns: the stone is the second cell of the 2x1 pattern
        assertEquals(1, c.recipes.get("1.12.2/test/marks").json().getAsJsonObject("marks").get("st").getAsInt());
        assertTrue(c.recipes.get("1.12.2/test/plain").json().toString().contains("\"conditions\":[\"1.12.2/test.zs#2\"]"));

        ZenFunctions f = new ZenFunctions(loaded.zen(), c.functions, loaded::cx);
        ItemStack sword = f.recipe("1.12.2/test.zs#1", new ItemStack(Items.DIAMOND_SWORD),
                Map.of("s", withData(new ItemStack(Items.STICK), "charge", 5)), null);
        assertEquals(Items.DIAMOND_SWORD, sword.getItem());
        assertEquals(5, sword.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("power", 0));
        // null from the function: no result
        assertNull(f.recipe("1.12.2/test.zs#1", new ItemStack(Items.DIAMOND_SWORD), Map.of("s", new ItemStack(Items.STICK)), null));

        assertTrue(f.condition("1.12.2/test.zs#2", new ItemStack(Items.STICK)));
        assertFalse(f.condition("1.12.2/test.zs#2", withData(new ItemStack(Items.STICK), "x", 1)));
        assertEquals("count 3", f.tooltip("1.12.2/test.zs#3", new ItemStack(Items.APPLE, 3)));
        ItemStack left = f.transform("1.12.2/test.zs#4", new ItemStack(Items.BOWL), null);
        assertEquals(Items.STICK, left.getItem());
        assertEquals(2, left.getCount());

        // a key of another kind or of no function: the hook's own answer
        assertThrows(ScriptFunctions.Unknown.class, () -> f.tooltip("1.12.2/test.zs#1", new ItemStack(Items.APPLE)));
        assertThrows(ScriptFunctions.Unknown.class, () -> f.condition("1.12.2/test.zs#99", new ItemStack(Items.APPLE)));
        assertFalse(c.losses.keySet().stream().anyMatch(k -> k.contains("function") || k.contains("transformer") || k.contains("condition")),
                c.losses.toString());
    }
}
