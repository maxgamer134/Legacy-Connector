package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The mixins for a merchant's trade order and a carver's sea level, put into the game's own classes by the real Mixin. */
class HostedLandMixinsTest {
    private static List<String> calls(ClassNode node, String method) {
        List<String> out = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode call) out.add(call.name);
        }
        return out;
    }

    @Test
    void aMerchantIsAskedForItsModBeforeTheGameDraws(@TempDir Path dir) throws Exception {
        ClassNode merchant = PutBackHooks1165MixinTest.applied(dir, "AbstractVillagerOfferOrder1201Mixin", "net.minecraft.world.entity.npc.AbstractVillager");
        List<String> calls = calls(merchant, "addOffersFromItemListings");
        int ours = indexOf(calls, "legacyconnector$offersInListOrder"), cancelled = calls.indexOf("isCancelled");
        assertTrue(ours >= 0 && cancelled > ours && calls.indexOf("newArrayList") > cancelled, calls.toString());
    }

    @Test
    void aCarvingContextKeepsItsGeneratorsSeaLevel(@TempDir Path dir) throws Exception {
        ClassNode context = PutBackHooks1165MixinTest.applied(dir, "CarvingContextSeaLevel1165Mixin", "net.minecraft.world.level.levelgen.carver.CarvingContext");
        assertTrue(context.interfaces.contains("org/kylebeep/legacyconnector/v1_16_5/world/CarvingSeaLevel1165"), context.interfaces.toString());
        assertTrue(indexOf(calls(context, "<init>"), "legacyconnector$keepSeaLevel") >= 0);
        assertEquals(1, context.methods.stream().filter(m -> m.name.equals("legacyconnector$seaLevel")).count());
        assertTrue(context.methods.stream().filter(m -> m.name.contains("legacyconnector$keepSeaLevel")).anyMatch(m -> calls(context, m.name).contains("getSeaLevel")));
    }

    private static int indexOf(List<String> calls, String part) {
        for (int i = 0; i < calls.size(); i++) if (calls.get(i).contains(part)) return i;
        return -1;
    }
}
