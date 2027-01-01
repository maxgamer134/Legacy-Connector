package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1's {@code Entity.portalTime} and {@code isInsidePortal}, which mods write (a portal of their own that fills up, a teleport put off). */
class PortalTime1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Entity entity() throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (Entity) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ItemEntity.class);
    }

    @Test
    void aWrittenTimeIsReadBack() throws Exception {
        Entity entity = entity();
        assertEquals(0, Round16Compat.portalTime(entity));
        Round16Compat.setPortalTime(entity, 0);
        assertNull(entity.portalProcess, "a zero needs no portal");
        Round16Compat.setPortalTime(entity, 40);
        assertEquals(40, Round16Compat.portalTime(entity));
        assertFalse(Round16Compat.insidePortal(entity), "a time alone does not put it into a portal");
        assertTrue(entity.portalProcess.isSamePortal((Portal) Blocks.NETHER_PORTAL));
    }

    @Test
    void theRunningPortalKeepsCountingFromTheWrittenTime() throws Exception {
        Entity entity = entity();
        entity.portalProcess = new PortalProcessor((Portal) Blocks.END_PORTAL, BlockPos.ZERO);
        Round16Compat.setPortalTime(entity, 7);
        assertTrue(entity.portalProcess.isSamePortal((Portal) Blocks.END_PORTAL), "its own portal stays");
        assertTrue(entity.portalProcess.isInsidePortalThisTick());
        Round16Compat.setPortalTime(entity, 0);
        assertTrue(entity.portalProcess.hasExpired());
    }

    @Test
    void insidePortalIsWrittenWithoutAPortalToo() throws Exception {
        Entity entity = entity();
        Round16Compat.setInsidePortal(entity, false);
        assertNull(entity.portalProcess);
        Round16Compat.setInsidePortal(entity, true);
        assertTrue(Round16Compat.insidePortal(entity));
        assertEquals(0, Round16Compat.portalTime(entity));
    }
}
