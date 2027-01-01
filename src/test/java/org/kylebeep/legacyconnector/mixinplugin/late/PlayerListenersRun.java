package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OldMenuCalls;

/** Asks a 1.16.5 mod's calls about the menu of a server's player whose classes are the class path's: what the mod finds, and what is sent to the client. */
public final class PlayerListenersRun {
    private PlayerListenersRun() {}

    private static final List<String> SENT = new ArrayList<>();

    private static final class Connection extends ServerGamePacketListenerImpl {
        private Connection() {
            super(null, null, null, null);
        }

        @Override
        public boolean hasChannel(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
            return false;
        }

        @Override
        public void send(Packet<?> packet) {
            SENT.add(switch (packet) {
                case ClientboundContainerSetDataPacket d -> "number " + d.getId() + "=" + d.getValue();
                case ClientboundContainerSetSlotPacket s -> "slot " + s.getSlot();
                default -> packet.getClass().getSimpleName().replace("ClientboundContainerSet", "").replace("Packet", "");
            });
        }
    }

    private static final class Menu extends AbstractContainerMenu {
        Object added;

        Menu() {
            super(null, 7);
            SimpleContainer items = new SimpleContainer(new ItemStack(Items.APPLE, 3), ItemStack.EMPTY);
            addSlot(new Slot(items, 0, 0, 0));
            addSlot(new ResultSlot(null, null, items, 1, 0, 0));
        }

        @Override
        public void addSlotListener(ContainerListener listener) {
            added = listener;
            super.addSlotListener(listener);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private interface Call {
        void run() throws Throwable;
    }

    private static void say(String name, Call call) {
        SENT.clear();
        try {
            call.run();
            System.out.println(name + " " + SENT);
        } catch (Throwable t) {
            System.out.println(name + " " + t.getClass().getSimpleName());
        }
    }

    private static Object inner(ServerPlayer player, int number) throws Exception {
        var c = Class.forName(ServerPlayer.class.getName() + "$" + number).getDeclaredConstructor(ServerPlayer.class);
        c.setAccessible(true);
        return c.newInstance(player);
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        ServerPlayer player = Allocated.of(ServerPlayer.class);
        Allocated.set(player, ServerPlayer.class, "connection", Allocated.of(Connection.class));
        Allocated.set(player, ServerPlayer.class, "containerSynchronizer", inner(player, 1));
        Allocated.set(player, ServerPlayer.class, "containerListener", inner(player, 2));

        Menu opened = new Menu();
        player.initMenu(opened);
        say("the menu finds its player " + (player(opened.added) == player), () -> {});
        say("another listener is no player " + (player(Allocated.of(Menu.class)) == null), () -> {});
        say("number", () -> OldMenuCalls.number(opened.added, opened));
        say("slot", () -> OldMenuCalls.slot(opened.added, opened, 0));
        say("result slot", () -> OldMenuCalls.slot(opened.added, opened, 1));
        say("opened by hand", () -> OldMenuCalls.add(player, new Menu()));
        AbstractContainerMenu own = OldMenuCalls.menu(), byHand = OldMenuCalls.menu();
        say("a menu of two classes", () -> player.initMenu(own));
        heard();
        say("such a menu by hand", () -> OldMenuCalls.add(player, byHand));
        heard();
        say("no longer heard", () -> OldMenuCalls.remove(player, byHand));
        heard();
        System.exit(0);
    }

    private static void heard() {
        System.out.println("heard " + OldMenuCalls.HEARD);
        OldMenuCalls.HEARD.clear();
    }

    private static Object player(Object listener) {
        try {
            return OldMenuCalls.player(listener);
        } catch (Throwable t) {
            return t;
        }
    }
}
