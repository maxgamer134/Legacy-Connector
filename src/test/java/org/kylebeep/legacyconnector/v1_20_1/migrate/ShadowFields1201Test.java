package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Fields a mixin shadows under their 1.20.1 type. */
class ShadowFields1201Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        LegacyIngredientJson1201Test.bootstrap();
    }

    /** {@code SynchedEntityData.entity} was the entity; 1.21.1 types it as the holder interface. */
    @Test
    void theEntityOfItsSyncedData() throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Entity entity = (Entity) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ItemEntity.class);
        assertSame(entity, ShadowFields1201.syncedEntity(new SynchedEntityData(entity, new SynchedEntityData.DataItem<?>[0])));
        SyncedDataHolder other = new SyncedDataHolder() {
            @Override
            public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {}

            @Override
            public void onSyncedDataUpdated(java.util.List<SynchedEntityData.DataValue<?>> values) {}
        };
        assertNull(ShadowFields1201.syncedEntity(new SynchedEntityData(other, new SynchedEntityData.DataItem<?>[0])));
    }
}
