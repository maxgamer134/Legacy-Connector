package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C02PacketUseEntity;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C03PacketPlayer;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C07PacketPlayerDigging;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C09PacketHeldItemChange;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C0BPacketEntityAction;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C0CPacketInput;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C0DPacketCloseWindow;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_6_4.bridge.HandlerOverrides164;

/**
 * 1.7.10's form of {@link HandlerOverrides164}: a mod's own subclass of the player's connection handler ({@code player.playerNetServerHandler}) that
 * overrides a packet method gets the 1.7.10 packet, and its {@code super} call runs the host's handling. Mods change the reach of digging, placing and
 * attacking there, time attacks by the weapon, or notice that the player moved. Tracking and dispatch are shared.
 * <p>
 * Not dispatched: what no 1.7.10 class of ours stands for (arm swing, enchanting, abilities), window clicks, creative slots, chat and custom payloads,
 * and what a 1.7.10 client never sent (the off hand, the clicked point of an entity).
 */
public final class HandlerOverrides1710 {
    private HandlerOverrides1710() {}

    /** The handler methods the host dispatches. */
    enum Method {
        MOVE("processPlayer", C03PacketPlayer.class),
        PLACE("processPlayerBlockPlacement", C08PacketPlayerBlockPlacement.class),
        DIG("processPlayerDigging", C07PacketPlayerDigging.class),
        HELD_SLOT("processHeldItemChange", C09PacketHeldItemChange.class),
        ENTITY_ACTION("processEntityAction", C0BPacketEntityAction.class),
        USE_ENTITY("processUseEntity", C02PacketUseEntity.class),
        CLIENT_STATUS("processClientStatus", C16PacketClientStatus.class),
        CLOSE_WINDOW("processCloseWindow", C0DPacketCloseWindow.class),
        INPUT("processInput", C0CPacketInput.class);

        final String name;
        final Class<?> packet;

        Method(String name, Class<?> packet) {
            this.name = name;
            this.packet = packet;
        }
    }

    private static final ClassValue<Set<Method>> OVERRIDDEN = new ClassValue<>() {
        @Override
        protected Set<Method> computeValue(Class<?> type) {
            var out = EnumSet.noneOf(Method.class);
            for (Method m : Method.values()) {
                try {
                    if (Declared.publicMethod(type, m.name, m.packet).getDeclaringClass() != NetHandlerPlayServer.class) out.add(m);
                } catch (NoSuchMethodException | LinkageError e) {
                    // not there: not overridden
                }
            }
            return Collections.unmodifiableSet(out);
        }
    };

    static boolean overrides(Class<?> type, Method method) {
        return OVERRIDDEN.get(type).contains(method);
    }

    /** Whether a handler class overrides any packet method the host dispatches. */
    public static boolean overridesAny(Class<?> type) {
        return !OVERRIDDEN.get(type).isEmpty();
    }

    /** True when the handler's override took the packet: {@code host}, the host's handling, ran inside its super call or not at all. */
    public static boolean take(ServerPlayer player, NetHandlerPlayServer handler, Object modern, Runnable host) {
        Method method = methodOf(modern);
        if (method == null || !overrides(handler.getClass(), method)) return false;
        Object legacy = legacyOf(player, handler, modern);
        if (legacy == null) return false;
        HandlerOverrides164.dispatch(legacy, host, () -> invoke(handler, method, legacy));
        return true;
    }

    /** The method that gets a modern packet, or null. */
    static Method methodOf(Object modern) {
        if (modern instanceof ServerboundMovePlayerPacket) return Method.MOVE;
        if (modern instanceof ServerboundUseItemPacket || modern instanceof ServerboundUseItemOnPacket) return Method.PLACE;
        if (modern instanceof ServerboundPlayerActionPacket) return Method.DIG;
        if (modern instanceof ServerboundSetCarriedItemPacket) return Method.HELD_SLOT;
        if (modern instanceof ServerboundPlayerCommandPacket) return Method.ENTITY_ACTION;
        if (modern instanceof ServerboundInteractPacket) return Method.USE_ENTITY;
        if (modern instanceof ServerboundClientCommandPacket) return Method.CLIENT_STATUS;
        if (modern instanceof ServerboundContainerClosePacket) return Method.CLOSE_WINDOW;
        if (modern instanceof ServerboundPlayerInputPacket) return Method.INPUT;
        return null;
    }

    /** The packet a 1.7.10 client would have sent in place of a modern one, or null when it had none for it. */
    static Object legacyOf(ServerPlayer player, NetHandlerPlayServer handler, Object modern) {
        if (modern instanceof ServerboundMovePlayerPacket p) {
            boolean ground = p.isOnGround();
            if (!p.hasPosition()) return p.hasRotation() ? new C03PacketPlayer.C05PacketPlayerLook(p.getYRot(0F), p.getXRot(0F), ground) : new C03PacketPlayer(ground);
            double x = p.getX(0D), y = p.getY(0D), z = p.getZ(0D);
            // the stance was the player's own height value, 1.62 above the feet
            return p.hasRotation() ? new C03PacketPlayer.C06PacketPlayerPosLook(x, y, y + 1.62D, z, p.getYRot(0F), p.getXRot(0F), ground)
                    : new C03PacketPlayer.C04PacketPlayerPosition(x, y, y + 1.62D, z, ground);
        }
        if (modern instanceof ServerboundUseItemPacket p) {
            if (p.getHand() != InteractionHand.MAIN_HAND) return null;
            return new C08PacketPlayerBlockPlacement(-1, -1, -1, 255, held(handler), 0F, 0F, 0F);
        }
        if (modern instanceof ServerboundUseItemOnPacket p) {
            if (p.getHand() != InteractionHand.MAIN_HAND) return null;
            var hit = p.getHitResult();
            var pos = hit.getBlockPos();
            var at = hit.getLocation();
            return new C08PacketPlayerBlockPlacement(pos.getX(), pos.getY(), pos.getZ(), hit.getDirection().get3DDataValue(), held(handler),
                    (float) (at.x - pos.getX()), (float) (at.y - pos.getY()), (float) (at.z - pos.getZ()));
        }
        if (modern instanceof ServerboundPlayerActionPacket p) {
            int status = HandlerOverrides164.digStatus(p.getAction());
            if (status < 0) return null;
            // dropping and releasing the use key carried no block (0, 0, 0; face 0, release 255)
            if (status >= 3) return new C07PacketPlayerDigging(status, 0, 0, 0, status == 5 ? 255 : 0);
            var pos = p.getPos();
            return new C07PacketPlayerDigging(status, pos.getX(), pos.getY(), pos.getZ(), p.getDirection().get3DDataValue());
        }
        if (modern instanceof ServerboundSetCarriedItemPacket p) return new C09PacketHeldItemChange(p.getSlot());
        if (modern instanceof ServerboundPlayerCommandPacket p) {
            int state = HandlerOverrides164.actionState(p.getAction());
            return state < 0 ? null : new C0BPacketEntityAction(handler.playerEntity, state, state == 6 ? p.getData() : 0);
        }
        if (modern instanceof ServerboundInteractPacket p) {
            var target = p.getTarget(player.level());
            int click = target == null ? -1 : HandlerOverrides164.click(p);
            return click < 0 ? null : new C02PacketUseEntity(EntityBridge.wrap(target), click == 1 ? C02PacketUseEntity.Action.ATTACK : C02PacketUseEntity.Action.INTERACT);
        }
        if (modern instanceof ServerboundClientCommandPacket p) {
            return new C16PacketClientStatus(p.getAction() == ServerboundClientCommandPacket.Action.PERFORM_RESPAWN
                    ? C16PacketClientStatus.EnumState.PERFORM_RESPAWN : C16PacketClientStatus.EnumState.REQUEST_STATS);
        }
        if (modern instanceof ServerboundContainerClosePacket p) return new C0DPacketCloseWindow(p.getContainerId());
        if (modern instanceof ServerboundPlayerInputPacket p) return new C0CPacketInput(p.getXxa(), p.getZza(), p.isJumping(), p.isShiftKeyDown());
        return null;
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack held(NetHandlerPlayServer handler) {
        return handler.playerEntity == null ? null : handler.playerEntity.getCurrentEquippedItem();
    }

    private static void invoke(NetHandlerPlayServer handler, Method method, Object legacy) {
        switch (method) {
            case MOVE -> handler.processPlayer((C03PacketPlayer) legacy);
            case PLACE -> handler.processPlayerBlockPlacement((C08PacketPlayerBlockPlacement) legacy);
            case DIG -> handler.processPlayerDigging((C07PacketPlayerDigging) legacy);
            case HELD_SLOT -> handler.processHeldItemChange((C09PacketHeldItemChange) legacy);
            case ENTITY_ACTION -> handler.processEntityAction((C0BPacketEntityAction) legacy);
            case USE_ENTITY -> handler.processUseEntity((C02PacketUseEntity) legacy);
            case CLIENT_STATUS -> handler.processClientStatus((C16PacketClientStatus) legacy);
            case CLOSE_WINDOW -> handler.processCloseWindow((C0DPacketCloseWindow) legacy);
            case INPUT -> handler.processInput((C0CPacketInput) legacy);
        }
    }
}
