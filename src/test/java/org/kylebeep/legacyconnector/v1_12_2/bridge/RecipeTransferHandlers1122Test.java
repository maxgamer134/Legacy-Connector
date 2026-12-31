package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mezz.jei.Internal;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import legacyconnector.v1_12_2.mezz.jei.config.ServerInfo;
import legacyconnector.v1_12_2.mezz.jei.transfer.BasicRecipeTransferInfo;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host;
import org.kylebeep.legacyconnector.compat.jei.Jei1122HostTest;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;

/** JEI 4's (1.12.2) transfer handlers: which one a container has, what the basic one says and what it sends. */
class RecipeTransferHandlers1122Test {
    /** A result, two inputs and four slots of the player's. */
    public static class Machine extends Container {
        final InventoryBasic items = new InventoryBasic("machine", false, 7);

        public Machine() {
            for (int i = 0; i < 7; i++) addSlotToContainer(new Slot(items, i, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    public static class Better extends Machine {}

    private final List<LegacyPayload> sent = new ArrayList<>();
    private java.util.function.Consumer<LegacyPayload> sender;
    private Jei1122HostTest.Host host;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Jei1122HostTest.internals();
    }

    @BeforeEach
    void start() {
        host = new Jei1122HostTest.Host();
        sender = RecipeTransfer1122.sender;
        RecipeTransfer1122.sender = sent::add;
        ServerInfo.mcc$connected = true;
    }

    @AfterEach
    void end() {
        RecipeTransfer1122.sender = sender;
        ServerInfo.mcc$connected = false;
    }

    private static IRecipeTransferHandler<Machine> own(Class<? extends Machine> container) {
        return new IRecipeTransferHandler<>() {
            @SuppressWarnings("unchecked")
            @Override
            public Class<Machine> getContainerClass() {
                return (Class<Machine>) container;
            }

            @Override
            public IRecipeTransferError transferRecipe(Machine machine, IRecipeLayout layout, EntityPlayer player, boolean max, boolean move) {
                return null;
            }
        };
    }

    private static Object of(List<Jei1122Transfer.Entry> entries, Container container, String uid) {
        var found = Jei1122Transfer.find(entries, container, uid);
        return found instanceof Jei1122Transfer.Handler h ? h.handler() : found;
    }

    @Test
    void theLastRegistrationForJustThatContainerWinsAndOneForAllComesAfter() {
        var first = own(Machine.class);
        var last = own(Machine.class);
        var all = own(Machine.class);
        List<Jei1122Transfer.Entry> entries = new ArrayList<>();
        entries.add(new Jei1122Transfer.Handler(first, "mod.a"));
        entries.add(new Jei1122Transfer.Handler(last, "mod.a"));
        assertSame(last, of(entries, new Machine(), "mod.a"));
        assertNull(of(entries, new Better(), "mod.a"), "not for a container that extends it");
        assertNull(of(entries, new Machine(), "mod.b"));
        entries.add(new Jei1122Transfer.Handler(all, "universal recipe transfer handler"));
        assertSame(all, of(entries, new Machine(), "mod.b"));
        assertSame(all, of(entries, new Machine(), "minecraft.crafting"));
        assertSame(last, of(entries, new Machine(), "mod.a"));
    }

    private IRecipeTransferError move(Machine machine, boolean transfer) {
        var info = new BasicRecipeTransferInfo<>(Machine.class, "mod.folded", 1, 2, 3, 4);
        var handler = new legacyconnector.v1_12_2.mezz.jei.transfer.BasicRecipeTransferHandler<>(Internal.getStackHelper(),
                Jei1122HostTest.internals(), info);
        var layout = host.folded().layoutOf(new Jei1122Host.Recipe(new Jei1122HostTest.Folded(), host.folded()), null);
        return handler.transferRecipe(machine, layout, null, false, transfer);
    }

    @Test
    void theBasicHandlerNamesWhatIsMissing() {
        var error = move(new Machine(), false);
        assertNotNull(error);
        assertEquals(IRecipeTransferError.Type.USER_FACING, error.getType());
        assertEquals(List.of(0), List.copyOf(((Jei1122Transfer.Error) error).slots()));
    }

    @Test
    void theBasicHandlerAsksTheServerToMoveTheItems() throws Exception {
        var machine = new Machine();
        machine.items.setInventorySlotContents(5, new ItemStack(Items.APPLE, 2));
        assertNull(move(machine, false));
        assertTrue(sent.isEmpty(), "only asked");
        assertNull(move(machine, true));
        var request = RecipeTransfer1122.decode(sent.get(0).data());
        assertEquals(Map.of(0, 5), request.recipeMap(), "the first input from slot 5");
        assertEquals(List.of(1, 2), request.craftingSlots());
        assertEquals(List.of(3, 4, 5, 6), request.inventorySlots());
        assertEquals(2, machine.items.getStackInSlot(5).getCount(), "the client moves nothing itself");
    }

    @Test
    void aFullInventoryTakesNoRest() {
        var machine = new Machine();
        machine.items.setInventorySlotContents(1, new ItemStack(Items.COAL));
        machine.items.setInventorySlotContents(2, new ItemStack(Items.COAL));
        for (int i = 3; i < 7; i++) machine.items.setInventorySlotContents(i, new ItemStack(Items.APPLE, 64));
        assertEquals(IRecipeTransferError.Type.USER_FACING, move(machine, true).getType());
        assertTrue(sent.isEmpty());
    }

    @Test
    void withoutTheLayerOnTheServerNothingIsSent() {
        ServerInfo.mcc$connected = false;
        assertEquals(IRecipeTransferError.Type.USER_FACING, move(new Machine(), true).getType());
        assertTrue(sent.isEmpty());
    }
}
