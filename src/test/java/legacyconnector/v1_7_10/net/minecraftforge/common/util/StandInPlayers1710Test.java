package legacyconnector.v1_7_10.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyFakePlayers;

/** A stand-in player a mod constructs announces itself as every entity did: mods attach their player data there. */
class StandInPlayers1710Test {
    public static final class Listener {
        final List<Object> seen = new ArrayList<>();

        @SubscribeEvent
        public void on(EntityEvent.EntityConstructing e) {
            seen.add(e.entity);
        }
    }

    private final Listener listener = new Listener();
    private final GameProfile profile = new GameProfile(new UUID(7, 7), "Digger");
    private BlocksLevel level;
    private net.neoforged.neoforge.common.util.FakePlayer modern;

    @BeforeEach
    void levelWithItsStandIn() throws Exception {
        GameForTests.boot();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        modern = Allocated.of(net.neoforged.neoforge.common.util.FakePlayer.class);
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

    @AfterEach
    void forget() throws Exception {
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
        var made = new FakePlayer((WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile);
        assertEquals(1, listener.seen.size());
        assertSame(made, listener.seen.get(0));
    }

    @Test
    void aServerPlayer() throws Exception {
        Object before = making(own());
        try {
            var made = new EntityPlayerMP(null, (WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile, null);
            assertEquals(1, listener.seen.size());
            assertSame(made, listener.seen.get(0));
            var two = new EntityPlayerMP(null, (WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile, null);
            org.junit.jupiter.api.Assertions.assertNotSame(made.mcc$entity, two.mcc$entity);
            assertSame(made, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(made.mcc$entity));
            assertSame(two, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.existing(two.mcc$entity));
        } finally {
            making(before);
        }
    }

    @Test
    void theGameKnowsTheModsFakePlayerAndItsHandler() {
        var made = new FakePlayer((WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile);
        assertSame(made, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(made.mcc$entity));
        org.junit.jupiter.api.Assertions.assertNull(EntityPlayerMP.mcc$get$playerNetServerHandler(made));
        var handler = new legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer(null, null, made);
        assertSame(handler, EntityPlayerMP.mcc$get$playerNetServerHandler(made));
    }

    /** Forge's constructor made a player each time; only its factory keeps one for a profile. */
    @Test
    void twoOfOneProfileAreTwo() {
        var world = (WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var one = new FakePlayer(world, profile);
        var two = new FakePlayer(world, profile);
        org.junit.jupiter.api.Assertions.assertNotSame(one.mcc$entity, two.mcc$entity);
        assertSame(one, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(one.mcc$entity));
        assertSame(two, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.existing(two.mcc$entity));
        var kept = FakePlayerFactory.get(world, profile);
        org.junit.jupiter.api.Assertions.assertNotSame(one, kept);
        org.junit.jupiter.api.Assertions.assertNotSame(two, kept);
        assertSame(kept, FakePlayerFactory.get(world, profile));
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

    @Test
    void aModsOwnPlayerClass() throws Exception {
        Object before = making(own());
        try {
            var made = new Actor((WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile);
            assertEquals(1, listener.seen.size());
            assertSame(made, listener.seen.get(0));
            assertSame(made, org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(made.mcc$entity));
            var shared = FakePlayerFactory.get((WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile); // Forge's, of the same profile
            org.junit.jupiter.api.Assertions.assertNotSame(made.mcc$entity, shared.mcc$entity);
            assertSame(shared, FakePlayerFactory.get((WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile));
        } finally {
            making(before);
        }
    }

    /** A mod reads a player's file and gives what it finds there to another player. */
    @Test
    void entriesOfAPlayersFile() throws Exception {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var player = new net.minecraft.nbt.CompoundTag();
        player.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        player.putInt("playerGameType", 0);
        var hoe = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HOE);
        hoe.setDamageValue(7);
        var items = new net.minecraft.nbt.ListTag();
        items.add(hoe.save(level.registryAccess()));
        items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 5).save(level.registryAccess()));
        for (int i = 0; i < 2; i++) items.getCompound(i).putByte("Slot", (byte) i);
        player.put("Inventory", items);
        var bytes = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.writeCompressed(player, bytes);
        var read = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(new java.io.ByteArrayInputStream(bytes.toByteArray())).getTagList("Inventory", 10);
        read.getCompoundTagAt(1).setByte("Count", (byte) 3);
        var made = new FakePlayer((WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), profile);
        made.inventory.readFromNBT(read);
        var got = ((net.minecraft.world.entity.player.Player) made.mcc$entity).getInventory();
        assertSame(net.minecraft.world.item.Items.IRON_HOE, got.getItem(0).getItem());
        assertEquals(7, got.getItem(0).getDamageValue());
        assertSame(net.minecraft.world.item.Items.STICK, got.getItem(1).getItem());
        assertEquals(3, got.getItem(1).getCount());
    }

    private static final class Actor extends EntityPlayer {
        Actor(WorldServer world, GameProfile profile) {
            super(world, profile);
        }

        @Override
        public void addChatMessage(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent text) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            return null;
        }
    }

    /** Notes what the player breaks. */
    private static final class Digging extends net.minecraft.server.level.ServerPlayerGameMode {
        List<net.minecraft.core.BlockPos> broken;

        private Digging() {
            super(null);
        }

        @Override
        public boolean destroyBlock(net.minecraft.core.BlockPos pos) {
            broken.add(pos);
            return true;
        }
    }

    /** {@code new EntityPlayerMP(server, world, profile, new ItemInWorldManager(world))}: the constructor makes the player the manager's own. */
    @Test
    void theManagerAModHandsInWorksForThePlayer() throws Exception {
        var digging = Allocated.of(Digging.class);
        digging.broken = new ArrayList<>();
        Allocated.set(digging, net.minecraft.server.level.ServerPlayerGameMode.class, "gameModeForPlayer", net.minecraft.world.level.GameType.ADVENTURE);
        var its = modern(LegacyFakePlayers.Own.class);
        Allocated.set(its, net.minecraft.server.level.ServerPlayer.class, "gameMode", digging);
        var world = (WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var manager = new legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager(world);
        assertEquals(false, manager.tryHarvestBlock(1, 64, 3), "nobody's yet");
        java.util.function.BiFunction<net.minecraft.server.level.ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> own = (l, p) -> its;
        Object before = making(own);
        EntityPlayerMP made;
        try {
            made = new EntityPlayerMP(null, world, profile, manager);
        } finally {
            making(before);
        }
        assertSame(manager, EntityPlayerMP.mcc$get$theItemInWorldManager(made));
        assertEquals(true, manager.tryHarvestBlock(1, 64, 3));
        assertEquals(List.of(new net.minecraft.core.BlockPos(1, 64, 3)), digging.broken);
        assertEquals(2, manager.getGameType().getID());
    }
}
