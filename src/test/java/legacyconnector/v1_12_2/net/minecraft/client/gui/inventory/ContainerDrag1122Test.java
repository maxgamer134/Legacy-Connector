package legacyconnector.v1_12_2.net.minecraft.client.gui.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** 1.12.2's GuiContainer: the drag split kinds, what stays on the cursor, and the slot held in touchscreen mode. */
class ContainerDrag1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static GuiContainer screen(Container container) {
        return new GuiContainer(container) {
            @Override
            public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
            }
        };
    }

    /** A game whose player carries ten cobblestone. */
    private static void carryTen(RunningGame game) throws ReflectiveOperationException {
        ChestMenu menu = Allocated.of(ChestMenu.class);
        Allocated.set(menu, AbstractContainerMenu.class, "carried", new ItemStack(Items.COBBLESTONE, 10));
        LocalPlayer player = Allocated.of(LocalPlayer.class);
        Allocated.set(player, net.minecraft.world.entity.player.Player.class, "containerMenu", menu);
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "player", player);
    }

    private static List<Slot> slots(InventoryBasic inventory, int n) {
        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < n; i++) slots.add(new Slot(inventory, i, 0, 0));
        return slots;
    }

    /** 1.12: left drag is kind 0, right drag 1, the pick button 2. */
    @Test
    void theDragKeepsItsKind() throws Exception {
        try (RunningGame game = new RunningGame()) {
            GuiContainer screen = screen(null);
            for (int kind : new int[] {2, 0, 1}) {
                screen.mcc$setDragSplitting(true, List.of(), kind);
                assertEquals(kind, screen.dragSplittingLimit);
            }
        }
    }

    @Test
    void anEvenDragLeavesTheRemainderOnTheCursor() throws Exception {
        try (RunningGame game = new RunningGame()) {
            carryTen(game);
            GuiContainer screen = screen(null);
            screen.mcc$setDragSplitting(true, slots(new InventoryBasic("test", false, 3), 3), 0);
            assertEquals(1, screen.dragSplittingRemnant);
        }
    }

    @Test
    void aOneEachDragLeavesAllButOnePerSlot() throws Exception {
        try (RunningGame game = new RunningGame()) {
            carryTen(game);
            GuiContainer screen = screen(null);
            screen.mcc$setDragSplitting(true, slots(new InventoryBasic("test", false, 3), 3), 1);
            assertEquals(7, screen.dragSplittingRemnant);
        }
    }

    @Test
    void aNearlyFullSlotTakesOnlyWhatFits() throws Exception {
        try (RunningGame game = new RunningGame()) {
            carryTen(game);
            InventoryBasic inventory = new InventoryBasic("test", false, 1);
            inventory.setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.COBBLESTONE, 63)));
            GuiContainer screen = screen(null);
            screen.mcc$setDragSplitting(true, slots(inventory, 1), 0);
            assertEquals(9, screen.dragSplittingRemnant);
        }
    }

    @Test
    void thePickButtonDragShowsAFullStack() throws Exception {
        try (RunningGame game = new RunningGame()) {
            carryTen(game);
            GuiContainer screen = screen(null);
            screen.mcc$setDragSplitting(true, slots(new InventoryBasic("test", false, 3), 3), 2);
            assertEquals(64, screen.dragSplittingRemnant);
        }
    }

    /** A reflective read of the field sees the slot the screen on show holds. */
    @Test
    void theClickedSlotIsTheContainersSlotAtThatPlace() throws Exception {
        Container container = new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        List<Slot> own = slots(new InventoryBasic("test", false, 2), 2);
        container.inventorySlots.addAll(own);
        var held = new net.minecraft.world.inventory.Slot(new net.minecraft.world.SimpleContainer(1), 0, 0, 0);
        held.index = 1;
        var modern = Allocated.of(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
        Allocated.set(modern, net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class, "clickedSlot", held);
        GuiContainer screen = screen(container);
        screen.mcc$attach(new GuiContainer.Host() {
            @Override
            public void mcc$renderContainer(int mouseX, int mouseY, float partialTicks) {
            }

            @Override
            public void mcc$renderTooltip(int mouseX, int mouseY) {
            }

            @Override
            public Slot mcc$hoveredSlot() {
                return null;
            }

            @Override
            public net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> mcc$containerScreen() {
                return modern;
            }
        });
        var field = GuiContainer.class.getDeclaredField("clickedSlot");
        field.setAccessible(true);
        screen.mcc$beforeFieldRead(field);
        assertSame(own.get(1), field.get(screen));
    }
}
