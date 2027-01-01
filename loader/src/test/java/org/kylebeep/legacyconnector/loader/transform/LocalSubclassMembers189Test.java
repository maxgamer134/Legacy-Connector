package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.ForwardMembers;
import org.kylebeep.legacyconnector.loader.mapping.ForwardRenames;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;

/** A member 1.12 renamed keeps its meaning when a 1.8.9 mod calls it on, or overrides it in, a class of its own. */
class LocalSubclassMembers189Test {
    private static final String STACK = "()Lnet/minecraft/item/ItemStack;";

    private static LegacyRemapper remapper() {
        LegacyRemapper r = new LegacyRemapper(LegacyVersion.V1_12_2, McpMappings.forVersion(LegacyVersion.V1_8_9), new ShimIndex(Map.of()), null);
        r.sourceRenames(ForwardRenames.forVersion(LegacyVersion.V1_8_9));
        r.sourceMembers(ForwardMembers.forVersion(LegacyVersion.V1_8_9));
        r.notchLocals(Map.of(
                "mod/Trail", new String[] {"net/minecraft/client/particle/EntityFX"},
                "mod/LongTrail", new String[] {"mod/Trail"},
                "mod/Guard", new String[] {"net/minecraft/entity/EntityCreature"},
                "mod/Buffer", new String[] {"net/minecraft/world/chunk/ChunkPrimer"},
                "mod/Other", new String[] {"java/lang/Object"}));
        return r;
    }

    @Test
    void theModsOwnSubclassesFollowTheRename() {
        LegacyRemapper r = remapper();
        assertEquals("setExpired", r.mapMethodName("net/minecraft/client/particle/EntityFX", "func_70106_y", "()V"));
        assertEquals("setExpired", r.mapMethodName("mod/Trail", "func_70106_y", "()V"));
        assertEquals("setExpired", r.mapMethodName("mod/LongTrail", "func_70106_y", "()V"));
        assertEquals("getHeldItemMainhand", r.mapMethodName("mod/Guard", "func_70694_bm", STACK));
    }

    /** 1.8's two pairs of accessors of the chunk buffer, by position and by index: both are there here under these names. */
    @Test
    void aChunkBuffersAccessorsByIndexKeepTheirShape() {
        LegacyRemapper r = remapper();
        String state = "Lnet/minecraft/block/state/IBlockState;";
        assertEquals("getBlockState", r.mapMethodName("mod/Buffer", "func_177858_a", "(I)" + state));
        assertEquals("setBlockState", r.mapMethodName("mod/Buffer", "func_177857_a", "(I" + state + ")V"));
        assertEquals("getBlockState", r.mapMethodName("mod/Buffer", "func_177856_a", "(III)" + state));
        assertEquals("setBlockState", r.mapMethodName("mod/Buffer", "func_177855_a", "(III" + state + ")V"));
    }

    @Test
    void aMethodOfTheModsOwnKeepsItsName() {
        LegacyRemapper r = remapper();
        assertEquals("setDead", r.mapMethodName("mod/Trail", "setDead", "()V"));
        assertEquals("getHeldItem", r.mapMethodName("mod/Guard", "getHeldItem", STACK));
        assertEquals("setDead", r.mapMethodName("mod/Other", "func_70106_y", "()V"));
    }
}
