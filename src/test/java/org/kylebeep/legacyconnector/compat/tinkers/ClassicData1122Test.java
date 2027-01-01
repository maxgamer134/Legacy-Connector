package org.kylebeep.legacyconnector.compat.tinkers;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.InvocationHandler;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClassicData1122Test {
    @Test
    void traitsSplitIntoClassicsHeadDefaultAndPartLists() {
        Map<String, List<FoundryData1122.Trait>> byStat = new LinkedHashMap<>();
        byStat.put(null, List.of(new FoundryData1122.Trait("magnetic", 1), new FoundryData1122.Trait("unknownTrait", 1)));
        byStat.put("head", List.of(new FoundryData1122.Trait("magnetic", 1), new FoundryData1122.Trait("magnetic", 2)));
        byStat.put("bow", List.of(new FoundryData1122.Trait("splitShot", 1)));
        byStat.put("plate", List.of(new FoundryData1122.Trait("magnetic", 1))); // a stat type Classic has no parts for

        var traits = ClassicData1122.traits(byStat, Set.of("magnetic", "split_shot")::contains);

        assertEquals(List.of(new ClassicData1122.Trait("magnetic", 2)), traits.head());
        assertEquals(List.of(new ClassicData1122.Trait("magnetic", 1)), traits.all());
        assertEquals(Map.of("BOW", List.of(new ClassicData1122.Trait("split_shot", 1))), traits.roles());
    }

    @Test
    void valuesFluidsAndFuelsKeepTinkers2Units() {
        assertEquals(144, ClassicData1122.itemValue(1, 144));
        assertEquals(36, ClassicData1122.itemValue(4, 144));
        assertEquals(0, ClassicData1122.itemValue(1, 0));
        assertEquals(List.of("tinkersclassic:molten_iron", "tinkersclassic:iron"), ClassicData1122.fluidCandidates("iron"));
        assertEquals(List.of(), ClassicData1122.fluidCandidates(null));
        assertEquals("stone", ClassicData1122.holderFluid("searedStone"));
        assertEquals("pigiron", ClassicData1122.holderFluid("pigIron"));
        assertEquals("tinkersclassic:cast_ingot", ClassicData1122.castItem("ingot"));
        assertEquals(100, ClassicData1122.fuelDuration(100, 50));
        assertEquals(5, ClassicData1122.fuelDuration(100, 1000));
        assertEquals("dark_matter", ClassicData1122.metalName("DarkMatter"));
        assertTrue(ClassicApi1122.nativeAlloy(net.minecraft.resources.ResourceLocation.parse("tinkersclassic:molten_manyullyn")));
        assertFalse(ClassicApi1122.nativeAlloy(net.minecraft.resources.ResourceLocation.parse("plustic:molten_manyullyn")));
    }

    @Test
    void everyStatsPartIsEnoughToMakeAMaterial() {
        assertTrue(new ClassicData1122.Stats(null, null, null, null, null, null, null).empty());
        assertFalse(new ClassicData1122.Stats(null, null, null, null, 1f, null, null).empty());
        assertFalse(new ClassicData1122.Stats(null, null, null, null, null, null, new ClassicData1122.Fletching(1f, 1f)).empty());
    }

    @Test
    void addOnContentFieldsNameClassicsContent() {
        var items = ClassicData1122.items();
        assertEquals(Content1122.ITEMS.size(), items.size());
        assertTrue(items.stream().allMatch(i -> i.inNative() != null));
        for (var block : ClassicData1122.blocks()) assertFalse(block.inNative().isEmpty(), block.field());
        assertEquals("casting_table", ClassicData1122.blocks().stream().filter(b -> b.field().equals("castingBlock")).findFirst().orElseThrow()
                .inNative().get(0));
    }

    public interface Hooks {
        default float damage(String tool, float damage, int level) {
            return damage;
        }

        default void onHit(String tool, int level) {}

        default String other() {
            return "own";
        }
    }

    public abstract static class Base implements Hooks {
        public final String id;
        public final int color;

        protected Base(String id, int color) {
            this.id = id;
            this.color = color;
        }
    }

    @Test
    void theGeneratedSubclassForwardsTheNamedHooksOnly() throws Exception {
        List<String> calls = new ArrayList<>();
        InvocationHandler handler = (self, method, args) -> {
            calls.add(method.getName() + List.of(args));
            return method.getName().equals("damage") ? (Float) args[1] + (Integer) args[2] : null;
        };
        Class<?> made = ForwardingSubclass.define(Base.class, Hooks.class, Set.of("damage", "onHit"));
        Base mod = (Base) ForwardingSubclass.create(made, "x", 7, handler);

        assertEquals("x", mod.id);
        assertEquals(7, mod.color);
        assertEquals(5f, mod.damage("pick", 3f, 2));
        mod.onHit("pick", 1);
        assertEquals("own", mod.other());
        assertEquals(List.of("damage[pick, 3.0, 2]", "onHit[pick, 1]"), calls);
    }
}
