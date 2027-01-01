package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod keeps its fake player in a static field and gives it the world of the save that was opened next. */
class KeptFakePlayerTest {
    private final GameProfile profile = new GameProfile(new UUID(7, 9), "Worker");
    private Object placing, making;

    @BeforeEach
    void players() throws Exception {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        java.util.function.BiFunction<ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> made = (level, p) -> {
            try {
                return of(level);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        };
        placing = set("placing", made);
        making = set("making", made);
    }

    @AfterEach
    void back() throws Exception {
        set("placing", placing);
        set("making", making);
    }

    private static Object set(String name, Object now) throws ReflectiveOperationException {
        var field = LegacyFakePlayers.class.getDeclaredField(name);
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, now);
        return before;
    }

    private static LegacyFakePlayers.Own of(ServerLevel level) throws ReflectiveOperationException {
        var player = Allocated.of(LegacyFakePlayers.Own.class);
        var from = AServerPlayer.source(level);
        for (Class<?> c = Player.class; c != null && c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) Allocated.copy(from, player, f);
        }
        Allocated.set(player, Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(player));
        Allocated.set(player, ServerPlayer.class, "server", level.getServer());
        return player;
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of()).withWorldData().withServer();
    }

    @Test
    void of1710GoesOnInTheWorldItIsGiven() throws Exception {
        var first = (legacyconnector.v1_7_10.net.minecraft.world.WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level());
        var kept = new legacyconnector.v1_7_10.net.minecraftforge.common.util.FakePlayer(first, profile);
        ((Player) kept.mcc$entity).getInventory().setItem(4, new ItemStack(Items.STICK, 7));
        kept.mcc$left();
        assertNull(kept.mcc$entity, "its world was left");
        var next = level();
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$worldObj(kept, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(next));
        var now = (Player) kept.mcc$entity;
        assertNotNull(now, "nobody works in the next world");
        assertSame(next, now.level());
        assertSame(kept, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(now));
        assertEquals(7, now.getInventory().getItem(4).getCount());
        assertSame(Items.STICK, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(kept.inventory.getStackInSlot(4)).getItem());
    }

    @Test
    void of1122GoesOnInTheWorldItIsGiven() throws Exception {
        var first = (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level());
        var kept = new legacyconnector.v1_12_2.net.minecraftforge.common.util.FakePlayer(first, profile);
        ((Player) kept.mcc$entity).getInventory().setItem(4, new ItemStack(Items.STICK, 7));
        kept.mcc$left();
        assertNull(kept.mcc$entity, "its world was left");
        var next = level();
        kept.setWorld((legacyconnector.v1_12_2.net.minecraft.world.World) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(next));
        var now = (Player) kept.mcc$entity;
        assertNotNull(now, "nobody works in the next world");
        assertSame(next, now.level());
        assertSame(kept, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(now));
        assertEquals(7, now.getInventory().getItem(4).getCount());
    }
}
