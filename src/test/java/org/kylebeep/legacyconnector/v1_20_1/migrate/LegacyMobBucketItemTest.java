package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class LegacyMobBucketItemTest {
    @Test
    void theEntityReadsTheBucketsWholeTag() {
        GameForTests.boot();
        ItemStack bucket = new ItemStack(Items.COD_BUCKET);
        CompoundTag own = new CompoundTag();
        own.putInt("Variant", 3);
        bucket.set(DataComponents.CUSTOM_DATA, CustomData.of(own));
        CompoundTag kept = new CompoundTag();
        kept.putFloat("Health", 2.0F);
        bucket.set(DataComponents.BUCKET_ENTITY_DATA, CustomData.of(kept));

        List<Object> calls = new ArrayList<>();
        Bucketable entity = (Bucketable) Proxy.newProxyInstance(Bucketable.class.getClassLoader(), new Class<?>[] {Bucketable.class}, (p, m, a) -> {
            calls.add(m.getName());
            calls.add(a[0]);
            return null;
        });
        LegacyMobBucketItem.load(entity, bucket, RegistryAccess.EMPTY);

        assertEquals(List.of("loadFromBucketTag", "setFromBucket"), List.of(calls.get(0), calls.get(2)));
        CompoundTag tag = (CompoundTag) calls.get(1);
        assertEquals(3, tag.getIntOr("Variant", 0), "a mod's own key, which 1.21.1 keeps apart from the bucket data");
        assertEquals(2.0F, tag.getFloatOr("Health", 0.0F));
        assertEquals(true, calls.get(3));
    }
}
