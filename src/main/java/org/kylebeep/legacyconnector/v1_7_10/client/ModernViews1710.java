package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiControls;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngameMenu;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiOptions;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreenOptionsSounds;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiVideoSettings;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.kylebeep.legacyconnector.client.LegacyWidgets;
import org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710;
import org.kylebeep.legacyconnector.client.CreateWorldButtons;
import org.slf4j.LoggerFactory;

/**
 * The game's own screens (Options, Video Settings, Controls, Sounds, Pause, Main Menu...) as the 1.7.10 screen each one replaces, so
 * legacy mods' {@code GuiScreenEvent.InitGuiEvent} handlers find them ({@code event.gui instanceof GuiOptions}), add {@code GuiButton}s
 * to {@code buttonList} and handle {@code ActionPerformedEvent}. The buttons become modern widgets of the real screen.
 */
public final class ModernViews1710 {
    private ModernViews1710() {}

    /** A legacy stand-in of a modern screen; displaying it (a mod's sub screen going back to its parent) shows the modern screen. */
    public interface View {
        Screen modern();

        /**
         * How far the modern screen's content sits to the right of where 1.7.10 drew this screen (legacy code works in the legacy frame; what it places
         * moves by this much). 0 for screens laid out alike.
         */
        default int mcc$offsetX() {
            return 0;
        }
    }

    public static final class Plain extends LegacyConfigScreens.ModernParent implements View {
        public Plain(Screen modern) {
            super(modern);
        }
    }

    public static final class MainMenu extends GuiMainMenu implements View {
        private final Screen modern;

        MainMenu(Screen modern) {
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    public static final class Options extends GuiOptions implements View {
        private final Screen modern;

        Options(Screen modern) {
            super(null, Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    public static final class Pause extends GuiIngameMenu implements View {
        private final Screen modern;

        Pause(Screen modern) {
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    public static final class Video extends GuiVideoSettings implements View {
        private final Screen modern;

        Video(Screen modern) {
            super(null, Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The world creation screen, which the settings screens of mods' world types go back to with their settings. */
    public static final class CreateWorld extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiCreateWorld
            implements View, org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Settings {
        private final Screen modern;

        /** The screen's own buttons as the init events showed them, and as the tab in view has them now. */
        private List<Mirror> own = List.of();

        CreateWorld(Screen modern) {
            super(null);
            this.modern = modern;
            followType();
        }

        /** The type's place the modern screen shows; a mod that writes another into {@link #field_146331_K} picks that type. */
        private int shownType;
        /** The modern screen shows a type 1.7.10 has no place for (a single biome). */
        private boolean newerType;

        private net.minecraft.client.gui.screens.worldselection.WorldCreationUiState state() {
            return modern instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create ? create.getUiState() : null;
        }

        /** The player chose a type on the modern screen. */
        private void followType() {
            var state = state();
            var preset = state == null ? null : state.getWorldType().preset();
            var id = preset == null ? null : preset.unwrapKey().map(net.minecraft.resources.ResourceKey::location).orElse(null);
            int now = id == null ? -1 : OldWorldTypes1710.indexOf(id);
            newerType = id != null && now < 0;
            if (now < 0 || now == shownType) return;
            if (field_146331_K == shownType) field_146331_K = now;
            shownType = now;
        }

        /** The type a mod wrote into the field, with the settings it wrote along, becomes the modern screen's. Done once that lists its types. */
        private void applyType() {
            var state = state();
            if (state == null || field_146331_K == shownType) return;
            var all = new ArrayList<>(state.getNormalPresetList());
            all.addAll(state.getAltPresetList());
            if (all.isEmpty()) return;
            shownType = field_146331_K;
            var wanted = OldWorldTypes1710.presetAt(field_146331_K);
            if (wanted == null) return;
            for (var entry : all) {
                if (!entry.preset().unwrapKey().map(k -> k.location().equals(wanted)).orElse(false)) continue;
                String options = field_146334_a; // only the button emptied them
                state.setWorldType(entry);
                field_146334_a = options;
                flat(state);
                return;
            }
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("World type {} picked for the create-world screen is not offered as a world preset", wanted);
        }

        /** The settings text of a superflat world as the modern screen's layers. */
        private void flat(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState state) {
            if (field_146331_K != legacyconnector.v1_7_10.net.minecraft.world.WorldType.FLAT.getWorldTypeID() || field_146334_a == null || field_146334_a.isEmpty()) return;
            try {
                var json = org.kylebeep.legacyconnector.v1_7_10.bridge.FlatPresets1710.world(field_146334_a);
                state.updateDimensions((registries, dimensions) -> {
                    var settings = org.kylebeep.legacyconnector.core.worldgen.FlatSettings.read(json, registries);
                    return settings == null ? dimensions : dimensions.replaceOverworldGenerator(registries, new net.minecraft.world.level.levelgen.FlatLevelSource(settings));
                });
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Gui").warn("The superflat settings {} could not be used", field_146334_a, e);
            }
        }

        /**
         * What the old type button did: on to the next type that can be created, counted from the field, without settings. A handler may have written the place before the
         * one it wants, which can be the one shown. False: after the last old type, and backwards, today's button goes on to the types 1.7.10 did not have.
         */
        private boolean nextType(int from) {
            int next = OldWorldTypes1710.after(field_146331_K);
            if (field_146331_K == from && (newerType || next <= from || Screen.hasShiftDown())) return false;
            field_146331_K = next;
            field_146334_a = "";
            applyType();
            return true;
        }

        /** A mod's own object of this screen that adds no code to it: what it chose in its constructor. */
        void take(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiCreateWorld given) {
            field_146331_K = given.field_146331_K;
            field_146334_a = given.field_146334_a == null ? "" : given.field_146334_a;
            applyType();
        }

        private void own(List<Mirror> mirrors, boolean more) {
            own = mirrors;
            field_146344_y = more;
            for (Mirror m : mirrors) {
                switch (m.id) {
                    case 2 -> field_146343_z = m;
                    case 3 -> field_146324_A = m;
                    case 4 -> field_146325_B = m;
                    case 5 -> field_146320_D = m;
                    case 6 -> field_146321_E = m;
                    case 7 -> field_146326_C = m;
                    case 8 -> field_146322_F = m;
                    default -> { }
                }
            }
        }

        /**
         * GuiCreateWorld's nine buttons in its order, each standing for today's control where the tab in view has it, then that tab's other controls.
         */
        private List<Mirror> buttons(List<Mirror> tab) {
            for (Mirror m : own) if (m.state != null) m.state.giveBack();
            var controls = CreateWorldButtons.controls(modern.children());
            boolean more = CreateWorldButtons.more(controls);
            List<Mirror> out = new ArrayList<>();
            for (int id : CreateWorldButtons.OLD.keySet()) {
                var control = controls.get(id);
                int[] at = control != null ? new int[] {control.getX(), control.getY(), control.getWidth(), control.getHeight()}
                        : CreateWorldButtons.place(id, modern.children(), modern.width, modern.height);
                out.add(new Mirror(control, id, at, CreateWorldButtons.text(id, control, more, legacyconnector.v1_7_10.net.minecraft.client.resources.I18n::format)));
            }
            for (Mirror m : tab) if (!controls.containsValue(m.widget)) out.add(m);
            own(out, more);
            return out;
        }

        /**
         * Another tab is in view: the old screen changed its page by the button between them, and announced that press. The nine buttons stay the same
         * objects and stand for the new tab's controls.
         */
        private void followTab() {
            if (own.isEmpty()) return;
            for (Mirror m : own) if (m.state != null && mcc$buttons().contains(m)) m.enabled = m.state.follow(m.enabled);
            List<AbstractButton> shown = new ArrayList<>();
            for (GuiEventListener child : modern.children()) if (child instanceof AbstractButton w && !(w instanceof LegacyWidgets.Added)) shown.add(w);
            List<AbstractButton> known = new ArrayList<>();
            for (Mirror m : own) if (m.widget != null) known.add(m.widget);
            if (shown.size() == known.size() && known.containsAll(shown)) return;
            var controls = CreateWorldButtons.controls(modern.children());
            boolean more = CreateWorldButtons.more(controls), turned = more != field_146344_y;
            var buttons = mcc$buttons();
            boolean announced = false;
            try {
                announced = turned && !MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.ActionPerformedEvent.Pre(this, field_146324_A, buttons));
            } catch (RuntimeException | LinkageError ex) {
                LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy button action failed: {}", ex.toString());
            }
            List<Mirror> now = new ArrayList<>();
            int end = 0;
            for (Mirror m : own) {
                if (CreateWorldButtons.OLD.containsKey(m.id)) {
                    m.standFor(controls.get(m.id), modern, more);
                    now.add(m);
                } else buttons.remove(m);
            }
            for (int i = 0; i < buttons.size(); i++) if (buttons.get(i) instanceof Mirror) end = i + 1;
            int index = 0;
            for (AbstractButton w : shown) {
                index++;
                if (controls.containsValue(w)) continue;
                Mirror m = new Mirror(w, 1000 + index);
                now.add(m);
                buttons.add(end++, m);
            }
            own(now, more);
            if (announced) {
                try {
                    MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.ActionPerformedEvent.Post(this, field_146324_A, buttons));
                } catch (RuntimeException | LinkageError ex) {
                    LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy button action failed: {}", ex.toString());
                }
            }
            for (Mirror m : now) m.syncBack(buttons.contains(m));
        }

        /** A press of the game mode's button wrote whether the two that hardcore does without can be pressed. */
        private void gameModePressed() {
            boolean on = true;
            for (Mirror m : own) if (m.id == 6 && m.widget != null) on = m.widget.active;
            for (Mirror m : own) if (m.state != null && (m.id == 6 || m.id == 7)) m.enabled = m.state.written(on);
        }

        /** The added buttons off everything the screen shows now: a mod places them by the old buttons again at each press. */
        private void settle() {
            if (own.isEmpty()) return;
            List<int[]> taken = CreateWorldButtons.shown(modern.children());
            for (Object o : mcc$buttons()) {
                if (!(o instanceof GuiButton b) || b instanceof Mirror || !b.visible) continue;
                int[] spot = org.kylebeep.legacyconnector.client.ButtonPlacement.freeSpot(new int[] {b.xPosition, b.yPosition, b.width, b.height}, taken, modern.width, modern.height);
                b.xPosition = spot[0];
                b.yPosition = spot[1];
                taken.add(spot);
            }
        }

        @Override
        public Screen modern() {
            return modern;
        }

        @Override
        public String mcc$options() {
            return field_146334_a;
        }

        @Override
        public void mcc$options(String options) {
            field_146334_a = options;
        }
    }

    static CreateWorld createWorld(net.minecraft.client.gui.screens.worldselection.CreateWorldScreen screen) {
        CreateWorld view = org.kylebeep.legacyconnector.core.client.WorldTypeEditors.view(screen, "1.7.10", () -> new CreateWorld(screen));
        view.mcc$initView(Minecraft.getMinecraft(), screen.width, screen.height);
        return view;
    }

    /** The mods' world types with their settings screens ({@code WorldType.onCustomizeButton}), by preset. */
    static java.util.Map<net.minecraft.resources.ResourceLocation, org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Type> worldTypes() {
        java.util.Map<net.minecraft.resources.ResourceLocation, org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Type> out = new java.util.HashMap<>();
        for (var type : org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyWorldPresets.modTypes()) {
            out.put(type.mcc$presetId(), new org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Type(type.getWorldTypeName(), !type.isCustomizable() ? null
                    : (screen, context) -> org.kylebeep.legacyconnector.core.client.WorldTypeEditors.open(screen, () -> {
                        CreateWorld view = createWorld(screen);
                        view.field_146331_K = type.getWorldTypeID();
                        type.onCustomizeButton(Minecraft.getMinecraft(), view);
                    }), type::onGUICreateWorldPress));
        }
        return out;
    }

    public static final class Controls extends GuiControls implements View {
        private final Screen modern;

        Controls(Screen modern) {
            super(null, Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The survival inventory: inventory-tab mods (Galacticraft, Tinkers' Construct) match {@code event.gui instanceof GuiInventory} and place tabs from guiLeft/guiTop. */
    public static final class Inventory extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiInventory implements View {
        private final net.minecraft.client.gui.screens.inventory.InventoryScreen modern;

        Inventory(net.minecraft.client.gui.screens.inventory.InventoryScreen modern) {
            super(Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        /** The modern screen draws itself. */
        @Override
        protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        }

        @Override
        protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        }

        /** {@link View#mcc$offsetX}: the modern inventory minus where 1.7.10's stood. */
        private int offsetX;

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            this.xSize = modern.getXSize();
            this.ySize = modern.getYSize();
            this.guiTop = modern.getGuiTop();
            // 1.7.10's InventoryEffectRenderer.initGui moved the inventory right while the player had potion effects (guiLeft = 160 + (width - xSize - 200) / 2),
            // to make room for the effect list on its left; the modern inventory stays put. Inventory-tab mods place their tabs for the moved one, some by
            // reading guiLeft, some by adding the same 60 themselves: the legacy side sees 1.7.10's position and what it places moves back by the difference.
            var player = net.minecraft.client.Minecraft.getInstance().player;
            boolean effects = player != null && !player.getActiveEffects().isEmpty() && !modern.getRecipeBookComponent().isVisible();
            int legacyLeft = effects ? 160 + (width - xSize - 200) / 2 : modern.getGuiLeft();
            this.guiLeft = legacyLeft;
            this.offsetX = modern.getGuiLeft() - legacyLeft;
            mcc$pointAt(pointed(inventorySlots, modern));
        }

        @Override
        public int mcc$offsetX() {
            return offsetX;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /**
     * The modern creative inventory as 1.7.10's {@code GuiContainerCreative}: handlers of its InitGuiEvent test {@code gui instanceof GuiContainerCreative}
     * and add their own buttons (a tab's filter control shown only while that tab is selected), reading the corner and size and the selected tab.
     */
    public static final class Creative extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative implements View {
        private final net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen modern;

        Creative(net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen modern) {
            super(Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            this.xSize = modern.getXSize();
            this.ySize = modern.getYSize();
            this.guiLeft = modern.getGuiLeft();
            this.guiTop = modern.getGuiTop();
            // the slots of this window: the survival inventory's stand elsewhere, and a mod that looks for the slot under the mouse found another item
            this.inventorySlots = org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.of(modern.getMenu());
        }

        /** {@code getSelectedTabIndex}: the 1.7.10 tab of the modern tab selected now, or an index of its own for a tab 1.7.10 has none for (asked each frame by the buttons that show only on one tab). */
        @Override
        public int func_147056_g() {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui.syncShownTab(
                    org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui.selectedCreativeTab());
            return super.func_147056_g();
        }

        /** Before a hook of the mouse wheel runs: the slot under the pointer and the scroll position, which such hooks read from the private fields. */
        public void mcc$syncPointer() {
            var slot = modern.getSlotUnderMouse();
            legacyconnector.v1_7_10.net.minecraft.inventory.Slot legacy = null;
            if (slot != null) {
                var player = Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft());
                if (slot.container instanceof net.minecraft.world.entity.player.Inventory && player != null) {
                    legacy = new legacyconnector.v1_7_10.net.minecraft.inventory.Slot(player.inventory, slot.getContainerSlot(), slot.x, slot.y);
                } else {
                    // the item list: a copy of the one stack, as nothing a mod puts there may reach the game's list
                    var list = new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic("tmp", true, 1);
                    if (slot.hasItem()) list.setInventorySlotContents(0, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(slot.getItem().copy()));
                    legacy = new legacyconnector.v1_7_10.net.minecraft.inventory.Slot(list, 0, slot.x, slot.y);
                }
            }
            mcc$pointAt(legacy);
            mcc$setScroll(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui.creativeScrollPosition(modern));
        }

        /**
         * {@code setCurrentCreativeTab}, which mods call by reflection to have a tab listed again after their own state changed. A tab that is already
         * shown keeps its scroll position: 1.7.10 went to the top, but a mod that lists its open tab again patched exactly that away.
         */
        @Override
        protected void mcc$select(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui.selectCreativeTab(modern, tab);
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The game's (or a modern mod's) window with slots: mods find the slot under the mouse in {@code inventorySlots} from {@code guiLeft} and {@code guiTop}. */
    interface Window extends View {
        @Override
        AbstractContainerScreen<?> modern();
    }

    private static legacyconnector.v1_7_10.net.minecraft.inventory.Container container(AbstractContainerScreen<?> modern) {
        return ModernContainers1710.of(modern.getMenu());
    }

    private static legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer inventory() {
        if (net.minecraft.client.Minecraft.getInstance() == null) return null; // a unit test
        var player = Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft());
        return player == null ? null : player.inventory;
    }

    static void follow(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer view, AbstractContainerScreen<?> modern) {
        var shown = container(modern);
        view.mcc$standFor(shown, modern.getXSize(), modern.getYSize(), modern.getGuiLeft(), modern.getGuiTop(), pointed(shown, modern));
        if (view.mcc$hovered == null) view.mcc$hovered = () -> pointed(container(modern), modern);
    }

    private static legacyconnector.v1_7_10.net.minecraft.inventory.Slot pointed(legacyconnector.v1_7_10.net.minecraft.inventory.Container shown, AbstractContainerScreen<?> modern) {
        var slot = modern.getSlotUnderMouse();
        return slot != null && slot.index >= 0 && slot.index < shown.inventorySlots.size() ? shown.getSlot(slot.index) : null;
    }

    /** The class 1.7.10 had for the window of this container. */
    static legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer windowOf(AbstractContainerScreen<?> s) {
        var c = container(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerChest) return new Chest(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerFurnace) return new Furnace(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerWorkbench) return new Crafting(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerDispenser) return new Dispenser(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBrewingStand) return new Brewing(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair) return new Repair(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment) return new Enchanting(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerMerchant) return new Trading(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerHopper) return new Hopper(s);
        if (c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBeacon) return new Beacon(s);
        return new Slots(s);
    }

    public static final class Chest extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiChest implements Window {
        private final AbstractContainerScreen<?> modern;

        Chest(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerChest) container(modern), inventory());
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Furnace extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiFurnace implements Window {
        private final AbstractContainerScreen<?> modern;

        Furnace(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerFurnace) container(modern), (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace) ModernContainers1710.tileOf(container(modern)));
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Crafting extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiCrafting implements Window {
        private final AbstractContainerScreen<?> modern;

        Crafting(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerWorkbench) container(modern));
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Dispenser extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiDispenser implements Window {
        private final AbstractContainerScreen<?> modern;

        Dispenser(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerDispenser) container(modern), (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser) ModernContainers1710.tileOf(container(modern)));
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Brewing extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiBrewingStand implements Window {
        private final AbstractContainerScreen<?> modern;

        Brewing(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBrewingStand) container(modern), (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand) ModernContainers1710.tileOf(container(modern)));
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Repair extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiRepair implements Window {
        private final AbstractContainerScreen<?> modern;

        Repair(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair) container(modern), inventory());
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Trading extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMerchant implements Window {
        private final AbstractContainerScreen<?> modern;

        Trading(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerMerchant) container(modern), modern.getTitle().getString());
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Enchanting extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiEnchantment implements Window {
        private final AbstractContainerScreen<?> modern;

        Enchanting(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment) container(modern), modern.getTitle().getString());
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Hopper extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiHopper implements Window {
        private final AbstractContainerScreen<?> modern;

        Hopper(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerHopper) container(modern), inventory(), container(modern).getSlot(0).inventory);
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    public static final class Beacon extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiBeacon implements Window {
        private final AbstractContainerScreen<?> modern;

        Beacon(AbstractContainerScreen<?> modern) {
            super((legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBeacon) container(modern));
            this.modern = modern;
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    /** Any other window with slots: one 1.7.10 did not have, a modern mod's. */
    public static final class Slots extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer implements Window {
        private final AbstractContainerScreen<?> modern;

        Slots(AbstractContainerScreen<?> modern) {
            super(container(modern));
            this.modern = modern;
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        }

        @Override
        public void mcc$initView(Minecraft mc, int width, int height) {
            super.mcc$initView(mc, width, height);
            follow(this, modern);
        }

        @Override
        public AbstractContainerScreen<?> modern() {
            return modern;
        }
    }

    /** FML's list of mods, which is NeoForge's; a coremod's hook at the end of its initGui gets it too. */
    public static final class ModList extends legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList implements View {
        private final Screen modern;

        ModList(net.neoforged.neoforge.client.gui.ModListScreen modern) {
            super(parentOf(modern));
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The screen the list of mods goes back to. */
    private static GuiScreen parentOf(net.neoforged.neoforge.client.gui.ModListScreen list) {
        try {
            var f = net.neoforged.neoforge.client.gui.ModListScreen.class.getDeclaredField("parentScreen");
            f.setAccessible(true);
            return f.get(list) instanceof Screen parent ? viewOf(parent) : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The death screen. */
    public static final class GameOver extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiGameOver implements View {
        private final Screen modern;

        GameOver(Screen modern) {
            super();
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The server list. */
    public static final class Multiplayer extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMultiplayer implements View {
        private final Screen modern;

        Multiplayer(Screen modern) {
            super(null);
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The world list. */
    public static final class Worlds extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSelectWorld implements View {
        private final Screen modern;

        Worlds(Screen modern) {
            super(null);
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** In bed. */
    public static final class Sleep extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSleepMP implements View {
        private final Screen modern;

        Sleep(Screen modern) {
            super();
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** Open to LAN. */
    public static final class ShareToLan extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiShareToLan implements View {
        private final Screen modern;

        ShareToLan(Screen modern) {
            super(null);
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The resource packs: today's data packs have the same screen, 1.7.10 had none. */
    public static final class Packs extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreenResourcePacks implements View {
        private final Screen modern;

        Packs(Screen modern) {
            super(null);
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The chat settings. */
    public static final class ChatSettings extends legacyconnector.v1_7_10.net.minecraft.client.gui.ScreenChatOptions implements View {
        private final Screen modern;

        ChatSettings(Screen modern) {
            super(null, Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    public static final class Sounds extends GuiScreenOptionsSounds implements View {
        private final Screen modern;

        Sounds(Screen modern) {
            super(null, Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    /** The 1.7.10 screens {@link #opening} named, with the modern one each stands for. */
    private static final java.util.Map<GuiScreen, Screen> OPENED = new java.util.WeakHashMap<>();

    static {
        // a game screen with a mod's buttons holds the mod's screen; in a left world both hold its player
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            Screen open = net.minecraft.client.Minecraft.getInstance().screen;
            synchronized (OPENED) {
                OPENED.values().removeIf(s -> s != open);
            }
        });
    }

    /**
     * A screen that is about to open, as the 1.7.10 screen it was, for GuiOpenEvent. An object of just that class, not of a stand-in's: handlers also compare
     * the class (Aether's tabs). Shown by a mod later, it is the modern screen again.
     */
    static GuiScreen opening(Screen s) {
        GuiScreen named = null;
        try {
            boolean running = net.minecraft.client.Minecraft.getInstance() != null; // not in a unit test
            var player = running ? Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft()) : null;
            var settings = running ? Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()) : null;
            if (s instanceof net.minecraft.client.gui.screens.TitleScreen) named = new GuiMainMenu();
            else if (s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen && player != null) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative(player);
            else if (s instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && player != null) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiInventory(player);
            else if (s instanceof net.minecraft.client.gui.screens.InBedChatScreen) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSleepMP();
            else if (s instanceof net.minecraft.client.gui.screens.ChatScreen chat) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiChat(typed(chat));
            else if (s instanceof net.minecraft.client.gui.screens.DeathScreen) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiGameOver();
            else if (s instanceof net.minecraft.client.gui.screens.PauseScreen) named = new GuiIngameMenu();
            else if (s instanceof net.minecraft.client.gui.screens.options.OptionsScreen) named = new GuiOptions(null, settings);
            else if (s instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen) named = new GuiVideoSettings(null, settings);
            else if (s instanceof net.minecraft.client.gui.screens.options.controls.ControlsScreen || s instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen) named = new GuiControls(null, settings);
            // IC2 puts a chooser for its own volume sliders in front of it and goes on to it from there
            else if (s instanceof net.minecraft.client.gui.screens.options.SoundOptionsScreen) named = new GuiScreenOptionsSounds(null, settings);
            else if (s instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSelectWorld(null);
            else if (s instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create) {
                CreateWorld shown = createWorld(create); // a world made anew starts with its type and settings
                var made = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiCreateWorld(null);
                made.field_146331_K = shown.field_146331_K;
                made.field_146334_a = shown.field_146334_a;
                named = made;
            }
            else if (s instanceof net.minecraft.client.gui.screens.inventory.SignEditScreen editor) named = signEditor(editor);
            else if (s instanceof net.neoforged.neoforge.client.gui.ModListScreen list) named = new legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList(parentOf(list));
            else if (s instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen) named = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMultiplayer(null);
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").debug("No 1.7.10 screen for {}: {}", s.getClass().getName(), e.toString());
        }
        // a window with slots is its stand-in: another one would be a second view of the same open menu
        if (named == null) return s instanceof AbstractContainerScreen<?> ? viewOf(s) : new Plain(s);
        synchronized (OPENED) {
            OPENED.put(named, s);
        }
        return named;
    }

    /** The editor of a sign's front (all 1.7.10's sign had), with the sign: mods take that field by its type, write the lines and send them themselves. */
    private static GuiScreen signEditor(net.minecraft.client.gui.screens.inventory.SignEditScreen editor) {
        try {
            var owner = net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen.class;
            var front = owner.getDeclaredField("isFrontText");
            var edited = owner.getDeclaredField("sign");
            front.setAccessible(true);
            edited.setAccessible(true);
            if (!front.getBoolean(editor) || !(edited.get(editor) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) || sign.getLevel() == null) return null;
            if (!(org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.viewOf(sign) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign tile)) return null;
            tile.worldObj = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(sign.getLevel());
            tile.xCoord = sign.getBlockPos().getX();
            tile.yCoord = sign.getBlockPos().getY();
            tile.zCoord = sign.getBlockPos().getZ();
            return new legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiEditSign(tile);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** What the player finds in the line of a chat window that is opening ("/" after that key). */
    private static String typed(net.minecraft.client.gui.screens.ChatScreen chat) {
        try {
            var f = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("initial");
            f.setAccessible(true);
            return String.valueOf(f.get(chat));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "";
        }
    }

    /**
     * Whether a mod's screen is one of the game's own with something added (Xaero's Minimap's options screen: 1.7.10's plus a button). The shim's own have
     * no contents, so the modern screen stays, gets what the mod's adds ({@link #placeButtons}) and is drawn where the mod's {@code drawScreen} calls the
     * game's ({@link #drawDressed}). One that never calls it drew nothing of the game's in 1.7.10 either and is a screen of its own.
     */
    static boolean dresses(GuiScreen screen, GuiScreen original, Screen modern) {
        if (original instanceof View || original instanceof GuiMainMenu || original instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.GuiChat
                || original instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiEditSign || !original.getClass().isInstance(screen)) return false;
        boolean container = original instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
        if (container ? ClientGui.overrides(screen, "drawGuiContainerBackgroundLayer", float.class, int.class, int.class)
                : !SuperCalls.made(screen.getClass(), "drawScreen", "(IIF)V")) return false;
        synchronized (OPENED) {
            OPENED.put(screen, modern);
        }
        synchronized (ModernViews1710.class) {
            slotScreen = modern;
            slotView = screen;
            slotDraws = !container && ClientGui.overrides(screen, "drawScreen", int.class, int.class, float.class);
        }
        return true;
    }

    /** The mod's version of a game screen that is being drawn, and what draws the game's part of it; both null outside {@link #compose}. */
    private static GuiScreen composing;
    private static Runnable gamePart;
    /** What the game's own part threw: no fault of the mod's, it goes on out. */
    private static Throwable gameFault;

    /** {@code GuiScreen.drawScreen}: true when the game's screen was drawn here, in the middle of a mod's version of it. */
    public static boolean drawGame(GuiScreen screen) {
        if (composing != screen || screen == null) return false;
        Runnable game = gamePart;
        gamePart = null; // once a frame
        try {
            if (game != null) game.run();
        } catch (RuntimeException | Error ex) {
            gameFault = ex;
            throw ex;
        }
        return true;
    }

    /** Draws a mod's version of a game screen; {@code game} draws the game's where the mod calls it. False when the mod failed before that. */
    static boolean compose(GuiScreen view, Runnable game, int mouseX, int mouseY, float partialTick) {
        composing = view;
        gamePart = game;
        try {
            view.drawScreen(mouseX, mouseY, LegacyScreen.partialTicks(partialTick));
            return true;
        } catch (RuntimeException | LinkageError ex) {
            if (ex == gameFault) throw ex;
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("{} failed to draw, the game's own screen is shown: {}", view.getClass().getName(), ex.toString());
            synchronized (ModernViews1710.class) {
                if (slotView == view) slotDraws = false;
            }
            return gamePart == null;
        } finally {
            composing = null;
            gamePart = null;
            gameFault = null;
        }
    }

    private static synchronized GuiScreen drawnByMod(Screen modern) {
        return slotDraws && dressed(modern) ? slotView : null;
    }

    /** A modern screen a mod's version stands on: the mod's {@code drawScreen} draws, and the modern screen in it. The last listener, as the others may cancel. */
    static void drawDressed(ScreenEvent.Render.Pre e) {
        Screen modern = e.getScreen();
        GuiScreen view = drawnByMod(modern);
        if (view == null) return;
        GuiGraphics graphics = e.getGuiGraphics();
        RenderContext.beginGui(graphics);
        try {
            boolean drawn = compose(view, () -> {
                RenderContext.flushPending(); // what the mod drew before lies under it
                com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
                com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
                com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
                modern.renderWithTooltip(graphics, e.getMouseX(), e.getMouseY(), e.getPartialTick());
                graphics.flush();
            }, e.getMouseX(), e.getMouseY(), e.getPartialTick());
            if (drawn) e.setCanceled(true);
        } finally {
            RenderContext.end();
        }
    }

    private static synchronized boolean dressed(Screen modern) {
        return slotScreen == modern && slotView != null && !(slotView instanceof View);
    }

    /** The modern screen a 1.7.10 one stands for, null when it is a screen of its own. */
    static Screen modernOf(GuiScreen screen) {
        if (screen instanceof View view) return view.modern();
        if (screen instanceof LegacyConfigScreens.ModernParent parent) return parent.modern();
        synchronized (OPENED) {
            return OPENED.get(screen);
        }
    }

    private static java.lang.reflect.Field worldSummary;

    /** The folder of the world chosen in the modern world list a 1.7.10 one stands for (null in it: none is); null when it stands for none. */
    public static String[] chosenWorld(GuiScreen screen) {
        if (!(modernOf(screen) instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen modern)) return null;
        for (var child : modern.children()) {
            if (!(child instanceof net.minecraft.client.gui.screens.worldselection.WorldSelectionList list)) continue;
            var entry = list.getSelectedOpt().orElse(null);
            if (entry == null) break;
            try {
                if (worldSummary == null) {
                    var f = entry.getClass().getDeclaredField("summary");
                    f.setAccessible(true);
                    worldSummary = f;
                }
                return new String[] {((net.minecraft.world.level.storage.LevelSummary) worldSummary.get(entry)).getLevelId()};
            } catch (ReflectiveOperationException | RuntimeException e) {
                break;
            }
        }
        return new String[1];
    }

    private static Screen slotScreen;
    private static GuiScreen slotView;
    /** The mod's version in {@link #slotView} has a {@code drawScreen} of its own. */
    private static boolean slotDraws;

    /** {@link #of} for code outside this package (coremod places that offer the screen's legacy view). */
    public static GuiScreen openView(Screen s) {
        return of(s);
    }

    /** The stand-in of the screen open now (the same object while it stays open, so a mod's sub screen can return to it). */
    static synchronized GuiScreen of(Screen s) {
        if (slotScreen != s || slotView == null) {
            slotScreen = s;
            slotView = viewOf(s);
        }
        slotView.mcc$initView(Minecraft.getMinecraft(), s.width, s.height);
        return slotView;
    }

    /** What {@link #slotScreen} and its fields hold. */
    record Slot(Screen screen, GuiScreen view, boolean draws) {}

    static synchronized Slot slot() {
        return new Slot(slotScreen, slotView, slotDraws);
    }

    /**
     * After the init events of {@code initialised}. A screen can open another from its own init and then ends its init last (the world list without
     * worlds opens world creation): the one {@code shown} keeps its stand-in, with the buttons mods know, and a mod's version of it.
     */
    static synchronized void lateInit(Slot before, Screen initialised, Screen shown) {
        if (initialised == shown || before.screen() == null || before.screen() != shown || slotScreen == shown) return;
        slotScreen = before.screen();
        slotView = before.view();
        slotDraws = before.draws();
    }

    static synchronized void closed(Screen s) {
        if (slotScreen == s) {
            slotScreen = null;
            slotView = null;
        }
    }

    static GuiScreen viewOf(Screen s) {
        try {
            if (s instanceof net.minecraft.client.gui.screens.TitleScreen) return new MainMenu(s);
            if (s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen cs && Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft()) != null) return new Creative(cs);
            if (s instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv && Minecraft.mcc$get$thePlayer(Minecraft.getMinecraft()) != null) return new Inventory(inv);
            if (s instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create) return createWorld(create);
            if (s instanceof net.minecraft.client.gui.screens.options.OptionsScreen) return new Options(s);
            if (s instanceof net.minecraft.client.gui.screens.PauseScreen) return new Pause(s);
            if (s instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen) return new Video(s);
            // the old screen's key list, Reset All and Done are a screen of their own today
            if (s instanceof net.minecraft.client.gui.screens.options.controls.ControlsScreen || s instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen) return new Controls(s);
            if (s instanceof net.minecraft.client.gui.screens.options.SoundOptionsScreen) return new Sounds(s);
            if (s instanceof net.minecraft.client.gui.screens.DeathScreen) return new GameOver(s);
            if (s instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen) return new Multiplayer(s);
            if (s instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen) return new Worlds(s);
            if (s instanceof net.minecraft.client.gui.screens.InBedChatScreen) return new Sleep(s);
            if (s instanceof net.minecraft.client.gui.screens.ShareToLanScreen) return new ShareToLan(s);
            if (s instanceof net.minecraft.client.gui.screens.packs.PackSelectionScreen && OldButtonIds1710.textKey(s.getTitle()).equals("resourcePack.title")) return new Packs(s);
            if (s instanceof net.minecraft.client.gui.screens.options.ChatOptionsScreen) return new ChatSettings(s);
            if (s instanceof net.neoforged.neoforge.client.gui.ModListScreen list) return new ModList(list);
            if (s instanceof AbstractContainerScreen<?> window && inventory() != null) return windowOf(window);
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").debug("No typed legacy view of {}: {}", s.getClass().getName(), e.toString());
        }
        return new Plain(s);
    }

    /** The list of mods, when a coremod hooks the end of FML's initGui: that hook runs although no mod listens to the events. */
    private static boolean modList(Screen s) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.MOD_LIST.listed() && s instanceof net.neoforged.neoforge.client.gui.ModListScreen;
    }

    /** The object a mod made and opened, by the game's screen that is shown for it. */
    private static final java.util.Map<Screen, java.lang.ref.WeakReference<GuiScreen>> MADE = new java.util.WeakHashMap<>();

    /** {@code modern} is shown for {@code made}. */
    static Screen made(Screen modern, GuiScreen made) {
        synchronized (MADE) {
            MADE.put(modern, new java.lang.ref.WeakReference<>(made));
        }
        return modern;
    }

    private static GuiScreen madeFor(Screen modern) {
        synchronized (MADE) {
            var made = MADE.get(modern);
            return made == null ? null : made.get();
        }
    }

    /**
     * A mod calls {@code setWorldAndResolution} of a screen that stands for the one the game shows, to have it set up anew: the game's screen does that, with
     * its init events. False for any other screen, which sets itself up.
     */
    public static boolean setUpAgain(GuiScreen screen, int width, int height) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && mc.isSameThread() && setUpAgain(screen, mc.screen, width, height);
    }

    static boolean setUpAgain(GuiScreen screen, Screen shown, int width, int height) {
        if (shown == null || !(screen instanceof View view && view.modern() == shown) && !(screen != null && madeFor(shown) == screen)) return false;
        org.kylebeep.legacyconnector.client.ResizedScreens.again(shown);
        shown.resize(net.minecraft.client.Minecraft.getInstance(), width, height);
        return true;
    }

    /**
     * ScreenEvent.Init.Post of a game screen: posts the legacy InitGuiEvents with a stand-in, and the buttons the handlers added
     * become widgets of the screen. Legacy-hosted screens post their own events (ScreenEvents1710).
     */
    static void onInit(ScreenEvent.Init.Post e) {
        Screen screen = e.getScreen();
        if (screen instanceof LegacyScreen || screen instanceof LegacyContainerScreen) return;
        // a mod that only answers presses needs the buttons in the list as well
        if (!dressed(screen) && !modList(screen) && !ScreenEvents1710.wants(GuiScreenEvent.InitGuiEvent.Post.class) && !ScreenEvents1710.wants(GuiScreenEvent.InitGuiEvent.Pre.class)
                && !ScreenEvents1710.wants(GuiScreenEvent.ActionPerformedEvent.Pre.class) && !ScreenEvents1710.wants(GuiScreenEvent.ActionPerformedEvent.Post.class)) {
            // setWorldAndResolution emptied the list before initGui: what a tick handler added is placed anew for this size
            synchronized (ModernViews1710.class) {
                if (slotScreen == screen && slotView != null) slotView.mcc$buttons().clear();
            }
            return;
        }
        List<ButtonWidget> widgets = new ArrayList<>();
        Slot before = slot();
        Placed placed = placeButtons(screen);
        var mc = net.minecraft.client.Minecraft.getInstance(); // none in a unit test
        lateInit(before, screen, mc == null ? null : mc.screen);
        for (GuiButton b : placed.added()) {
            ButtonWidget widget = new ButtonWidget(placed.view(), b);
            widgets.add(widget);
        }
        org.kylebeep.legacyconnector.client.OptionRows.place(screen, widgets, e::addListener);
        org.kylebeep.legacyconnector.client.ResizedScreens.watch(screen, resized -> replaceButtons(resized, widgets));
    }

    /** Before a frame of a game screen: the buttons a mod put in the list, or took out of it, since the init events (see {@link LegacyWidgets#follow}). */
    static void followButtons(ScreenEvent.Render.Pre e) {
        Screen screen = e.getScreen();
        GuiScreen view;
        synchronized (ModernViews1710.class) {
            view = slotScreen == screen ? slotView : null;
        }
        if (!(view instanceof View own)) return;
        if (view instanceof CreateWorld create) {
            create.followType();
            create.applyType();
            create.followTab();
            create.settle();
        }
        LegacyWidgets.follow(screen, view, view.mcc$buttons(), o -> {
            if (!(o instanceof GuiButton b) || b instanceof Mirror) return null;
            b.xPosition += own.mcc$offsetX(); // placed in the legacy frame
            ButtonWidget widget = new ButtonWidget(view, b);
            if (screen instanceof AbstractContainerScreen<?> window) widget.stayWith(window);
            return widget;
        });
    }

    private static Mirror pressed;

    /** Forge announced the presses of the game's own buttons too: a handler can keep one from doing anything, and do something else. */
    static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre e) {
        pressed = null;
        if (e.getButton() != 0) return;
        Screen screen = e.getScreen();
        GuiScreen view;
        synchronized (ModernViews1710.class) {
            view = slotScreen == screen ? slotView : null;
        }
        if (view == null) return;
        for (Object o : new ArrayList<>(view.mcc$buttons())) {
            if (!(o instanceof Mirror m) || m.widget == null || !m.widget.active || !m.widget.visible || !m.widget.isMouseOver(e.getMouseX(), e.getMouseY())) continue;
            if (!screen.children().contains(m.widget)) continue; // on a tab that is not the one shown
            CreateWorld types = m.id == 5 && view instanceof CreateWorld create ? create : null;
            int from = types == null ? 0 : types.field_146331_K;
            if (press(view, m, true)) {
                e.setCanceled(true);
            } else if (types != null && types.nextType(from)) {
                m.playPressSound(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE);
                e.setCanceled(true);
                press(view, m, false);
            } else pressed = m;
            return;
        }
    }

    static void onMousePressedPost(ScreenEvent.MouseButtonPressed.Post e) {
        Mirror m = pressed;
        pressed = null;
        if (m == null || e.getButton() != 0 || net.minecraft.client.Minecraft.getInstance().screen != e.getScreen()) return;
        GuiScreen view = of(e.getScreen());
        if (view instanceof CreateWorld create && m.id == 2) create.gameModePressed();
        press(view, m, false);
    }

    private static boolean press(GuiScreen view, Mirror button, boolean before) {
        try {
            return MinecraftForge.EVENT_BUS.post(before ? new GuiScreenEvent.ActionPerformedEvent.Pre(view, button, view.mcc$buttons())
                    : new GuiScreenEvent.ActionPerformedEvent.Post(view, button, view.mcc$buttons()));
        } catch (RuntimeException | LinkageError ex) {
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy button action failed: {}", ex.toString());
            return false;
        }
    }

    /** Whether a mod's create-world screen is the game's with other values only: the modern one then shows them. One with code of its own is its own screen. */
    static boolean onlyValues(GuiScreen screen) {
        return screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.GuiCreateWorld && !(screen instanceof View)
                && !ClientGui.overrides(screen, "drawScreen", int.class, int.class, float.class) && !ClientGui.overrides(screen, "initGui")
                && !ClientGui.overrides(screen, "updateScreen") && !ClientGui.overrides(screen, "keyTyped", char.class, int.class)
                && !ClientGui.overrides(screen, "mouseClicked", int.class, int.class, int.class) && !ClientGui.overrides(screen, "actionPerformed", GuiButton.class);
    }

    private record Placed(GuiScreen view, List<GuiButton> added) {}

    /** Posts the InitGuiEvents for a game screen at its current size: the buttons the handlers added, placed. */
    private static Placed placeButtons(Screen screen) {
        GuiScreen view = of(screen);
        int dx = view instanceof View v ? v.mcc$offsetX() : 0;
        // the game's initGui added its buttons: a mod's version that does not call it had only its own
        boolean gameButtons = view instanceof View || SuperCalls.made(view.getClass(), "initGui", "()V");
        var buttons = view.mcc$buttons();
        buttons.clear();
        // the screen's own buttons, as GuiButtons, so handlers can find "Mods", place theirs beside it, move or remove vanilla ones
        List<Mirror> mirrors = new ArrayList<>();
        int index = 0;
        for (GuiEventListener child : new ArrayList<>(screen.children())) {
            if (child instanceof AbstractButton w && !(w instanceof LegacyWidgets.Added)) {
                Integer old = OldButtonIds1710.of(screen, OldButtonIds1710.textKey(w.getMessage()));
                Mirror m = new Mirror(w, old != null ? old : 1000 + index); // others are numbered from 1000
                index++;
                m.shift(-dx); // into the legacy frame
                mirrors.add(m);
                buttons.add(m);
            }
        }
        if (view instanceof CreateWorld create) {
            mirrors = create.buttons(mirrors);
            buttons.clear();
            buttons.addAll(mirrors);
        }
        try {
            // 1.7.10: if (!post(Pre)) { buttonList.clear(); initGui(); } post(Post): buttons a Pre handler added are gone (mods that
            // subscribe to the base InitGuiEvent add theirs in both phases and would show twice), the screen's own come back
            if (!MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.InitGuiEvent.Pre(view, buttons))) {
                buttons.clear();
                if (!(view instanceof View)) view.initGui(); // a mod's own version of this screen
                if (gameButtons) buttons.addAll(0, mirrors);
                if (view instanceof ModList list) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.modList(list); // the end of its initGui
            }
            MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.InitGuiEvent.Post(view, buttons));
            if (view instanceof CreateWorld create) create.applyType(); // a handler may have picked the world type
        } catch (RuntimeException | LinkageError ex) {
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy InitGuiEvent handler failed on {}: {}", screen.getClass().getSimpleName(), ex.toString());
        }
        if (!gameButtons) {
            for (GuiEventListener child : screen.children()) {
                if (child instanceof AbstractWidget w && !(w instanceof ButtonWidget)) w.visible = w.active = false;
            }
        }
        List<int[]> taken = view instanceof CreateWorld ? CreateWorldButtons.shown(screen.children()) : new ArrayList<>();
        for (Mirror m : mirrors) {
            m.shift(dx);
            m.syncBack(buttons.contains(m));
            if (buttons.contains(m) && m.visible && m.widget != null) taken.add(new int[] {m.xPosition, m.yPosition, m.width, m.height});
        }
        List<GuiButton> added = new ArrayList<>();
        for (Object o : new ArrayList<>(buttons)) {
            if (!(o instanceof GuiButton b) || b instanceof Mirror) continue;
            b.xPosition += dx; // placed in the legacy frame
            if (b.visible) {
                // mods placed their buttons for the old layout: one on top of a vanilla button moves to the nearest free spot
                int[] spot = org.kylebeep.legacyconnector.client.ButtonPlacement.freeSpot(new int[] {b.xPosition, b.yPosition, b.width, b.height}, taken, screen.width, screen.height);
                b.xPosition = spot[0];
                b.yPosition = spot[1];
                taken.add(spot);
            }
            added.add(b);
        }
        return new Placed(view, added);
    }

    /** The screen was resized without a new init: the handlers place their buttons again, and the widgets take over the new ones. */
    private static void replaceButtons(Screen screen, List<ButtonWidget> widgets) {
        List<GuiButton> fresh = new ArrayList<>(placeButtons(screen).added());
        for (ButtonWidget widget : widgets) {
            GuiButton match = null;
            for (GuiButton b : fresh) {
                if (b.getClass() == widget.button.getClass() && b.id == widget.button.id) {
                    match = b;
                    break;
                }
            }
            if (match == null) {
                widget.button.visible = false;
                continue;
            }
            fresh.remove(match);
            widget.button = match;
            widget.setPosition(match.xPosition, match.yPosition);
        }
    }

    /** One of the screen's own buttons, as a GuiButton the handlers can read, move, rename, hide or remove. */
    private static final class Mirror extends GuiButton {
        /** Null: an old button today's screen has no control for (on the tab in view). */
        private AbstractButton widget;
        private int x0;
        private int y0;
        private String text0;
        /** Only for the create-world screen's nine. */
        private CreateWorldButtons.Enabled state;

        /** One of the create-world screen's nine. */
        Mirror(AbstractButton widget, int id, int[] at, String text) {
            super(id, at[0], at[1], at[2], at[3], text);
            this.widget = widget;
            this.x0 = xPosition;
            this.y0 = yPosition;
            this.text0 = displayString;
            this.state = new CreateWorldButtons.Enabled(widget);
            this.enabled = widget == null || widget.active;
            this.visible = widget != null ? widget.visible : id == CreateWorldButtons.MORE;
        }

        /** Another tab: what a mod changed stays, all else is the control's. */
        void standFor(AbstractButton control, Screen screen, boolean more) {
            boolean moved = xPosition != x0 || yPosition != y0, named = displayString != null && !displayString.equals(text0);
            widget = control;
            int[] at = control != null ? new int[] {control.getX(), control.getY(), control.getWidth(), control.getHeight()}
                    : CreateWorldButtons.place(id, screen.children(), screen.width, screen.height);
            x0 = at[0];
            y0 = at[1];
            text0 = CreateWorldButtons.text(id, control, more, legacyconnector.v1_7_10.net.minecraft.client.resources.I18n::format);
            if (!moved) {
                xPosition = x0;
                yPosition = y0;
            }
            if (!named) displayString = text0;
            width = at[2];
            height = at[3];
            enabled = state.standFor(control, enabled);
            visible = control != null ? control.visible : id == CreateWorldButtons.MORE; // a control a mod hid is hidden itself
        }

        Mirror(AbstractButton widget, int id) {
            super(id, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), widget.getMessage().getString());
            this.widget = widget;
            this.x0 = xPosition;
            this.y0 = yPosition;
            this.text0 = displayString;
            this.enabled = widget.active;
            this.visible = widget.visible;
        }

        void shift(int d) {
            xPosition += d;
            x0 += d;
        }

        void syncBack(boolean kept) {
            if (widget == null) return;
            if (!kept) {
                widget.visible = false;
                if (state != null) state.removed();
                else widget.active = false;
                return;
            }
            if (xPosition != x0 || yPosition != y0) widget.setPosition(xPosition, yPosition);
            if (width != widget.getWidth()) widget.setWidth(width);
            if (height != widget.getHeight()) widget.setHeight(height);
            widget.visible = visible;
            if (state != null) enabled = state.follow(enabled);
            else widget.active = enabled;
            if (displayString != null && !displayString.equals(text0)) widget.setMessage(Component.literal(displayString));
        }
    }

    /**
     * A legacy button added to a game screen: drawn by the legacy code, its press announced as ActionPerformedEvent.
     * A {@link net.minecraft.client.gui.components.Button}, as a mod for this version would add: a modern screen may take whatever it draws for one
     * (JourneyMap's map, #817).
     */
    private static final class ButtonWidget extends net.minecraft.client.gui.components.Button implements org.kylebeep.legacyconnector.client.LegacyWidgets.Added {
        private final GuiScreen view;
        private GuiButton button;

        @Override
        public boolean mcc$shown() {
            return visible && button != null && button.visible;
        }

        @Override
        public Object mcc$button() {
            return button;
        }

        @Override
        public Object mcc$view() {
            return view;
        }

        private boolean inRow;

        @Override
        public void mcc$inRow() {
            inRow = true;
        }

        ButtonWidget(GuiScreen view, GuiButton button) {
            super(button.xPosition, button.yPosition, button.width, button.height, Component.literal(button.displayString == null ? "" : button.displayString), b -> {}, DEFAULT_NARRATION);
            this.view = view;
            this.button = button;
        }

        private AbstractContainerScreen<?> window;
        private int windowLeft;

        /** A button placed at the window moves along when the recipe book, which 1.7.10 did not have, pushes the window aside. */
        void stayWith(AbstractContainerScreen<?> window) {
            this.window = window;
            this.windowLeft = window.getGuiLeft();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (window != null && window.getGuiLeft() != windowLeft) {
                button.xPosition += window.getGuiLeft() - windowLeft;
                windowLeft = window.getGuiLeft();
            }
            if (inRow) {
                button.xPosition = getX();
                button.yPosition = getY();
            }
            setX(button.xPosition);
            setY(button.yPosition);
            setWidth(button.width);
            setHeight(button.height);
            // the widget itself stays visible: an AbstractWidget that is not never renders again, so a button the mod shows later (a tab
            // column hidden until its creative tab is picked) stayed hidden for good
            if (!button.visible) return;
            RenderContext.beginGui(graphics);
            try {
                button.drawButton(Minecraft.getMinecraft(), mouseX, mouseY);
            } catch (RuntimeException | LinkageError ex) {
                button.visible = false;
                LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy button {} failed to draw: {}", button.getClass().getName(), ex.toString());
            } finally {
                RenderContext.end();
            }
        }

        @Override
        public boolean isMouseOver(double mouseX, double mouseY) {
            return button.visible && super.isMouseOver(mouseX, mouseY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
            if (mouseButton != 0 || !button.mousePressed(Minecraft.getMinecraft(), (int) mouseX, (int) mouseY)) return false;
            onPress();
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scanCode, int modifiers) {
            if (isFocused() && button.enabled && (key == 257 || key == 32 || key == 335)) {
                onPress();
                return true;
            }
            return false;
        }

        @Override
        public void onPress() {
            var pre = new GuiScreenEvent.ActionPerformedEvent.Pre(view, button, view.mcc$buttons());
            var screen = net.minecraft.client.Minecraft.getInstance().screen;
            try {
                if (MinecraftForge.EVENT_BUS.post(pre)) return;
                pre.button.playPressSound(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE);
                // Forge posted Post only while the screen was still open: a handler of the base event that opened another screen in Pre
                // (an inventory tab) would otherwise run again and reopen it
                if (net.minecraft.client.Minecraft.getInstance().screen != screen) return;
                if (!(view instanceof View)) {
                    view.mcc$actionPerformed(pre.button); // a mod's own version of this screen
                    if (net.minecraft.client.Minecraft.getInstance().screen != screen) return;
                }
                MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.ActionPerformedEvent.Post(view, pre.button, view.mcc$buttons()));
            } catch (RuntimeException | LinkageError ex) {
                LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy button action failed: {}", ex.toString());
            }
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            button.mouseReleased((int) mouseX, (int) mouseY);
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
