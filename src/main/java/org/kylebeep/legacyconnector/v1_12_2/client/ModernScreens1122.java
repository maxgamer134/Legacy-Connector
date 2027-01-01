package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainerCreative;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiInventory;
import legacyconnector.v1_12_2.net.minecraft.client.gui.recipebook.GuiRecipeBook;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.ModernContainer1122;

/**
 * Legacy stand-ins for the game's own screens, typed as the 1.12.2 class each one replaces, so mods' screen event handlers that test
 * {@code instanceof GuiInventory}, {@code GuiContainerCreative}, {@code GuiContainer} or {@code GuiMainMenu} find them and read the
 * position, size, slots and recipe book of the modern screen. Other screens get the plain {@link ScreenEvents1122.View}. A stand-in holds its
 * screen strongly: a mod's screen returns to it after any time (see {@link org.kylebeep.legacyconnector.core.client.LegacyScreenView}).
 */
public final class ModernScreens1122 {
    private ModernScreens1122() {}

    static GuiScreen viewOf(Screen screen) {
        try {
            if (screen instanceof TitleScreen) return new MainMenuView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.PauseScreen) return new PauseView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.ShareToLanScreen) return new ShareToLanView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.options.OptionsScreen) return new OptionsView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen) return new VideoView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.options.ChatOptionsScreen) return new ChatOptionsView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.options.SkinCustomizationScreen) return new SkinView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.options.LanguageSelectScreen) return new LanguageView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.packs.PackSelectionScreen && ScreenEvents1122.textKey(screen.getTitle()).equals("resourcePack.title")) return new PacksView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen) return new MultiplayerView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.DeathScreen) return new GameOverView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen ds) return new DisconnectedView(ds);
            if (screen instanceof net.neoforged.neoforge.client.gui.ModListScreen list) return new ModListView(list);
            // the old screen's key list, Reset All and Done are a screen of their own today
            if (screen instanceof net.minecraft.client.gui.screens.options.controls.ControlsScreen || screen instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen) return new ControlsView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen ws) return new WorldSelectionView(ws);
            if (screen instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create) return createWorld(create);
            if (screen instanceof net.minecraft.client.gui.screens.options.SoundOptionsScreen) return new SoundOptionsView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.InBedChatScreen) return new SleepView(screen);
            if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) return new ChatView(screen);
            if (screen instanceof CreativeModeInventoryScreen cs) return new CreativeView(cs);
            if (screen instanceof InventoryScreen is) return new InventoryView(is);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen ms) return new MerchantView(ms);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.CraftingScreen cs) return new CraftingView(cs);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.HopperScreen hs) return new HopperView(hs);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.BrewingStandScreen bs) return new BrewingView(bs);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.BeaconScreen bs
                    && ModernContainer1122.of(bs.getMenu()) instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBeacon beacon) return new BeaconView(bs, beacon);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.HorseInventoryScreen hs) {
                HorseView view = HorseView.of(hs);
                if (view != null) return view;
            }
            if (screen instanceof net.minecraft.client.gui.screens.inventory.SignEditScreen) {
                EditSignView view = EditSignView.of(screen);
                if (view != null) return view;
            }
            if (screen instanceof AbstractContainerScreen<?> acs) {
                // barrels, smokers and other mods' chests too: mods ask for the class of the window
                var container = ModernContainer1122.of(acs.getMenu());
                if (container instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerChest chest && player() != null) return new ChestView(acs, chest);
                if (container instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerFurnace furnace && player() != null) return new FurnaceView(acs, furnace);
                if (container instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerRepair repair && player() != null) return new RepairView(acs, repair);
                if (container instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerDispenser dispenser && player() != null) return new DispenserView(acs, dispenser);
                if (container instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerShulkerBox box && player() != null) return new ShulkerBoxView(acs, box);
                if (container instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment table && player() != null) return new EnchantmentView(acs, table);
                return new ContainerView(acs);
            }
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").debug("No typed legacy view of {}: {}", screen.getClass().getName(), e.toString());
        }
        return new ScreenEvents1122.View(screen);
    }

    static CreateWorldView createWorld(net.minecraft.client.gui.screens.worldselection.CreateWorldScreen screen) {
        CreateWorldView view = org.kylebeep.legacyconnector.core.client.WorldTypeEditors.view(screen, "1.12.2", () -> new CreateWorldView(screen));
        view.mcc$sync(); // the window may have another size since
        return view;
    }

    /** The mods' world types with their settings screens ({@code WorldType.onCustomizeButton}), by preset. */
    static java.util.Map<net.minecraft.resources.ResourceLocation, org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Type> worldTypes() {
        java.util.Map<net.minecraft.resources.ResourceLocation, org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Type> out = new java.util.HashMap<>();
        for (var type : org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyWorldPresets1122.modTypes()) {
            out.put(type.mcc$presetId(), new org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Type(type.getName(), !type.isCustomizable() ? null
                    : (screen, context) -> org.kylebeep.legacyconnector.core.client.WorldTypeEditors.open(screen, () -> {
                        CreateWorldView view = createWorld(screen);
                        view.selectedIndex = view.shownIndex = type.getId();
                        type.onCustomizeButton(Minecraft.getMinecraft(), view);
                    }), type::onGUICreateWorldPress));
        }
        return out;
    }

    /** The modern create-world screen as GuiCreateWorld, which mods replace with their own. */
    public static final class CreateWorldView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiCreateWorld
            implements ScreenEvents1122.Modern, org.kylebeep.legacyconnector.core.client.WorldTypeEditors.Settings {
        @Override
        public String mcc$options() {
            return chunkProviderSettingsJson;
        }

        @Override
        public void mcc$options(String options) {
            chunkProviderSettingsJson = options;
        }

        private final Screen modern;

        /** The old screen's buttons by their ids, in the fields it kept them in. */
        void mcc$buttons(java.util.Map<Integer, legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton> byId) {
            btnGameMode = byId.get(2);
            btnMoreOptions = byId.get(3);
            btnMapFeatures = byId.get(4);
            btnMapType = byId.get(5);
            btnAllowCommands = byId.get(6);
            btnBonusItems = byId.get(7);
            btnCustomizeType = byId.get(8);
        }

        /** The world type index the modern screen shows; a handler that sets {@link #selectedIndex} to another one picks that type. */
        private int shownIndex;

        CreateWorldView(Screen modern) {
            super(null);
            this.modern = modern;
            init(this, modern);
            shownIndex = selectedIndex;
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        /**
         * 1.12 mods pick the default world type of a new world by setting the create-world screen's {@code selectedIndex} (reflection, from
         * GuiOpenEvent or InitGuiEvent): the type at that index of {@code WorldType.WORLD_TYPES} becomes the modern screen's world preset (a
         * mod's type is offered as its generated preset, 1.12's own types as vanilla's). Done once the modern screen lists its presets.
         */
        void mcc$applySelection() {
            if (selectedIndex == shownIndex || !(modern instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create)) return;
            var types = legacyconnector.v1_12_2.net.minecraft.world.WorldType.WORLD_TYPES;
            var type = selectedIndex >= 0 && selectedIndex < types.length ? types[selectedIndex] : null;
            if (type == null) {
                shownIndex = selectedIndex;
                return;
            }
            net.minecraft.resources.ResourceLocation wanted = switch (type.getName()) {
                case "default" -> net.minecraft.resources.ResourceLocation.withDefaultNamespace("normal");
                case "flat" -> net.minecraft.resources.ResourceLocation.withDefaultNamespace("flat");
                case "largeBiomes" -> net.minecraft.resources.ResourceLocation.withDefaultNamespace("large_biomes");
                case "amplified" -> net.minecraft.resources.ResourceLocation.withDefaultNamespace("amplified");
                case "debug_all_block_states" -> net.minecraft.resources.ResourceLocation.withDefaultNamespace("debug_all_block_states");
                default -> type.mcc$owner == null ? null : type.mcc$presetId();
            };
            var state = create.getUiState();
            var all = new java.util.ArrayList<>(state.getNormalPresetList());
            all.addAll(state.getAltPresetList());
            if (all.isEmpty()) return; // not listed yet: tried again when the screen is set up
            shownIndex = selectedIndex;
            if (wanted == null) return;
            for (var entry : all) {
                var key = entry.preset().unwrapKey();
                if (key.isPresent() && key.get().location().equals(wanted)) {
                    String settings = chunkProviderSettingsJson; // set along with the type: only the button emptied them
                    state.setWorldType(entry);
                    chunkProviderSettingsJson = settings;
                    return;
                }
            }
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("World type {} picked for the create-world screen is not offered as a world preset ({})",
                    type.getName(), wanted);
        }
    }

    /**
     * The modern sign editor as GuiEditSign with the sign it edits: a mod that has the text already cancels its GuiOpenEvent, writes the lines into the
     * tile entity (it finds that field by its type) and sends them itself. Only for the front, which is all 1.12.2's sign had; a hanging sign's editor is
     * none of 1.12.2's.
     */
    public static final class EditSignView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiEditSign implements ScreenEvents1122.Modern {
        private final Screen modern;

        private EditSignView(Screen modern, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign sign) {
            super(sign);
            this.modern = modern;
            init(this, modern);
        }

        static EditSignView of(Screen modern) {
            Class<?> owner = net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen.class;
            if (!Boolean.TRUE.equals(Fields1122.get(owner, modern, "isFrontText"))
                    || !(Fields1122.get(owner, modern, "sign") instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) || sign.getLevel() == null) return null;
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(sign.getLevel());
            return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(world, sign)
                    instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign tile ? new EditSignView(modern, tile) : null;
        }

        /** The modern editor sends its own text when it closes. */
        @Override
        public void onGuiClosed() {
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            setGuiSize(modern.width, modern.height);
        }
    }

    /** The modern "Connection lost" screen as GuiDisconnected, with its heading, reason and the screen before it (mods read them or put their own in its place). */
    public static final class DisconnectedView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiDisconnected implements ScreenEvents1122.Modern {
        private final Screen modern;

        DisconnectedView(net.minecraft.client.gui.screens.DisconnectedScreen modern) {
            super(Fields1122.get(net.minecraft.client.gui.screens.DisconnectedScreen.class, modern, "parent") instanceof Screen last
                    ? ScreenEvents1122.legacyOf(last) : null, modern.getTitle().getString(), Fields1122.legacy(modern.details.reason()));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            setGuiSize(modern.width, modern.height);
        }
    }

    /** The modern "Open to LAN" screen as GuiShareToLan, which mods replace with their own (they take the parent from it). */
    /** FML's list of mods, which is NeoForge's. */
    public static final class ModListView extends legacyconnector.v1_12_2.net.minecraftforge.fml.client.GuiModList implements ScreenEvents1122.Modern {
        private final Screen modern;

        ModListView(net.neoforged.neoforge.client.gui.ModListScreen modern) {
            super(Fields1122.get(net.neoforged.neoforge.client.gui.ModListScreen.class, modern, "parentScreen") instanceof Screen last ? ScreenEvents1122.legacyOf(last) : null);
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            setGuiSize(modern.width, modern.height);
        }
    }

    public static final class ShareToLanView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiShareToLan implements ScreenEvents1122.Modern {
        private final Screen modern;

        ShareToLanView(Screen modern) {
            super(Fields1122.get(net.minecraft.client.gui.screens.ShareToLanScreen.class, modern, "lastScreen") instanceof Screen last
                    ? ScreenEvents1122.legacyOf(last) : null);
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            setGuiSize(modern.width, modern.height);
        }
    }

    /** The modern sound options as GuiScreenOptionsSounds, which mods with their own volume sliders put a chooser in front of. */
    public static final class SoundOptionsView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenOptionsSounds implements ScreenEvents1122.Modern {
        private final Screen modern;

        SoundOptionsView(Screen modern) {
            super(null, null);
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }
    }

    /** The modern chat as GuiChat: mods ignore their keys while it is open (IC2's jetpack flew when its key was typed). */
    public static final class ChatView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiChat implements ScreenEvents1122.Modern {
        private final Screen modern;

        ChatView(Screen modern) {
            this.modern = modern;
            init(this, modern);
            // mods that decorate the chat read its input field: an empty one stands in
            inputField = new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiTextField(0, fontRenderer, 4, modern.height - 12, modern.width - 4, 12);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }
    }

    /** The chat of a sleeping player as GuiSleepMP; its Leave Bed button is the modern screen's. */
    public static final class SleepView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiSleepMP implements ScreenEvents1122.Modern {
        private final Screen modern;

        SleepView(Screen modern) {
            this.modern = modern;
            init(this, modern);
            inputField = new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiTextField(0, fontRenderer, 4, modern.height - 12, modern.width - 4, 12);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }
    }

    /** The world list a create-world screen was opened from (a new one when there is none: the first world). */
    static Screen worldListOf(Screen createWorld) {
        try {
            var field = net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.class.getDeclaredField("lastScreen");
            field.setAccessible(true);
            if (field.get(createWorld) instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen list) return list;
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").debug("No parent of the create-world screen: {}", e.toString());
        }
        return new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(new net.minecraft.client.gui.screens.TitleScreen());
    }

    private static EntityPlayer player() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer ep ? ep : null;
    }

    /** The old screen for the one a game's screen was opened from, or null. */
    private static GuiScreen before(Screen modern) {
        for (Class<?> c = modern.getClass(); c != null && c != Screen.class; c = c.getSuperclass()) {
            if (Fields1122.get(c, modern, "lastScreen") instanceof Screen last) return ScreenEvents1122.legacyOf(last);
        }
        return null;
    }

    /** The options. */
    public static final class OptionsView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiOptions implements ScreenEvents1122.Modern {
        private final Screen modern;

        OptionsView(Screen modern) {
            super(before(modern), Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The video settings. */
    public static final class VideoView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiVideoSettings implements ScreenEvents1122.Modern {
        private final Screen modern;

        VideoView(Screen modern) {
            super(before(modern), Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The chat settings. */
    public static final class ChatOptionsView extends legacyconnector.v1_12_2.net.minecraft.client.gui.ScreenChatOptions implements ScreenEvents1122.Modern {
        private final Screen modern;

        ChatOptionsView(Screen modern) {
            super(before(modern), Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The skin settings. */
    public static final class SkinView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiCustomizeSkin implements ScreenEvents1122.Modern {
        private final Screen modern;

        SkinView(Screen modern) {
            super(before(modern));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The language list. */
    public static final class LanguageView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiLanguage implements ScreenEvents1122.Modern {
        private final Screen modern;

        LanguageView(Screen modern) {
            super(before(modern), Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()), Minecraft.getMinecraft().getLanguageManager());
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The resource packs (a data pack list of world creation has the same class today, {@link #viewOf} leaves that out). */
    public static final class PacksView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenResourcePacks implements ScreenEvents1122.Modern {
        private final Screen modern;

        PacksView(Screen modern) {
            super(null);
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The server list; its chosen server is read from the modern one ({@code GuiMultiplayer.mcc$get$selectedServer}). */
    public static final class MultiplayerView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMultiplayer implements ScreenEvents1122.Modern {
        private final Screen modern;

        MultiplayerView(Screen modern) {
            super(before(modern));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /** The death screen with its cause, which mods replace or put a button on. */
    public static final class GameOverView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiGameOver implements ScreenEvents1122.Modern {
        private final Screen modern;

        GameOverView(Screen modern) {
            super(Fields1122.get(net.minecraft.client.gui.screens.DeathScreen.class, modern, "causeOfDeath") instanceof net.minecraft.network.chat.Component cause
                    ? Fields1122.legacy(cause) : null);
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    private static void init(GuiScreen view, Screen modern) {
        view.mcc$initView(Minecraft.getMinecraft(), modern.width, modern.height);
    }

    /** What the container stand-ins share: the modern screen's position and size, its slots and hovered slot. */
    private static final class Link implements GuiContainer.Host {
        private final AbstractContainerScreen<?> modern;
        /** The creative stand-in keeps its own {@code GuiContainerCreative.ContainerCreative} (mods cast {@code inventorySlots} to it and edit {@code itemList}). */
        boolean keepContainer;

        Link(AbstractContainerScreen<?> modern) {
            this.modern = modern;
        }

        AbstractContainerScreen<?> get() {
            return modern;
        }

        @Override
        public AbstractContainerScreen<?> mcc$containerScreen() {
            return modern;
        }

        @Override
        public void mcc$renderContainer(int mouseX, int mouseY, float partialTicks) {
        }

        @Override
        public void mcc$renderTooltip(int mouseX, int mouseY) {
        }

        @Override
        public Slot mcc$hoveredSlot() {
            var s = modern;
            if (s == null || s.getSlotUnderMouse() == null) return null;
            var view = ModernContainer1122.of(s.getMenu());
            int i = s.getSlotUnderMouse().index;
            return i >= 0 && i < view.inventorySlots.size() ? view.inventorySlots.get(i) : null;
        }

        /** Copies the modern screen's state into the stand-in (called whenever the stand-in is handed to legacy code). */
        void sync(GuiContainer view) {
            var s = modern;
            if (s == null) return;
            view.setGuiSize(s.width, s.height);
            if (keepContainer) ModernContainer1122.follow(view.inventorySlots, s.getMenu());
            else view.inventorySlots = ModernContainer1122.of(s.getMenu());
            view.mcc$setSize(s.getXSize(), s.getYSize());
            view.mcc$setOrigin(s.getGuiLeft(), s.getGuiTop());
        }
    }

    /**
     * The modern world list as GuiWorldSelection: its {@code selectionList} mirrors the modern list's worlds (in the modern order),
     * position, scroll and selection, so mods that draw over the list or read its entries find them where the modern list has them.
     */
    public static final class WorldSelectionView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiWorldSelection implements ScreenEvents1122.Modern {
        private final Screen modern;

        WorldSelectionView(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen modern) {
            super(null);
            this.modern = modern;
            init(this, modern);
            mcc$sync();
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s == null) return;
            setGuiSize(s.width, s.height);
            if (prevScreen == null) {
                Object last = Fields1122.get(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class, s, "lastScreen");
                if (last instanceof Screen ls) prevScreen = ScreenEvents1122.legacyOf(ls);
            }
            if (!(Fields1122.get(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class, s, "list")
                    instanceof net.minecraft.client.gui.screens.worldselection.WorldSelectionList list)) return;
            int itemHeight = Fields1122.getInt(net.minecraft.client.gui.components.AbstractSelectionList.class, list, "itemHeight");
            var legacy = mcc$selectionList();
            if (legacy == null || legacy.top != list.getY() || legacy.bottom != list.getBottom() || legacy.width != s.width) {
                legacy = legacyconnector.v1_12_2.net.minecraft.client.gui.GuiListWorldSelection.mcc$mirror(this, Minecraft.getMinecraft(), s.width, s.height,
                        list.getY(), list.getBottom(), itemHeight > 0 ? itemHeight : 36);
                mcc$setSelectionList(legacy);
            }
            java.util.List<legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSummary> worlds = new java.util.ArrayList<>();
            java.util.List<String> names = new java.util.ArrayList<>();
            int selected = -1;
            for (var entry : list.children()) {
                if (!(entry instanceof net.minecraft.client.gui.screens.worldselection.WorldSelectionList.WorldListEntry w)) continue;
                if (!(Fields1122.get(w.getClass(), w, "summary") instanceof net.minecraft.world.level.storage.LevelSummary summary)) continue;
                if (entry == list.getSelected()) selected = worlds.size();
                names.add(summary.getLevelId());
                worlds.add(summaryOf(summary));
            }
            if (!names.equals(legacy.mcc$fileNames())) legacy.mcc$setWorlds(worlds, Minecraft.getMinecraft().getSaveLoader());
            legacy.mcc$setSelected(selected);
            legacy.mcc$setScroll((float) list.getScrollAmount());
        }

        /** A legacy summary of a modern one (no disk access: the size on disk is not known). */
        private static legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSummary summaryOf(net.minecraft.world.level.storage.LevelSummary s) {
            var data = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            data.setString("LevelName", s.getLevelName());
            data.setLong("LastPlayed", s.getLastPlayed());
            data.setBoolean("hardcore", s.isHardcore());
            data.setBoolean("allowCommands", s.hasCommands());
            data.setInteger("GameType", s.getGameMode().getId());
            data.setInteger("version", 19133);
            var version = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(); // to a 1.12.2 mod a world of this game is its own
            version.setString("Name", "1.12.2");
            version.setInteger("Id", 1343);
            data.setTag("Version", version);
            return new legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSummary(new legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo(data),
                    s.getLevelId(), s.getLevelName(), 0L, s.requiresManualConversion());
        }
    }

    /** The modern controls screen as GuiControls; its parent is the stand-in of the screen it returns to. */
    public static final class ControlsView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiControls implements ScreenEvents1122.Modern {
        private final Screen modern;

        ControlsView(Screen modern) {
            super(null, Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft()));
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s == null) return;
            setGuiSize(s.width, s.height);
            if (parentScreen == null) {
                Object last = Fields1122.get(net.minecraft.client.gui.screens.options.OptionsSubScreen.class, s, "lastScreen");
                if (last instanceof Screen ls) parentScreen = ScreenEvents1122.legacyOf(ls);
            }
        }
    }

    public static final class PauseView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngameMenu implements ScreenEvents1122.Modern {
        private final Screen modern;

        PauseView(Screen modern) {
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return true;
        }
    }

    public static final class MainMenuView extends GuiMainMenu implements ScreenEvents1122.Modern {
        private final Screen modern;

        MainMenuView(Screen modern) {
            this.modern = modern;
            init(this, modern);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }
    }

    public static class ContainerView extends GuiContainer implements ScreenEvents1122.Modern {
        private final Link link;

        ContainerView(AbstractContainerScreen<?> modern) {
            super(ModernContainer1122.of(modern.getMenu()));
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = link.get();
            return s != null && s.isPauseScreen();
        }
    }

    public static final class InventoryView extends GuiInventory implements ScreenEvents1122.Modern {
        private final Link link;

        InventoryView(InventoryScreen modern) {
            super(player());
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            mcc$setRecipeBook(GuiRecipeBook.mcc$of(modern.getRecipeBookComponent()));
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class CreativeView extends GuiContainerCreative implements ScreenEvents1122.Modern {
        private final Link link;
        private final CreativeSearch search;

        CreativeView(CreativeModeInventoryScreen modern) {
            super(player());
            // Legacy callers may fetch CREATIVE_TAB_ARRAY before asking for the index.
            // Ensure the sentinel is already present in that array snapshot.
            UnknownCreativeTab.INSTANCE.getTabIndex();
            this.link = new Link(modern);
            this.link.keepContainer = true;
            ((GuiContainerCreative.ContainerCreative) inventorySlots).mcc$attachModern(modern.getMenu(), new CreativeItems(modern.getMenu().items));
            this.search = new CreativeSearch(modern);
            mcc$setSearchField(search);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        /** The legacy index of the selected tab, or a distinct stand-in for a modern-only tab. */
        @Override
        public int getSelectedTabIndex() {
            int index = legacyIndex(selectedTab());
            return index >= 0 ? index : UnknownCreativeTab.INSTANCE.getTabIndex();
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
            search.sync();
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    /** A modern-only creative tab is distinct from every actual 1.12 tab. */
    private static final class UnknownCreativeTab {
        static final CreativeTabs INSTANCE = new CreativeTabs("legacyconnector_unknown_modern_tab");
    }

    /** Legacy list operations act directly on the native creative menu's results. */
    private static final class CreativeItems extends legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> {
        private final java.util.List<net.minecraft.world.item.ItemStack> items;

        CreativeItems(java.util.List<net.minecraft.world.item.ItemStack> items) {
            this.items = items;
        }

        @Override public int size() { return items.size(); }
        @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack get(int index) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(items.get(index));
        }
        @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack set(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack value) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(items.set(index, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(java.util.Objects.requireNonNull(value))));
        }
        @Override public void add(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack value) {
            items.add(index, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(java.util.Objects.requireNonNull(value)));
        }
        @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack remove(int index) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(items.remove(index));
        }
        @Override public void clear() { items.clear(); }
    }

    /** A 1.12 GuiTextField view of the actual modern creative search widget. */
    private static final class CreativeSearch extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiTextField {
        private final CreativeModeInventoryScreen screen;
        private static volatile java.lang.reflect.Field searchBoxField;

        CreativeSearch(CreativeModeInventoryScreen screen) {
            super(0, null, 0, 0, 80, 9);
            this.screen = screen;
        }

        private net.minecraft.client.gui.components.EditBox box() {
            CreativeModeInventoryScreen current = screen;
            if (current == null) return null;
            try {
                var f = searchBoxField;
                if (f == null) {
                    f = CreativeModeInventoryScreen.class.getDeclaredField("searchBox");
                    f.setAccessible(true);
                    searchBoxField = f;
                }
                return (net.minecraft.client.gui.components.EditBox) f.get(current);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }

        void sync() {
            var box = box();
            if (box == null) return;
            x = box.getX(); y = box.getY(); width = box.getWidth(); height = box.getHeight();
        }

        @Override public String getText() {
            var box = box();
            return box == null ? super.getText() : box.getValue();
        }

        @Override public void setText(String value) {
            var box = box();
            if (box == null) super.setText(value);
            else box.setValue(value == null ? "" : value);
        }
    }

    public static final class ChestView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiChest implements ScreenEvents1122.Modern {
        private final Link link;

        ChestView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerChest container) {
            super(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player()), container.getLowerChestInventory());
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class FurnaceView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiFurnace implements ScreenEvents1122.Modern {
        private final Link link;

        FurnaceView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerFurnace container) {
            super(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player()), container.getSlot(0).inventory);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class CraftingView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiCrafting implements ScreenEvents1122.Modern {
        private final Link link;

        CraftingView(AbstractContainerScreen<?> modern) {
            super(null, null);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            if (modern instanceof net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener r) mcc$setRecipeBook(GuiRecipeBook.mcc$of(r.getRecipeBookComponent()));
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    /** An anvil, the game's or another mod's that extends it, as GuiRepair. */
    public static final class RepairView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiRepair implements ScreenEvents1122.Modern {
        private final Link link;

        RepairView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerRepair container) {
            super(container, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player()));
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class DispenserView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiDispenser implements ScreenEvents1122.Modern {
        private final Link link;

        DispenserView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerDispenser container) {
            super(container, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player()), container.getSlot(0).inventory);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class ShulkerBoxView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiShulkerBox implements ScreenEvents1122.Modern {
        private final Link link;

        ShulkerBoxView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerShulkerBox container) {
            super(container, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player()), container.getSlot(0).inventory);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class EnchantmentView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiEnchantment implements ScreenEvents1122.Modern {
        private final Link link;

        EnchantmentView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment container) {
            super(container, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player()), modern.getTitle().getString());
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class HopperView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiHopper implements ScreenEvents1122.Modern {
        private final Link link;

        HopperView(AbstractContainerScreen<?> modern) {
            super(null, null);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class BrewingView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiBrewingStand implements ScreenEvents1122.Modern {
        private final Link link;

        BrewingView(AbstractContainerScreen<?> modern) {
            super(null, null);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class BeaconView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiBeacon implements ScreenEvents1122.Modern {
        private final Link link;

        BeaconView(AbstractContainerScreen<?> modern, legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBeacon container) {
            super(container);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class HorseView extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiScreenHorseInventory implements ScreenEvents1122.Modern {
        private final Link link;

        private HorseView(net.minecraft.client.gui.screens.inventory.HorseInventoryScreen modern, legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse horse) {
            super(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(
                    legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft())),
                    new org.kylebeep.legacyconnector.v1_12_2.gui.HorseMenuInventory1122(modern.getMenu(), modern.getTitle().getString()), horse);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        /** Null for a mount 1.12.2 has no horse class for (a camel opens the same screen): that one stays a plain container screen. */
        static HorseView of(net.minecraft.client.gui.screens.inventory.HorseInventoryScreen modern) {
            Object ridden = Fields1122.get(net.minecraft.client.gui.screens.inventory.HorseInventoryScreen.class, modern, "horse");
            return ridden instanceof net.minecraft.world.entity.Entity e && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(e)
                    instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse horse ? new HorseView(modern, horse) : null;
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static final class MerchantView extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMerchant implements ScreenEvents1122.Modern {
        private final Link link;

        MerchantView(net.minecraft.client.gui.screens.inventory.MerchantScreen modern) {
            super(null, legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMerchant.mcc$clientMerchant(modern.getMenu(), modern.getTitle()), null);
            this.link = new Link(modern);
            init(this, modern);
            mcc$attach(link);
            link.sync(this);
        }

        @Override
        public Screen mcc$modern() {
            return link.get();
        }

        @Override
        public void mcc$sync() {
            link.sync(this);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    private static java.lang.reflect.Field selectedTabField;

    private static net.minecraft.world.item.CreativeModeTab selectedTab() {
        try {
            if (selectedTabField == null) {
                var f = CreativeModeInventoryScreen.class.getDeclaredField("selectedTab");
                f.setAccessible(true);
                selectedTabField = f;
            }
            return (net.minecraft.world.item.CreativeModeTab) selectedTabField.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The legacy tab a modern tab stands for: the vanilla groups by their 1.12 names, the mods' tabs by the id the bridge gave them. */
    static int legacyIndex(net.minecraft.world.item.CreativeModeTab tab) {
        if (tab == null) return -1;
        var key = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        if (key == null) return -1;
        String label = switch (key.toString()) {
            case "minecraft:building_blocks" -> "buildingBlocks";
            case "minecraft:functional_blocks", "minecraft:colored_blocks", "minecraft:natural_blocks" -> "decorations";
            case "minecraft:redstone_blocks" -> "redstone";
            case "minecraft:food_and_drinks" -> "food";
            case "minecraft:tools_and_utilities" -> "tools";
            case "minecraft:combat" -> "combat";
            case "minecraft:ingredients", "minecraft:spawn_eggs" -> "misc";
            case "minecraft:search" -> "search";
            default -> null;
        };
        java.util.List<CreativeTabs> tabs;
        synchronized (CreativeTabs.mcc$TABS) {
            tabs = new java.util.ArrayList<>(CreativeTabs.mcc$TABS);
        }
        for (CreativeTabs t : tabs) {
            if (t == null || t.getTabLabel() == null) continue;
            if (label != null) {
                if (label.equals(t.getTabLabel())) return t.getTabIndex();
            } else if (key.getNamespace().equals("legacyconnector")
                    && key.getPath().equals("legacy12_" + org.kylebeep.legacyconnector.core.Ids.normalizePath(t.getTabLabel()).replace('/', '_').replace('.', '_'))) {
                return t.getTabIndex();
            }
        }
        return -1;
    }
}
