package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AClientLevel;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Which side wears a tool and which one tells of its break, as the old games had it. */
class WearOnTheServerTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    private static final class By1710 extends legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving {
        By1710() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    private static final class By1122 extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        By1122() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }
    }

    /** The wear left on a mod's shears after they broke {@code block}. */
    private static int sheared(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        var stack = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.shears);
        assertTrue(stack.getItem().onBlockDestroyed(stack, world, block, 1, 64, 1, new By1710()));
        return stack.getItemDamage();
    }

    @Test
    void shearsOf1710WearOnTheServerForWhatTheyShear() throws Exception {
        var server = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(BlocksLevel.of(Map.of()));
        var client = Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.World.class);
        Allocated.set(client, legacyconnector.v1_7_10.net.minecraft.world.World.class, "isRemote", true);
        assertEquals(1, sheared(server, legacyconnector.v1_7_10.net.minecraft.init.Blocks.leaves));
        assertEquals(0, sheared(server, legacyconnector.v1_7_10.net.minecraft.init.Blocks.web));
        assertEquals(0, sheared(server, legacyconnector.v1_7_10.net.minecraft.init.Blocks.tripwire));
        assertEquals(0, sheared(client, legacyconnector.v1_7_10.net.minecraft.init.Blocks.leaves));
    }

    /** ItemTool.onBlockDestroyed of 1.12.2 leaves the client alone; the sword's does not ask. */
    @Test
    void aToolOf1122WearsOnTheServer() throws Exception {
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 64, 1);
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
        for (boolean client : new boolean[] {true, false}) {
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(client ? AClientLevel.of() : BlocksLevel.of(Map.of()));
            assertEquals(client, world.isRemote);
            var pick = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_PICKAXE);
            assertTrue(pick.getItem().onBlockDestroyed(pick, world, stone, at, null));
            assertEquals(client ? 0 : 1, pick.getItemDamage());
        }
    }

    /** Forge's renderBrokenItemStack: five packets of the item to everybody near, each with no count and no speed. */
    @Test
    void theServerOf1122SendsTheParticles() throws Exception {
        var client = AClientLevel.of();
        var me = client.player();
        BrokenOnClient.send(me, new ItemStack(Items.IRON_HELMET));
        assertEquals(0, client.thrown.size(), "a client sends nothing");
        var level = BlocksLevel.of(Map.of());
        Allocated.set(me, Entity.class, "level", level);
        BrokenOnClient.particles(me, new ItemStack(Items.IRON_HELMET));
        assertEquals(null, level.particles);
        var legacy = Allocated.of(By1122.class);
        legacy.mcc$entity = me;
        legacy.renderBrokenItemStack(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(new ItemStack(Items.IRON_HELMET)));
        assertEquals(Collections.nCopies(5, "1 minecraft:iron_helmet x0 0.0"), level.particles);
    }
}
