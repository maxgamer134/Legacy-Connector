package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;

/**
 * Minecraft fields a legacy mod's mixin {@code @Shadow}s that 1.21.1 retyped or removed ({@code $get$} rows of {@code mc-calls.tsv}):
 * <ul>
 *   <li>{@code ApplyBonusCount.enchantment}: the enchantment, a {@code Holder} now (Curios adds its fortune bonus when the function's enchantment is
 *   Fortune).</li>
 *   <li>{@code LevelRenderer.needsFullRenderChunkUpdate}: a mod that moved the camera sets it to have the terrain rebuilt around it.</li>
 *   <li>{@code Gui.screenWidth} / {@code screenHeight}: the scaled window size the HUD drew in; 1.21.1 asks the graphics for it each frame
 *   (Structure Gel draws its portal overlay over the whole screen).</li>
 * </ul>
 */
public final class ShadowFields1201 {
    private ShadowFields1201() {}

    private static final VarHandle BONUS_ENCHANTMENT = handle(ApplyBonusCount.class, "enchantment", Holder.class);

    private static VarHandle handle(Class<?> owner, String name, Class<?> type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static final VarHandle SYNCED_HOLDER = handle(net.minecraft.network.syncher.SynchedEntityData.class, "entity",
            net.minecraft.network.syncher.SyncedDataHolder.class);

    /** 1.20.1 {@code SynchedEntityData.entity}: the holder of the data, which 1.21.1 types as an interface; null when that is no entity. */
    public static net.minecraft.world.entity.Entity syncedEntity(net.minecraft.network.syncher.SynchedEntityData data) {
        return SYNCED_HOLDER != null && SYNCED_HOLDER.get(data) instanceof net.minecraft.world.entity.Entity entity ? entity : null;
    }

    /** 1.20.1 {@code ApplyBonusCount.enchantment}. */
    @SuppressWarnings("unchecked")
    public static LegacyEnchantment bonusEnchantment(ApplyBonusCount function) {
        Holder<Enchantment> holder = BONUS_ENCHANTMENT == null ? null : (Holder<Enchantment>) BONUS_ENCHANTMENT.get(function);
        return holder == null ? null : LegacyEnchantments.legacy(holder);
    }

    /**
     * 1.19.2 {@code ItemRenderer.blitOffset} (a GUI item drew at z {@code 100 + blitOffset}; the shadow moved with the GUI item drawing to
     * {@code GuiGraphics}): 1.21.1 draws a GUI item at pose z 150, so 50 puts what a mod draws "over the item" over it again (Supplementaries' quiver
     * and ammo overlays).
     */
    public static float guiBlitOffset(Object graphics) {
        return 50.0F;
    }

    /**
     * A write of {@code Gui.screenWidth/screenHeight} (a {@code Gui} subclass setting the size before it draws, Create's overlays): 1.21.1's
     * {@code Gui} keeps no size, and the reads answer the window's scaled size, which is what the overlay wrote.
     */
    public static void setGuiScreenSize(Object gui, int value) {}

    /** 1.20.1 {@code Gui.screenWidth}. */
    public static int guiScreenWidth(Object gui) {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    /** 1.20.1 {@code Gui.screenHeight}. */
    public static int guiScreenHeight(Object gui) {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    /**
     * 1.20.1 {@code LevelRenderer.needsFullRenderChunkUpdate}: 1.21.1 keeps that state in the occlusion graph and has no way to ask it, so a read
     * answers that no update is waiting.
     */
    public static boolean needsTerrainUpdate(Object renderer) {
        return false;
    }

    /** A write of that field: true asks for the full update ({@code needsUpdate()}); false cannot take a requested one back. */
    public static void setNeedsTerrainUpdate(Object renderer, boolean needed) {
        if (needed) ((net.minecraft.client.renderer.LevelRenderer) renderer).needsUpdate();
    }

    private static volatile java.lang.reflect.Field playingJukeboxSongs;

    /**
     * {@code LevelRenderer.playingRecords} (1.20.1; {@code playingJukeboxSongs} since 1.21, the same map of jukebox position to the sound playing
     * there): the renderer's map, which mods read to find the music a jukebox plays (Quark's ambient discs).
     */
    @SuppressWarnings("unchecked")
    public static java.util.Map<net.minecraft.core.BlockPos, net.minecraft.client.resources.sounds.SoundInstance> playingRecords(Object renderer) {
        try {
            java.lang.reflect.Field f = playingJukeboxSongs;
            if (f == null) {
                f = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("playingJukeboxSongs");
                f.setAccessible(true);
                playingJukeboxSongs = f;
            }
            return (java.util.Map<net.minecraft.core.BlockPos, net.minecraft.client.resources.sounds.SoundInstance>) f.get(renderer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new java.util.HashMap<>();
        }
    }
}
