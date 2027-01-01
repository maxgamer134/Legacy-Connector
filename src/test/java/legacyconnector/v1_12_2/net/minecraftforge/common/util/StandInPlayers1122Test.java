package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyFakePlayers;

/** A stand-in player a mod constructs announces itself as every entity did: mods attach their player data there. */
class StandInPlayers1122Test {
    public static final class Listener {
        final List<Object> seen = new ArrayList<>();

        @SubscribeEvent
        public void on(EntityEvent.EntityConstructing e) {
            seen.add(e.getEntity());
        }
    }

    private final Listener listener = new Listener();
    private final GameProfile profile = new GameProfile(new UUID(7, 7), "Digger");
    private BlocksLevel level;

    @BeforeEach
    void levelWithItsStandIn() throws Exception {
        GameForTests.living(); // a player asks for its attributes
        // types of hosts another test made have none
        hosts = new org.kylebeep.legacyconnector.EmptiedForTest().and(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.class, "FALLBACK");
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var modern = Allocated.of(net.neoforged.neoforge.common.util.FakePlayer.class);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(modern));
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "foodData", new net.minecraft.world.food.FoodData());
        Allocated.set(modern, net.minecraft.server.level.ServerPlayer.class, "server", level.getServer());
        players().put(level, new HashMap<>(Map.of(profile, modern)));
        before = placing(own());
        MinecraftForge.EVENT_BUS.register(listener);
    }

    /** The players made for {@code new FakePlayer}: a test has no server to make one in. */
    private static Object placing(Object now) throws ReflectiveOperationException {
        var field = LegacyFakePlayers.class.getDeclaredField("placing");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, now);
        return before;
    }

    private Object before;
    private org.kylebeep.legacyconnector.EmptiedForTest hosts;

    @AfterEach
    void forget() throws Exception {
        hosts.close();
        MinecraftForge.EVENT_BUS.unregister(listener);
        players().remove(level);
        placing(before);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> players() throws ReflectiveOperationException {
        var field = LegacyFakePlayers.class.getDeclaredField("PLAYERS");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    @Test
    void aFakePlayer() {
        var made = new FakePlayer((WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), profile);
        assertEquals(1, listener.seen.size());
        assertSame(made, listener.seen.get(0));
    }

    private static Object making(Object now) throws ReflectiveOperationException {
        var field = LegacyFakePlayers.class.getDeclaredField("making");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, now);
        return before;
    }

    private net.neoforged.neoforge.common.util.FakePlayer modern(Class<? extends net.neoforged.neoforge.common.util.FakePlayer> type) throws ReflectiveOperationException {
        var modern = Allocated.of(type);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "passengers", com.google.common.collect.ImmutableList.of());
        Allocated.set(modern, net.minecraft.world.entity.LivingEntity.class, "attributes",
                new net.minecraft.world.entity.ai.attributes.AttributeMap(net.minecraft.world.entity.player.Player.createAttributes().build()));
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(modern));
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "foodData", new net.minecraft.world.food.FoodData());
        Allocated.set(modern, net.minecraft.server.level.ServerPlayer.class, "server", level.getServer());
        return modern;
    }

    private java.util.function.BiFunction<net.minecraft.server.level.ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> own() {
        return (l, p) -> {
            try {
                return modern(LegacyFakePlayers.Own.class);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        };
    }

    private WorldServer world() {
        return (WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    @Test
    void theGameKnowsTheModsObject() {
        var made = new FakePlayer(world(), profile) {};
        assertSame(made, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(made.mcc$entity));
        assertSame(made, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.existing(made.mcc$entity));
    }

    /** Forge's constructor made a player each time; only its factory keeps one for a profile. */
    @Test
    void twoOfOneProfileAreTwo() {
        var one = new FakePlayer(world(), profile) {};
        var two = new FakePlayer(world(), profile) {};
        org.junit.jupiter.api.Assertions.assertNotSame(one.mcc$entity, two.mcc$entity);
        assertSame(one, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(one.mcc$entity));
        assertSame(two, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(two.mcc$entity));
        var kept = FakePlayerFactory.get(world(), profile);
        org.junit.jupiter.api.Assertions.assertNotSame(one, kept);
        org.junit.jupiter.api.Assertions.assertNotSame(two, kept);
        assertSame(kept, FakePlayerFactory.get(world(), profile));
    }

    @Test
    void itsHandlerIsTheModsOrNone() throws Exception {
        var made = new FakePlayer(world(), profile);
        var menu = Allocated.of(net.minecraft.world.inventory.InventoryMenu.class);
        Allocated.set(menu, net.minecraft.world.inventory.AbstractContainerMenu.class, "carried", net.minecraft.world.item.ItemStack.EMPTY);
        Allocated.set(made.mcc$entity, net.minecraft.world.entity.player.Player.class, "containerMenu", menu);
        org.junit.jupiter.api.Assertions.assertNull(EntityPlayerMP.mcc$get$connection(made));
        List<Object> sent = new ArrayList<>();
        var handler = new legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer(null, null, made) {
            @Override
            public void sendPacket(legacyconnector.v1_12_2.net.minecraft.network.Packet<?> packet) {
                sent.add(packet.getClass().getSimpleName());
            }
        };
        assertSame(handler, EntityPlayerMP.mcc$get$connection(made));
        made.sendContainerToPlayer(new legacyconnector.v1_12_2.net.minecraft.inventory.Container() {
            @Override
            public boolean canInteractWith(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
                return true;
            }
        });
        assertEquals(List.of("SPacketWindowItems", "SPacketSetSlot"), sent);
    }

    @Test
    void aServerPlayerIsOneOfItsOwn() throws Exception {
        Object before = making(own());
        try {
            var one = new EntityPlayerMP(null, world(), profile, null);
            var two = new EntityPlayerMP(null, world(), profile, null);
            org.junit.jupiter.api.Assertions.assertNotSame(one.mcc$entity, two.mcc$entity);
            assertSame(one, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(one.mcc$entity));
            assertSame(two, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.existing(two.mcc$entity));
        } finally {
            making(before);
        }
    }

    private static final class Actor extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer {
        Actor(WorldServer world, GameProfile profile) {
            super(world, profile);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    @Test
    void aModsOwnPlayerClassIsNotTheSharedOne() throws Exception {
        Object before = making(own());
        try {
            var made = new Actor(world(), profile);
            assertSame(made, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(made.mcc$entity));
            var shared = FakePlayerFactory.get(world(), profile);
            org.junit.jupiter.api.Assertions.assertNotSame(made.mcc$entity, shared.mcc$entity);
            assertSame(shared, FakePlayerFactory.get(world(), profile));
        } finally {
            making(before);
        }
    }
}
