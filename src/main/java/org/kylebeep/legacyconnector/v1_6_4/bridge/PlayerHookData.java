package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * What the player hook API's add-ons ({@link PlayerHooks}) get outside the player's own methods: their part of the player's saved data and the mining speed.
 *
 * <p>Both are the server's now. In 1.0 to 1.2.5 single player had one player object, so the client add-ons of such mods ({@link Mc125Host#singleWorld}) are asked on the
 * integrated server too; those of later versions, whose client never saved a player, are not.
 */
final class PlayerHookData {
    private PlayerHookData() {}

    /** In the player's persistent data: what the add-ons wrote. */
    private static final String KEY = "legacyconnector:player_hooks";

    static void listen() {
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(Client::forget);
        IEventBus bus = NeoForge.EVENT_BUS;
        // right before the player is written: an autosave writes the player files before LevelEvent.Save, which left each file one save behind
        org.kylebeep.legacyconnector.core.EntityLegacyData.keep(entity -> {
            if (entity instanceof Player player) save(player);
        }, entity -> {});
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> {
            if (FMLEnvironment.dist.isClient()) Client.forget();
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (e.getEntity().level().isClientSide()) return;
            if (e.getEntity() instanceof ServerPlayer dead) tell(dead, PlayerHooks.DEATH, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(e.getSource()));
            if (e.getSource().getEntity() instanceof ServerPlayer killer && killer != e.getEntity()
                    && EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase killed) tell(killer, PlayerHooks.KILL, killed);
        });
        // back from the End: another player object that goes on with the data
        bus.addListener((PlayerEvent.Clone e) -> {
            CompoundTag before = e.getOriginal().getPersistentData();
            if (!e.isWasDeath() && before.contains(KEY, 10)) e.getEntity().getPersistentData().put(KEY, before.getCompound(KEY).copy());
        });
        bus.addListener((PlayerEvent.BreakSpeed e) -> {
            List<Object> all = asked(e.getEntity());
            if (PlayerHooks.hasSpeed(all)) e.setNewSpeed(PlayerHooks.speed(all, BlockBridge.legacyBlock(e.getState()), e.getNewSpeed()));
        });
    }

    private static void tell(ServerPlayer player, String hook, Object argument) {
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer || !PlayerHooks.any(PlayerHooks.Side.SERVER)
                || !(EntityBridge.wrap(player) instanceof EntityPlayer view)) return;
        PlayerHooks.ensure(PlayerHooks.Side.SERVER, view);
        PlayerHooks.named(asked(player), hook, argument, () -> null);
    }

    /** The add-ons that decide for this player object. */
    private static List<Object> asked(Player player) {
        if (!(EntityBridge.existing(player) instanceof EntityPlayer view)) return List.of();
        List<Object> all = new ArrayList<>(PlayerHooks.made(view).values());
        if (player instanceof ServerPlayer sp && FMLEnvironment.dist.isClient()) all.addAll(Client.of(sp));
        return all;
    }

    private static void save(Player player) {
        if (!(player instanceof ServerPlayer)) return;
        List<Object> all = asked(player);
        if (all.isEmpty()) return;
        NBTTagCompound tag = new NBTTagCompound();
        PlayerHooks.write(all, tag);
        if (!tag.hasNoTags()) player.getPersistentData().put(KEY, tag.mcc$modern());
    }

    private static NBTTagCompound saved(ServerPlayer player) {
        return new NBTTagCompound(player.getPersistentData().getCompound(KEY).copy());
    }

    /** The add-ons' objects of a player object were made. */
    static void created(PlayerHooks.Side side, EntityPlayer player) {
        if (side == PlayerHooks.Side.CLIENT) Client.created((EntityPlayerSP) player);
        else if (player.mcc$entity instanceof ServerPlayer sp && sp.getPersistentData().contains(KEY, 10)) PlayerHooks.read(new ArrayList<>(PlayerHooks.made(player).values()), saved(sp));
    }

    /** The local player's part; never loaded on a dedicated server. */
    static final class Client {
        private Client() {}

        /** The client's player object of last, on the connection it was made for. */
        private static volatile EntityPlayerSP last;
        /** The connection whose saved data the add-ons have read: before that they must not write. */
        private static volatile Object loaded;

        private static Object connection(EntityPlayerSP player) {
            return player != null && player.mcc$entity instanceof LocalPlayer local ? local.connection : null;
        }

        private static Map<String, Object> singleWorld(EntityPlayerSP player) {
            Map<String, Object> out = new LinkedHashMap<>(PlayerHooks.made(player));
            out.values().removeIf(base -> !Mc125Host.singleWorld(base));
            return out;
        }

        /** 1.0 to 1.2.5 moved one player object between dimensions; the modern client makes a new one: the add-ons go on with it. A death ended the object then too. */
        static Map<String, Object> carried(EntityPlayerSP player) {
            EntityPlayerSP before = last;
            last = player;
            Object connection = connection(player);
            if (before == null || before == player || connection == null || connection(before) != connection) return Map.of();
            return ((LocalPlayer) before.mcc$entity).isDeadOrDying() ? Map.of() : singleWorld(before);
        }

        static void created(EntityPlayerSP player) {
            Object connection = connection(player);
            var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
            if (connection == null || connection == loaded || server == null) return;
            // on the server's thread, where such a mod's world is not remote and its save folder is known
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(player.mcc$entity.getUUID());
                if (sp == null || connection == loaded) return;
                PlayerHooks.read(new ArrayList<>(singleWorld(player).values()), saved(sp));
                loaded = connection;
            });
        }

        /** The client add-ons that decide for the server's object of the player at this computer. */
        static java.util.Collection<Object> of(ServerPlayer sp) {
            EntityPlayerSP player = last;
            if (player == null || loaded == null || connection(player) != loaded || !sp.server.isSingleplayerOwner(sp.getGameProfile())
                    || !player.mcc$entity.getUUID().equals(sp.getUUID())) return List.of();
            return singleWorld(player).values();
        }

        static void forget() {
            last = null;
            loaded = null;
        }
    }
}
