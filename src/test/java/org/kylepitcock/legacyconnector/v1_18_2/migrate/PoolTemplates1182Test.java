package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ATM7 run 93: Farmer's Delight adds its village houses to a pool's templates list (a List in 1.18.2, an ObjectArrayList now). */
class PoolTemplates1182Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theHelperAnswersThePoolsOwnList() throws Exception {
        StructureTemplatePool pool = new StructureTemplatePool(Holder.direct(null), List.of());
        List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement> list = Misc1182.poolTemplates(pool);
        list.add(EmptyPoolElement.INSTANCE);
        var f = StructureTemplatePool.class.getDeclaredField("templates");
        f.setAccessible(true);
        assertSame(f.get(pool), list, "the pool's own list, not a copy");
        assertEquals(1, ((List<?>) f.get(pool)).size());
    }
}
