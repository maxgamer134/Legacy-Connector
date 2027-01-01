package org.kylebeep.legacyconnector.v1_16_5.client;

import java.io.File;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/**
 * Screens 1.16.5 mods build themselves whose constructor or factory took other arguments later (forward stage A1 rows of
 * {@code forward/1.16.5/mc-calls.tsv}, section "screens built by mods"). Most rows keep the constructor ({@code =args}, so a mod's subclass of the
 * screen works too) and these helpers supply the arguments 1.21.1 added, chosen to behave as the 1.16.5 screen did. Render thread only.
 */
public final class Screens1165 {
    private Screens1165() {}

    // ------------------------------------------------------------------ ProgressScreen()

    /**
     * {@code new ProgressScreen()}: 1.17 added {@code clearScreenAfterStop}. 1.16's screen closed itself once stopped (outside Realms), which is the
     * {@code true} every 1.21.1 caller but Realms passes.
     */
    public static boolean clearAfterStop() {
        return true;
    }

    // ------------------------------------------------------------------ ReceivingLevelScreen()

    /**
     * {@code new ReceivingLevelScreen()} ("Downloading terrain"): 1.20.5 gave it the condition that closes it. 1.16's screen was closed by the
     * connection once the level and the player were there: the same condition.
     */
    public static BooleanSupplier levelReceived() {
        Minecraft mc = Minecraft.getInstance();
        return () -> mc.level != null && mc.player != null;
    }

    /** The reason 1.20.5 added (it picks the portal art behind the text): 1.16's screen had the plain background. */
    public static ReceivingLevelScreen.Reason otherReason() {
        return ReceivingLevelScreen.Reason.OTHER;
    }

    /** {@code event.setGui(screen)} (until 1.18.1, {@code ScreenOpenEvent.setScreen}): a mod's picture for the loading screen closes as that one would. */
    public static void setOpened(net.neoforged.neoforge.client.event.ScreenEvent.Opening event, Screen screen) {
        event.setNewScreen(screen);
        org.kylebeep.legacyconnector.core.client.LoadingStandIn.answered(event, screen);
    }

    // ------------------------------------------------------------------ signs

    /** {@code new SignEditScreen(sign)}: 1.20 added the side being edited; 1.16 signs had their front only. */
    public static boolean frontText() {
        return true;
    }

    /** {@code new SignEditScreen(sign)}: 1.17 added text filtering; the game's own setting, as 1.21.1's sign editor gets it. */
    public static boolean textFiltering() {
        return Minecraft.getInstance().isTextFilteringEnabled();
    }

    /** {@code player.openTextEdit(sign)}: 1.20 added the side. */
    public static void openTextEdit(LocalPlayer player, SignBlockEntity sign) {
        player.openTextEdit(sign, true);
    }

    // ------------------------------------------------------------------ PackSelectionScreen(parent, repository, output, packDir, title)

    /**
     * 1.19 dropped the parent screen: 1.16's {@code onClose} committed the selection to the output and then showed the parent, 1.21.1's only commits
     * (the output goes back itself). The output given to 1.21.1 does both.
     */
    public static Consumer<PackRepository> packOutput(Screen parent, Consumer<PackRepository> output) {
        pendingPackParent = parent;
        return repository -> {
            if (output != null) output.accept(repository);
            Minecraft.getInstance().setScreen(parent);
        };
    }

    // ------------------------------------------------------------------ PackSelectionScreen fields (1.16 lastScreen, packDir)

    /** The screen each open pack screen returns to: 1.16's {@code lastScreen}; 1.21.1 hands the return to the screen's output callback instead. */
    private static final java.util.Map<net.minecraft.client.gui.screens.packs.PackSelectionScreen, Screen> PACK_PARENTS = new java.util.WeakHashMap<>();
    /** The parent a mod named when it built a pack screen with the 1.16 constructor ({@link #packOutput}), taken by the next pack screen opened. */
    private static Screen pendingPackParent;

    /** Records each pack screen's parent as it opens: the one its mod named, else the screen it opened from (vanilla opens it from its parent). */
    public static void install() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Opening.class, e -> {
            if (e.getNewScreen() instanceof net.minecraft.client.gui.screens.packs.PackSelectionScreen pack && !PACK_PARENTS.containsKey(pack)) {
                PACK_PARENTS.put(pack, pendingPackParent != null ? pendingPackParent : e.getCurrentScreen());
            }
            pendingPackParent = null;
        });
    }

    /** {@code PackScreen.lastScreen}: the screen the pack screen returns to (a mod's accessor of the field reads it here). */
    public static Screen packParent(net.minecraft.client.gui.screens.packs.PackSelectionScreen screen) {
        return PACK_PARENTS.get(screen);
    }

    /** {@code PackScreen.packDir}: a {@code File} in 1.16, a {@code Path} since 1.19. */
    public static File packDirectory(net.minecraft.client.gui.screens.packs.PackSelectionScreen screen) {
        Path dir = net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(net.minecraft.client.gui.screens.packs.PackSelectionScreen.class, screen, "packDir");
        return dir == null ? null : dir.toFile();
    }

    /** The pack folder: a {@code Path} since 1.19. */
    public static Path packPath(File packDir) {
        return packDir.toPath();
    }

    // ------------------------------------------------------------------ CreativeModeInventoryScreen(player)

    /** The client player the screen is for (1.19.3 typed it {@code LocalPlayer}; only the client player ever opened it). */
    public static LocalPlayer localPlayer(Player player) {
        return player instanceof LocalPlayer local ? local : Minecraft.getInstance().player;
    }

    /** The features the server enabled (1.19.3 hides items of disabled features), as the 1.21.1 inventory passes them. */
    public static FeatureFlagSet enabledFeatures(Player player) {
        LocalPlayer local = localPlayer(player);
        return local != null && local.connection != null ? local.connection.enabledFeatures() : FeatureFlags.DEFAULT_FLAGS;
    }

    /** Whether the operator items tab shows (1.19.3), the game's own option. */
    public static boolean operatorTab() {
        return Minecraft.getInstance().options.operatorItemsTab().get();
    }

    // ------------------------------------------------------------------ screens 1.21.1 opens itself

    /**
     * {@code new ConnectScreen(parent, minecraft, host, port)}: 1.16 connected from the constructor; 1.20 made it {@code startConnecting}, which opens
     * the screen itself. Returns that screen, so the mod's following {@code setScreen} shows it again.
     */
    public static ConnectScreen connectScreen(Screen parent, Minecraft minecraft, String host, int port) {
        ServerAddress address = new ServerAddress(host, port);
        ServerData data = new ServerData(host, address.toString(), ServerData.Type.OTHER);
        ConnectScreen.startConnecting(parent, minecraft, address, data, false, null);
        return minecraft.screen instanceof ConnectScreen c ? c : null;
    }

    /**
     * {@code CreateWorldScreen.createFresh(parent)} (1.16: {@code create}): 1.19 made it {@code openFresh(minecraft, parent)}, which loads the
     * world presets and opens the screen. Returns that screen (null if loading failed), so the mod's following {@code setScreen} shows it again.
     */
    public static CreateWorldScreen createWorldScreen(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        CreateWorldScreen.openFresh(mc, parent);
        return mc.screen instanceof CreateWorldScreen c ? c : null;
    }
}
