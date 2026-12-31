package legacyconnector.v1_12_2.net.minecraft.client.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.audio.ISound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChunkData;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomSound;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRespawn;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.scores.Scoreboard;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's client network handler and tab list entries. */
class ClientNetworkAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Handles extends ClientPacketListener {
        List<Object> handled;

        private Handles() {
            super(null, null, null);
        }

        @Override
        public void handleLevelChunkWithLight(ClientboundLevelChunkWithLightPacket packet) {
            handled.add(packet);
        }

        @Override
        public void handleRespawn(ClientboundRespawnPacket packet) {
            handled.add(packet);
        }
    }

    private static Handles connected(RunningGame game) throws ReflectiveOperationException {
        var handles = Allocated.of(Handles.class);
        handles.handled = new ArrayList<>();
        var player = Allocated.of(LocalPlayer.class);
        Allocated.set(player, LocalPlayer.class, "connection", handles);
        game.minecraft.player = player;
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameThread", Thread.currentThread());
        return handles;
    }

    /** 1.12.2: a chunk packet handed to the handler is taken over by the client. */
    @Test
    void aChunkPacketReachesTheClient() throws Exception {
        try (var game = new RunningGame()) {
            var handles = connected(game);
            var sent = Allocated.of(ClientboundLevelChunkWithLightPacket.class);
            NetHandlerPlayClient.mcc$INSTANCE.handleChunkData(new SPacketChunkData() {
                @Override
                public Packet<?> mcc$modern() {
                    return sent;
                }
            });
            assertEquals(1, handles.handled.size());
            assertSame(sent, handles.handled.get(0));
        }
    }

    /** 1.12.2: the respawn packet gives the player's world and game mode. */
    @Test
    void aRespawnPacketReachesTheClient() throws Exception {
        try (var game = new RunningGame()) {
            var handles = connected(game);
            var level = Allocated.of(ClientLevel.class);
            Holder<DimensionType> type = Holder.direct(null);
            Allocated.set(level, Level.class, "dimensionTypeRegistration", type);
            Allocated.set(level, Level.class, "dimension", Level.OVERWORLD);
            game.minecraft.level = level;
            NetHandlerPlayClient.mcc$INSTANCE.handleRespawn(new SPacketRespawn(0, EnumDifficulty.NORMAL, WorldType.FLAT, GameType.CREATIVE));
            assertEquals(1, handles.handled.size());
            var sent = (ClientboundRespawnPacket) handles.handled.get(0);
            assertEquals(Level.OVERWORLD, sent.commonPlayerSpawnInfo().dimension());
            assertEquals(net.minecraft.world.level.GameType.CREATIVE, sent.commonPlayerSpawnInfo().gameType());
            assertTrue(sent.commonPlayerSpawnInfo().isFlat());
        }
    }

    /** 1.12.2 plays the named sound at the packet's place, category, volume and pitch. */
    @Test
    void aCustomSoundPacketPlays() throws Exception {
        try (var game = new RunningGame()) {
            connected(game);
            List<ISound> played = new ArrayList<>();
            var client = Minecraft.getMinecraft();
            Minecraft.mcc$set$soundHandler(client, new SoundHandler() {
                @Override
                public void playSound(ISound sound) {
                    played.add(sound);
                }
            });
            try {
                NetHandlerPlayClient.mcc$INSTANCE.handleCustomSound(new SPacketCustomSound("test:ping", SoundCategory.BLOCKS, 1.5D, 64.0D, -2.25D, 0.5F, 1.25F));
            } finally {
                Minecraft.mcc$set$soundHandler(client, null);
            }
            assertEquals(1, played.size());
            var sound = played.get(0);
            assertEquals(new ResourceLocation("test", "ping"), sound.getSoundLocation());
            assertEquals(SoundCategory.BLOCKS, sound.getCategory());
            assertEquals(0.5F, sound.getVolume());
            assertEquals(1.25F, sound.getPitch());
            assertEquals(1.5F, sound.getXPosF());
            assertEquals(64.0F, sound.getYPosF());
            assertEquals(-2.25F, sound.getZPosF());
        }
    }

    /** 1.12.2: a number only the tab list's drawing sets; 0 at first. */
    @Test
    void theShownHealthIsKept() {
        var info = new NetworkPlayerInfo(new GameProfile(new UUID(1, 1), "A"));
        assertEquals(0, info.getDisplayHealth());
        info.setDisplayHealth(17);
        assertEquals(17, info.getDisplayHealth());
    }

    /** 1.12.2 asks the client's scoreboard for the team of the profile's name. */
    @Test
    void theTeamIsTheScoreboards() throws Exception {
        try (var game = new RunningGame()) {
            var level = Allocated.of(ClientLevel.class);
            var board = new Scoreboard();
            var connection = Allocated.of(ClientPacketListener.class);
            Allocated.set(connection, ClientPacketListener.class, "scoreboard", board);
            Allocated.set(level, ClientLevel.class, "connection", connection);
            game.minecraft.level = level;
            var modern = Allocated.of(PlayerInfo.class);
            Allocated.set(modern, PlayerInfo.class, "profile", new GameProfile(new UUID(1, 2), "Runner"));
            var info = NetworkPlayerInfo.mcc$of(modern);
            assertNull(info.getPlayerTeam());
            board.addPlayerToTeam("Runner", board.addPlayerTeam("red"));
            assertEquals("red", info.getPlayerTeam().getName());
        }
    }

    /** 1.12.2's getSkinType answers the private field skinType once it holds something; skin mods write it by reflection. */
    @Test
    void aWrittenSkinTypeIsTheSkinType() throws Exception {
        var modern = Allocated.of(PlayerInfo.class);
        Allocated.set(modern, PlayerInfo.class, "profile", new GameProfile(new UUID(1, 3), "Walker"));
        var wide = new PlayerSkin(net.minecraft.resources.ResourceLocation.parse("test:skin"), null, null, null, PlayerSkin.Model.WIDE, false);
        Allocated.set(modern, PlayerInfo.class, "skinLookup", (Supplier<PlayerSkin>) () -> wide);
        var info = NetworkPlayerInfo.mcc$of(modern);
        assertEquals("default", info.getSkinType());
        try {
            // the accessor the loader sends a mod's field write to, once there is one
            NetworkPlayerInfo.class.getMethod("mcc$set$skinType", NetworkPlayerInfo.class, String.class).invoke(null, info, "slim");
        } catch (NoSuchMethodException e) {
            var field = NetworkPlayerInfo.class.getDeclaredField("skinType");
            field.setAccessible(true);
            field.set(info, "slim");
        }
        assertEquals("slim", info.getSkinType());
    }
}
