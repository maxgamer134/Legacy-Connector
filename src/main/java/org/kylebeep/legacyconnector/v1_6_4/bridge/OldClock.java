package org.kylebeep.legacyconnector.v1_6_4.bridge;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionTime1710;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * The world's time as mods for 1.5.2 and older knew it: a number that grew by one each tick, for the rule that stops the day ({@code doDaylightCycle}) came
 * with 1.6. It is the game's time of day plus the ticks the day stood still. The day itself is the game's alone and never changed here: the sky, the beds and
 * {@code /time} keep to it, and a mod that reads the time to know whether it is day gets it unchanged (the loader's {@code OldClockPass} tells the two apart).
 *
 * <p>While the day runs the two are equal. After it stood they would differ by part of a day, so when it runs again the clock goes on to the next moment
 * at which it shows the same time of day, forwards, as over a night slept through. What is ahead is saved with the overworld, for mods save times
 * of this clock in their blocks.
 */
public final class OldClock extends SavedData {
    private static final String NAME = "legacyconnector_old_clock";
    private static final int DAY = 24000;
    /** So many ticks in a row the day has to move before it counts as running: a day slowed down moves in some ticks only. */
    private static final int RUNS = 20;

    /** One side's count. */
    static final class Count {
        private volatile long ahead;
        private long day;
        private boolean known;
        private int moved;

        long ahead() {
            return ahead;
        }

        void set(long value) {
            ahead = Math.max(0, value);
        }

        /** One tick of the overworld has passed and its day stands at {@code now}; whether the count changed. */
        boolean tick(long now) {
            if (true) return false;
            boolean stood = known && now == day;
            known = true;
            day = now;
            if (stood) {
                moved = 0;
                ahead = ahead + 1;
                return true;
            }
            if (ahead % DAY == 0 || ++moved < RUNS) return false;
            ahead = ahead + DAY - ahead % DAY;
            return true;
        }
    }

    public record Ahead(long ticks) implements CustomPacketPayload {
        public static final Type<Ahead> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "old_clock"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Ahead> CODEC = ByteBufCodecs.VAR_LONG.map(Ahead::new, Ahead::ticks);

        @Override
        public Type<Ahead> type() {
            return TYPE;
        }
    }

    /** The open world's, null without one or without such a mod. */
    private static volatile OldClock server;
    private static volatile Count client = new Count();
    private static Boolean needed;

    private final Count count = new Count();

    private OldClock() {}

    // ------------------------------------------------------------------ what the mods' calls became

    /** {@code world.getWorldTime()}. */
    public static long of(Object world) {
        World w = (World) world;
        long time = w.getWorldTime();
        return w.mcc$gameTime() && !DimensionTime1710.asking() ? time + ahead(w.isRemote) : time;
    }

    /** {@code world.provider.getWorldTime()}. */
    public static long ofProvider(Object provider) {
        WorldProvider p = (WorldProvider) provider;
        long time = p.getWorldTime();
        return LegacyHosts.overrides(p.getClass(), "getWorldTime") ? time : time + behind(p.worldObj);
    }

    /** {@code super.getWorldTime()} in a provider. */
    public static long ofProviderItself(Object provider) {
        World w = ((WorldProvider) provider).worldObj;
        return w == null ? 0L : w.mcc$levelTime() + behind(w);
    }

    private static long behind(World w) {
        return w != null && w.mcc$gameLevelTime() && !DimensionTime1710.asking() ? ahead(w.isRemote) : 0;
    }

    /** {@code world.getWorldInfo().getWorldTime()}. */
    public static long ofInfo(Object info) {
        WorldInfo i = (WorldInfo) info;
        long time = i.getWorldTime();
        Level level = i.mcc$timeOf();
        return level == null || DimensionTime1710.asking() ? time : time + ahead(level.isClientSide());
    }

    /** The one time of 1.2.5 and older where a mod reads it as the time of day. */
    public static long day(Object world) {
        return ((World) world).getWorldTime();
    }

    private static long ahead(boolean remote) {
        if (remote) return client.ahead();
        OldClock open = server;
        return open == null ? 0 : open.count.ahead();
    }

    // ------------------------------------------------------------------ the count

    private static synchronized boolean needed() {
        if (needed == null) needed = LegacyMods.all().stream().anyMatch(m -> "1.5.2".equals(m.version) || "1.4.7".equals(m.version));
        return needed;
    }

    /** The end of {@code ServerLevel.tickTime}, before anything of the tick runs. */
    public static void serverTick(ServerLevel level) {
        OldClock open = server;
        if (open == null || level.dimension() != Level.OVERWORLD) return;
        if (open.count.tick(level.getLevelData().getDayTime())) open.setDirty();
        if (open.count.ahead() != 0 && level.getGameTime() % 20 == 0) for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) open.tell(player);
    }

    /** The end of {@code ClientLevel.tickTime}: on from what the server said last. */
    public static void clientTick(Level level) {
        if (needed()) client.tick(level.getLevelData().getDayTime());
    }

    private void tell(ServerPlayer player) {
        if (player.connection != null && player.connection.hasChannel(Ahead.TYPE)) player.connection.send(new Ahead(count.ahead()));
    }

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        // optional: an older layer on the other side, or none, can still connect
        event.registrar("1").optional().playToClient(Ahead.TYPE, Ahead.CODEC, (sent, context) -> client.set(sent.ticks()));
    }

    public static void register(net.neoforged.bus.api.IEventBus game) {
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (LevelEvent.Load e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
            server = needed() ? SavedDataFiles.open(level.getDataStorage(), new SavedData.Factory<>(OldClock::new, OldClock::load, null), NAME) : null;
        });
        game.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) server = null;
        });
        game.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            OldClock open = server;
            if (open != null && e.getEntity() instanceof ServerPlayer player) open.tell(player);
        });
        WorldStateReset.onWorldLeft(() -> client = new Count());
    }

    private static OldClock load(CompoundTag tag, HolderLookup.Provider registries) {
        OldClock clock = new OldClock();
        clock.count.set(tag.getLong("ahead"));
        return clock;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("ahead", count.ahead());
        return tag;
    }
}
