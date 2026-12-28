package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * A 1.16 {@code ItemOverrideList} subclass that fills {@code overrides} and {@code overrideModels} in its constructor (stage A1 rows send the field
 * accesses to {@link RemovedFields1165}): every change rebuilds 1.21.1's baked overrides, in the list's order.
 */
class ItemOverrideLists1165Test {
    private static BakedModel model() {
        return (BakedModel) java.lang.reflect.Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class},
                (proxy, method, args) -> method.getName().equals("hashCode") ? System.identityHashCode(proxy) : method.getName().equals("equals") ? proxy == args[0] : null);
    }

    private static Object bakedModel(ItemOverrides o, int i) throws ReflectiveOperationException {
        var f = ItemOverrides.BakedOverride.class.getDeclaredField("model");
        f.setAccessible(true);
        return f.get(o.getOverrides().get(i));
    }

    @Test
    void aSubclassFillingTheListsGetsBakedOverrides() throws ReflectiveOperationException {
        ItemOverrides sub = new ItemOverrides() {};
        // as the subclass's constructor: overrideModels = new ArrayList(); then for each override: overrides.add(o); overrideModels.add(model)
        RemovedFields1165.setOverrideModels(sub, new ArrayList<>());
        Identifier pull = Identifier.parse("minecraft:pull");
        Identifier pulling = Identifier.parse("minecraft:pulling");
        BakedModel first = model(), second = model();
        RemovedFields1165.overrides(sub).add(new ItemOverride(Identifier.parse("m:a"), List.of(new ItemOverride.Predicate(pulling, 1), new ItemOverride.Predicate(pull, 0.5F))));
        RemovedFields1165.overrideModels(sub).add(first);
        RemovedFields1165.overrides(sub).add(new ItemOverride(Identifier.parse("m:b"), List.of(new ItemOverride.Predicate(pulling, 1))));
        assertEquals(1, sub.getOverrides().size()); // the second override waits for its model
        RemovedFields1165.overrideModels(sub).add(second);

        assertEquals(2, sub.getOverrides().size());
        assertSame(first, bakedModel(sub, 0));
        assertSame(second, bakedModel(sub, 1));
        assertEquals(2, RemovedFields1165.overrides(sub).size());
        assertSame(second, RemovedFields1165.overrideModels(sub).get(1));
    }

    /** An instance the game baked from a model file, read as 1.16's lists: the file's overrides beside their models, and a replaced model reaches the game. */
    @Test
    void aBakedInstanceHasTheOverridesOfItsFile() throws ReflectiveOperationException {
        ItemOverrides baked = new ItemOverrides() {};
        ItemOverride a = new ItemOverride(Identifier.parse("m:item/a"), List.of(new ItemOverride.Predicate(Identifier.parse("m:swing"), 1)));
        ItemOverride b = new ItemOverride(Identifier.parse("m:item/b"), List.of(new ItemOverride.Predicate(Identifier.parse("m:swing"), 2)));
        BakedModel modelA = model(), modelB = model();
        // 1.21.1's constructor bakes the file's list backwards (b first)
        RemovedFields1165.setOverrideModels(baked, new ArrayList<>());
        RemovedFields1165.overrides(baked).addAll(List.of(b, a));
        RemovedFields1165.overrideModels(baked).addAll(List.of(modelB, modelA));
        ItemOverrides fromGame = new ItemOverrides() {};
        var arrays = ItemOverrides.class.getDeclaredField("overrides");
        arrays.setAccessible(true);
        arrays.set(fromGame, arrays.get(baked));
        RemovedFields1165.baked(fromGame, List.of(a, b));

        assertEquals(List.of(b, a), new ArrayList<>(RemovedFields1165.overrides(fromGame)));
        assertEquals(List.of(modelB, modelA), new ArrayList<>(RemovedFields1165.overrideModels(fromGame)));
        BakedModel other = model();
        RemovedFields1165.overrideModels(fromGame).set(1, other);
        assertSame(other, bakedModel(fromGame, 1));
        assertSame(modelB, bakedModel(fromGame, 0));
    }
}
