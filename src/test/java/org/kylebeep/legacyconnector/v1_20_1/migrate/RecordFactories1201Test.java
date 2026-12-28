package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.criterion.EntityFlagsPredicate;
import net.minecraft.world.food.FoodProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The 1.19.2/1.20.1 constructors of FoodProperties and the entity predicates, and the old builder fields, on the 1.21.1 records. */
class RecordFactories1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void foodTakesTheBuildersSaturationAndEatTime() {
        FoodProperties fast = RecordFactories1201.food(4, 0.3F, false, true, true, List.of());
        assertEquals(4, fast.nutrition());
        assertEquals(2.4F, fast.saturation(), 1e-5F, "nutrition x modifier x 2");
        assertTrue(fast.canAlwaysEat());
        assertEquals(0.8F, fast.eatSeconds(), 1e-5F);
        assertEquals(1.6F, RecordFactories1201.food(1, 0.1F, true, false, false, null).eatSeconds(), 1e-5F);
    }

    @Test
    void entityFlagsKeepNullAsAny() {
        EntityFlagsPredicate p = RecordFactories1201.entityFlags(true, null, false, null, true);
        assertEquals(Optional.empty(), p.isOnGround());
        assertEquals(Optional.of(true), p.isOnFire());
        assertEquals(Optional.empty(), p.isCrouching());
        assertEquals(Optional.of(false), p.isSprinting());
        assertEquals(Optional.of(true), p.isBaby());
        assertTrue(RecordFactories1201.entityTypes().types().size() == 0);
    }

    @Test
    void builderFieldsReadAndWriteTheOptionals() {
        EntityFlagsPredicate.Builder b = EntityFlagsPredicate.Builder.flags();
        assertNull(RecordFactories1201.builderIsBaby(b));
        RecordFactories1201.setBuilderIsBaby(b, true);
        RecordFactories1201.setBuilderIsOnFire(b, false);
        assertEquals(Boolean.TRUE, RecordFactories1201.builderIsBaby(b));
        EntityFlagsPredicate built = b.build();
        assertEquals(Optional.of(true), built.isBaby());
        assertEquals(Optional.of(false), built.isOnFire());
    }
}
