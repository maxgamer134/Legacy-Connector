package org.kylebeep.legacyconnector.v1_13_2.migrate;

import io.netty.buffer.Unpooled;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client half of {@link Menus1132}: the screen a mod's {@code GUIFACTORY} makes brings its own container, which becomes the opened menu. */
public final class ClientMenus1132 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.13.2");
    /** Screens made for a menu that is being opened, until {@link #screenFor} hands them out. */
    private static final Map<AbstractContainerMenu, Screen> MADE = Collections.synchronizedMap(new WeakHashMap<>());

    private ClientMenus1132() {}

    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        if (Menus1132.layerType() != null) event.register(Menus1132.layerType(), ClientMenus1132::screenFor);
    }

    static AbstractContainerMenu menu(int id, Inventory inventory, FriendlyByteBuf buf) {
        Identifier guiId = Identifier.parse(buf.readUtf());
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.copiedBuffer(buf.readSlice(buf.readableBytes())));
        Function<OpenContainer1132, Object> factory = Menus1132.guiFactory(guiId.getNamespace());
        Object screen = null;
        if (factory == null) LOG.warn("No GUIFACTORY of {} for the container {}", guiId.getNamespace(), guiId);
        else screen = Menus1132.opening(id, () -> factory.apply(new OpenContainer1132(guiId, id, data)));
        AbstractContainerMenu menu = screen instanceof AbstractContainerScreen<?> container ? container.getMenu() : new NoMenu(id);
        if (screen instanceof Screen made) MADE.put(menu, made);
        return menu;
    }

    @SuppressWarnings("unchecked")
    private static AbstractContainerScreen<AbstractContainerMenu> screenFor(AbstractContainerMenu menu, Inventory inventory, Component title) {
        Screen made = MADE.remove(menu);
        if (made instanceof AbstractContainerScreen<?> container) return (AbstractContainerScreen<AbstractContainerMenu>) container;
        return new NoScreen(menu, inventory, title, made);
    }

    /** The menu under a screen without slots, or when the mod made no screen. */
    private static final class NoMenu extends AbstractContainerMenu {
        NoMenu(int id) {
            super(Menus1132.layerType(), id);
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

    /** Shows the mod's screen without slots in its place, or closes the container when there is none. */
    private static final class NoScreen extends AbstractContainerScreen<AbstractContainerMenu> {
        private final Screen next;
        private boolean shown;

        NoScreen(AbstractContainerMenu menu, Inventory inventory, Component title, Screen next) {
            super(menu, inventory, title);
            this.next = next;
        }

        @Override
        protected void init() {
            Minecraft mc = Minecraft.getInstance();
            mc.schedule(() -> {
                if (mc.screen != this) return;
                // shown again: the way back of a screen that noted, as it was set up, which one was open; that closes the container as Escape does
                if (next != null && !shown) {
                    shown = true;
                    mc.setScreen(next);
                } else if (mc.player != null) {
                    mc.player.closeContainer();
                }
            });
        }

        @Override
        protected void renderBg(GuiGraphicsExtractor graphics, float partialTick, int mouseX, int mouseY) {}
    }
}
