package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot;

/**
 * Client places of 1.7.10's coremod sites (third part of the catalog, after {@link CoremodSites} and {@link CoremodSitesWorld}): options,
 * chat, music, sound volume/pitch/range, texture animation tick, the opacity of invisible entities, the tool check of block breaking, block
 * changes sent by the server and the slot drawing of container screens. Client classes only: initialised on the client, by the start report
 * ({@link #touch}) or by the first mixin that asks. Every place is keyed by the 1.7.10 method; no mod is known here.
 *
 * <p>Views offered: legacy shim objects of the modern values ({@code SoundHandler.mcc$legacy} for sounds, {@code IChatComponent.mcc$fromModern},
 * {@code ItemStack.mcc$wrap}, {@code EntityBridge.wrap}, {@code BlockBridge}). Container slot places only offer a {@code GuiContainer} and
 * {@code Slot} where the screen hosts a legacy GUI ({@code LegacyMenu} with a {@code LegacySlot}): the game's own screens have no legacy
 * container view, so their slots are left alone rather than given made-up ones.</p>
 */
public final class CoremodSitesClient {
    private CoremodSitesClient() {}

    private static final Class<?> ENTITY = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
    private static final Class<?> STACK = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
    private static final Class<?> GUI_CONTAINER = legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer.class;
    private static final Class<?> SLOT = legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class;
    private static final Class<?> SETTINGS = legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.class;
    private static final Class<?> ISOUND = legacyconnector.v1_7_10.net.minecraft.client.audio.ISound.class;
    private static final Class<?> POOL = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundPoolEntry.class;
    private static final Class<?> CATEGORY = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory.class;

    private static final String MC = "net/minecraft/client/Minecraft.";
    private static final String GAME_SETTINGS = "net/minecraft/client/settings/GameSettings.";
    private static final String NEW_CHAT = "net/minecraft/client/gui/GuiNewChat.func_146234_a(Lnet/minecraft/util/IChatComponent;I)V";
    private static final String SOUND_MANAGER = "net/minecraft/client/audio/SoundManager.";
    private static final String DRAW_SLOT = "net/minecraft/client/gui/inventory/GuiContainer.func_146977_a(Lnet/minecraft/inventory/Slot;)V";

    /** Minecraft.runTick: stands in for {@code renderEngine.tick()} (the texture animation step). Value: the texture manager. */
    public static final Site TEXTURE_TICK = CoremodSites.site("texture animation tick",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.ITickable.class}, MC + "func_71407_l()V#replace:func_110550_d()V");

    /**
     * Minecraft.refreshResources: hooks add packs to the new list, behind the default packs (the player's follow), and right before the resource manager
     * loads it (behind the player's: they win over everything). Value: the list.
     */
    public static final Site RESOURCE_PACKS = CoremodSites.site("resource packs refreshed", new Class<?>[] {java.util.ArrayList.class},
            MC + "func_110436_a()V#after:astore 1",
            // a hook given the list right where it is made (it keeps a copy on the stack)
            MC + "func_110436_a()V#after:invokestatic com/google/common/collect/Lists.newArrayList(Ljava/lang/Iterable;)Ljava/util/ArrayList;");
    public static final Site RESOURCE_PACKS_FORCED = CoremodSites.site("resource packs loaded", new Class<?>[] {java.util.ArrayList.class},
            MC + "func_110436_a()V#after:getfield net/minecraft/client/Minecraft.field_110451_am Lnet/minecraft/client/resources/IReloadableResourceManager;");

    /** Minecraft.getAmbientMusicType: the hook answers the background music type. Value: the game. */
    public static final Site MUSIC_TYPE = CoremodSites.site("background music choice",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.Minecraft.class},
            MC + "func_147109_W()Lnet/minecraft/client/audio/MusicTicker$MusicType;#tail")
            .returns(legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.class);

    /** GameSettings.loadOptions, after the key bindings were re-hashed. Value: the options. */
    public static final Site OPTIONS_LOADED = CoremodSites.site("options loaded", new Class<?>[] {SETTINGS},
            GAME_SETTINGS + "func_74300_a()V#after:invokestatic net/minecraft/client/settings/KeyBinding.func_74508_b()V");

    /** GameSettings.saveOptions, when the file is opened (before the lines are written). Value: the options. */
    public static final Site OPTIONS_SAVING = CoremodSites.site("options saved", new Class<?>[] {SETTINGS}, GAME_SETTINGS + "func_74303_b()V#after:aload 1");

    /** GuiNewChat.printChatMessageWithOptionalDeletion, first and last thing. Values: the message, its line id (0: none). */
    public static final Site CHAT_ADDED_START = CoremodSites.site("chat message added (start)",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.class, int.class}, NEW_CHAT + "#head");
    public static final Site CHAT_ADDED_END = CoremodSites.site("chat message added (end)",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.class, int.class}, NEW_CHAT + "#tail");

    /** SoundManager.getNormalizedVolume: the hook answers a playing sound's volume. Values: sound, its pool entry (the sound file), category. */
    public static final Site SOUND_VOLUME = CoremodSites.site("sound volume", new Class<?>[] {ISOUND, POOL, CATEGORY},
            SOUND_MANAGER + "func_148594_a(Lnet/minecraft/client/audio/ISound;Lnet/minecraft/client/audio/SoundPoolEntry;Lnet/minecraft/client/audio/SoundCategory;)F"
                    + "#replace:func_148595_a(Lnet/minecraft/client/audio/SoundCategory;)F").returns(float.class);

    /** SoundManager.getNormalizedPitch: the hook answers a playing sound's pitch. Values: sound, its pool entry. */
    public static final Site SOUND_PITCH = CoremodSites.site("sound pitch", new Class<?>[] {ISOUND, POOL},
            SOUND_MANAGER + "func_148606_a(Lnet/minecraft/client/audio/ISound;Lnet/minecraft/client/audio/SoundPoolEntry;)F#replace:func_148650_b()D")
            .returns(float.class);

    /** SoundManager.playSound: the 16 blocks a linear sound is heard at (before the loud-sound widening). Values: the distance, the sound. */
    public static final Site SOUND_RANGE = CoremodSites.site("sound attenuation distance", new Class<?>[] {float.class, ISOUND},
            SOUND_MANAGER + "func_148611_c(Lnet/minecraft/client/audio/ISound;)V#after:ldc 16.0").returns(float.class);

    /** RendererLivingEntity.renderModel: the opacity (0.15) of an invisible entity the player may see. Value: the entity. */
    public static final Site INVISIBLE_OPACITY = CoremodSites.site("opacity of a seen invisible entity", new Class<?>[] {ENTITY},
            "net/minecraft/client/renderer/entity/RendererLivingEntity.func_77036_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V#const:0.15")
            .returns(float.class);

    /**
     * PlayerControllerMP.sameToolAndBlock: the hook answers whether the held stack is still the stack the block was being broken with (false starts
     * the breaking over). Values: the held stack, the stack breaking started with.
     */
    public static final Site SAME_BREAKING_TOOL = CoremodSites.site("same tool while breaking a block", new Class<?>[] {STACK, STACK},
            "net/minecraft/client/multiplayer/PlayerControllerMP.func_85182_a(III)Z#replace:func_77973_b()Lnet/minecraft/item/Item;").returns(boolean.class);

    private static final Class<?> CONTROLLER = legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP.class;
    private static final String DIG = "net/minecraft/client/multiplayer/PlayerControllerMP.";
    private static final String HARDNESS = "#value:func_149737_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;III)F";

    /** PlayerControllerMP.clickBlock, first thing: true ends the click there, in creative mode too. Values: the controller, x, y, z, side. */
    public static final Site BLOCK_CLICK = CoremodSites.site("left click on a block (may it)",
            new Class<?>[] {CONTROLLER, int.class, int.class, int.class, int.class}, DIG + "func_78743_b(IIII)V#head-cancel").returns(boolean.class);
    /** PlayerControllerMP.resetBlockRemoving, first thing: the button is let go, or the player digs no more. Value: the controller. */
    public static final Site BLOCK_LEFT = CoremodSites.site("digging ends", new Class<?>[] {CONTROLLER}, DIG + "func_78767_c()V#head-cancel").returns(boolean.class);
    /**
     * PlayerControllerMP.clickBlock and onPlayerDamageBlock: how far one tick gets with the block, as the block answered it. A hook that answers what is
     * dug already, negative, keeps the block whole. Values: that, x, y, z, side, the controller.
     */
    public static final Site DIG_PROGRESS = CoremodSites.site("digging progress of a tick",
            new Class<?>[] {float.class, int.class, int.class, int.class, int.class, CONTROLLER}, DIG + "func_78743_b(IIII)V" + HARDNESS,
            DIG + "func_78759_c(IIII)V" + HARDNESS).returns(float.class);

    private static Object controller() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().playerController;
    }

    public static boolean clickEnds(BlockPos pos, net.minecraft.core.Direction side) {
        return BLOCK_CLICK.active() && BLOCK_CLICK.cancels(controller(), pos.getX(), pos.getY(), pos.getZ(), side.get3DDataValue());
    }

    public static boolean diggingStays() {
        return BLOCK_LEFT.active() && BLOCK_LEFT.cancels(controller());
    }

    public static float digProgress(float own, BlockPos pos, net.minecraft.core.Direction side) {
        return DIG_PROGRESS.active() && DIG_PROGRESS.modify(0, own, pos.getX(), pos.getY(), pos.getZ(), side.get3DDataValue(), controller()) instanceof Float f ? f : own;
    }

    /** WorldClient.invalidateRegionAndSetBlock (a block change the server sent), first thing. Values: x, y, z, the new block, its metadata. */
    public static final Site BLOCK_CHANGE_RECEIVED = CoremodSites.site("block change received from the server",
            new Class<?>[] {int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class, int.class},
            "net/minecraft/client/multiplayer/WorldClient.func_147492_c(IIILnet/minecraft/block/Block;I)Z#head");

    /** GuiContainer's slot drawing, first and last thing (legacy-hosted GUIs). Values: the GUI, the slot. */
    public static final Site SLOT_DRAW_START = CoremodSites.site("container slot drawn (start)", new Class<?>[] {GUI_CONTAINER, SLOT},
            DRAW_SLOT + "#after:aload 1");
    public static final Site SLOT_DRAW_END = CoremodSites.site("container slot drawn (end)", new Class<?>[] {GUI_CONTAINER, SLOT}, DRAW_SLOT + "#tail");

    /** GuiContainer's slot drawing: the stack handed to the item drawing, then to the overlay (count, damage bar). Values: stack, GUI, slot. */
    public static final Site SLOT_STACK_ITEM = CoremodSites.site("stack drawn in a container slot", new Class<?>[] {STACK, GUI_CONTAINER, SLOT},
            "=" + DRAW_SLOT + "#after:aload 4").returns(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);
    public static final Site SLOT_STACK_OVERLAY = CoremodSites.site("stack overlay drawn in a container slot", new Class<?>[] {STACK, GUI_CONTAINER, SLOT},
            "=" + DRAW_SLOT + "#after:aload 4@2").returns(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);

    /**
     * GuiContainer.checkHotbarKeys: stands in for the key code comparison of a number key over a slot; the hook answers whether the swap happens.
     * Values: the GUI, the slot under the pointer, the hotbar index, the key code.
     */
    public static final Site HOTBAR_KEY = CoremodSites.site("hotbar key over a container slot", new Class<?>[] {GUI_CONTAINER, SLOT, int.class, int.class},
            "net/minecraft/client/gui/inventory/GuiContainer.func_146983_a(I)Z#replace:func_151463_i()I").returns(boolean.class);

    /** GuiContainer.mouseClicked, head: true ends the click there, no slot is clicked. Values: the GUI, the pointer, the button. */
    public static final Site WINDOW_CLICK = CoremodSites.site("click in a container window", new Class<?>[] {GUI_CONTAINER, int.class, int.class, int.class},
            "net/minecraft/client/gui/inventory/GuiContainer.func_73864_a(III)V#head-cancel").returns(boolean.class);

    /** {@link #WINDOW_CLICK}: whether the hooks took the click. */
    public static boolean windowClicked(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int x, int y, int button) {
        return WINDOW_CLICK.listed() && gui != null && WINDOW_CLICK.active() && WINDOW_CLICK.cancels(gui, x, y, button);
    }

    /** The same in a window of the game or of a newer mod, as its legacy stand-in; a window that hosts a legacy one asks there. */
    public static boolean windowClicked(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, double x, double y, int button) {
        return WINDOW_CLICK.active() && !(screen.getMenu() instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu)
                && windowClicked(org.kylebeep.legacyconnector.v1_7_10.client.ScreenEvents1710.windowOf(screen), (int) x, (int) y, button);
    }

    private static final String FORGE_CLIENT = "net/minecraftforge/client/ForgeHooksClient.";
    private static final Class<?> RENDER_BLOCKS = legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.class;
    private static final Class<?> TEXTURES = legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.class;

    /**
     * ForgeHooksClient.renderInventoryItem, first thing: a mixin's handler draws the item in the slot itself and ends the method. Asked for items a Forge
     * item renderer draws. Values: block renderer, texture manager, stack, in colour, depth, x, y.
     */
    public static final Site SLOT_ITEM = CoremodSites.site("item drawn in a slot",
            new Class<?>[] {RENDER_BLOCKS, TEXTURES, STACK, boolean.class, float.class, float.class, float.class},
            FORGE_CLIENT + "renderInventoryItem(Lnet/minecraft/client/renderer/RenderBlocks;Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/item/ItemStack;ZFFF)Z#head-result")
            .returns(Object[].class);

    /** ForgeHooksClient.renderEntityItem, the same for a dropped item. Values: entity, stack, bob, turn, random, texture manager, block renderer, copies. */
    public static final Site DROPPED_ITEM = CoremodSites.site("dropped item drawn",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class, STACK, float.class, float.class, java.util.Random.class, TEXTURES, RENDER_BLOCKS, int.class},
            FORGE_CLIENT + "renderEntityItem(Lnet/minecraft/entity/item/EntityItem;Lnet/minecraft/item/ItemStack;FFLjava/util/Random;Lnet/minecraft/client/renderer/texture/TextureManager;"
                    + "Lnet/minecraft/client/renderer/RenderBlocks;I)Z#head-result").returns(Object[].class);

    /** ForgeHooksClient.renderEquippedItem, first thing: a handler that cancels has drawn the held item. Values: type, item renderer, block renderer, holder, stack. */
    public static final Site HELD_ITEM = CoremodSites.site("held item drawn",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.class, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.class,
                    RENDER_BLOCKS, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class, STACK},
            FORGE_CLIENT + "renderEquippedItem(Lnet/minecraftforge/client/IItemRenderer$ItemRenderType;Lnet/minecraftforge/client/IItemRenderer;Lnet/minecraft/client/renderer/RenderBlocks;"
                    + "Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;)V#head-cancel").returns(boolean.class);

    /** {@link #DROPPED_ITEM}: whether the item was drawn, as a handler returned it, or null when none took it. */
    public static Boolean droppedItem(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, float bob, float turn,
            java.util.Random random, legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager textures,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks blocks, int count) {
        if (!DROPPED_ITEM.active()) return null;
        Object[] a = DROPPED_ITEM.result(entity, stack, bob, turn, random, textures, blocks, count);
        return a == null ? null : Boolean.TRUE.equals(a[0]);
    }

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    // ---- what the modern places call (client mixins)

    /** {@link #TEXTURE_TICK}: true when a hook ran in place of the texture manager's tick (the game's own call is then left out). */
    public static boolean textureTick(net.minecraft.client.renderer.texture.TextureManager manager) {
        if (!TEXTURE_TICK.active() || manager == null) return false;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.ITickable view = manager::tick;
        return TEXTURE_TICK.stands(view);
    }

    private static volatile Music netherMusic;
    private static final Map<String, Music> MUSIC_BY_LOCATION = new ConcurrentHashMap<>();

    /**
     * {@link #MUSIC_TYPE}: the music a hook chose. A hook that answers the type the game itself would have picked (the shim's
     * {@code getAmbientMusicType}, 1.7.10's choice made from the modern state) keeps the modern music, with its biome and underwater tracks.
     */
    public static Music music(Music modern) {
        if (!MUSIC_TYPE.active()) return modern;
        legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        if (mc == null) return modern;
        Object[] a = MUSIC_TYPE.answer(mc);
        if (a == null || !(a[0] instanceof legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType type)) return modern;
        legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType vanilla;
        try {
            vanilla = mc.getAmbientMusicType();
        } catch (RuntimeException | LinkageError e) {
            return modern;
        }
        if (type == vanilla) return modern;
        Music chosen = musicOf(type);
        return chosen != null ? chosen : modern;
    }

    private static Music musicOf(legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType type) {
        switch (type.name()) {
            case "MENU": return Musics.MENU;
            case "GAME": return Musics.GAME;
            case "CREATIVE": return Musics.CREATIVE;
            case "CREDITS": return Musics.CREDITS;
            case "END_BOSS": return Musics.END_BOSS;
            case "END": return Musics.END;
            case "NETHER": {
                Music m = netherMusic;
                if (m == null) netherMusic = m = Musics.createGameMusic(SoundEvents.MUSIC_BIOME_NETHER_WASTES);
                return m;
            }
            default: break;
        }
        // a type a mod added: its sound event and pauses
        legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location = type.getMusicTickerLocation();
        if (location == null) return null;
        ResourceLocation id = ResourceLocation.tryBuild(location.getResourceDomain(), location.getResourcePath());
        if (id == null) return null;
        return MUSIC_BY_LOCATION.computeIfAbsent(id + "|" + type.getMinDelay() + "|" + type.getMaxDelay(), k -> {
            Holder<SoundEvent> event = BuiltInRegistries.SOUND_EVENT.getHolder(id).<Holder<SoundEvent>>map(h -> h)
                    .orElseGet(() -> Holder.direct(SoundEvent.createVariableRangeEvent(id)));
            return new Music(event, Math.max(0, type.getMinDelay()), Math.max(0, type.getMaxDelay()), false);
        });
    }

    private static Object settingsView() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** {@link #OPTIONS_LOADED} / {@link #OPTIONS_SAVING}. */
    public static void options(Site site) {
        if (!site.active()) return;
        Object settings = settingsView();
        if (settings != null) site.fire(settings);
    }

    /** {@link #CHAT_ADDED_START} / {@link #CHAT_ADDED_END}. */
    public static void chat(Site site, Component message) {
        if (message == null || !site.active()) return;
        site.fire(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(message), 0);
    }

    /** The sound a legacy view stands for: the one inside the layer's 1.7.10 fall-off wrapper. */
    private static SoundInstance source(SoundInstance sound) {
        return sound instanceof LegacyAttenuation wrapped ? wrapped.mcc$inner() : sound;
    }

    /**
     * Sound, pool entry and category as 1.7.10 split them: the sound is the legacy object a mod played (or a view of the game's sound), the pool
     * entry is the sound file with the factors the modern sound adds over that (sounds.json volume and pitch), so their products are the modern ones.
     */
    private static Object[] soundValues(SoundInstance src) {
        Sound sound = src.getSound();
        if (sound == null) return null;
        legacyconnector.v1_7_10.net.minecraft.client.audio.ISound view = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE.mcc$legacy(src);
        if (view == null) return null;
        float volume = src.getVolume();
        float pitch = src.getPitch();
        float viewVolume = view.getVolume();
        float viewPitch = view.getPitch();
        double poolVolume = viewVolume != 0.0F ? volume / (double) viewVolume : 1.0D;
        double poolPitch = viewPitch != 0.0F ? pitch / (double) viewPitch : 1.0D;
        ResourceLocation file = sound.getLocation();
        var pool = new legacyconnector.v1_7_10.net.minecraft.client.audio.SoundPoolEntry(
                new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(file.getNamespace(), file.getPath()), poolPitch, poolVolume, sound.shouldStream());
        return new Object[] {view, pool, legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory.mcc$of(src.getSource())};
    }

    private static float slider(SoundSource source) {
        return source == null || source == SoundSource.MASTER ? 1.0F : net.minecraft.client.Minecraft.getInstance().options.getSoundSourceVolume(source);
    }

    /**
     * {@link #SOUND_VOLUME}: the volume the engine gives the channel. 1.7.10 used the hook's answer as it is; a sound the layer plays with 1.7.10's
     * software fall-off ({@link LegacyAttenuation}) keeps its fall-off, scaled by the hook's answer over the volume it replaced.
     */
    public static float volume(SoundInstance sound, float computed) {
        if (sound == null || !SOUND_VOLUME.active()) return computed;
        SoundInstance src = source(sound);
        Object[] values = soundValues(src);
        if (values == null) return computed;
        Object[] a = SOUND_VOLUME.answer(values);
        if (a == null || !(a[0] instanceof Float answer) || !Float.isFinite(answer) || answer < 0.0F) return computed;
        if (src == sound) return answer;
        float replaced = Mth.clamp(src.getVolume() * slider(src.getSource()), 0.0F, 1.0F);
        return replaced > 0.0F ? computed * answer / replaced : computed;
    }

    /** {@link #SOUND_PITCH}: the pitch the engine gives the channel (the hook's answer, as 1.7.10 used it). */
    public static float pitch(SoundInstance sound, float computed) {
        if (sound == null || !SOUND_PITCH.active()) return computed;
        Object[] values = soundValues(source(sound));
        if (values == null) return computed;
        Object[] a = SOUND_PITCH.answer(values[0], values[1]);
        return a != null && a[0] instanceof Float answer && Float.isFinite(answer) && answer > 0.0F ? answer : computed;
    }

    /**
     * {@link #SOUND_RANGE}: the distance (blocks) a linear sound is heard at before the loud-sound widening, from the sound's own distance
     * (sounds.json, 16 by default). Also for the layer's 1.7.10 fall-off of legacy sounds, which computes the range itself.
     */
    public static float attenuationDistance(SoundInstance sound, float distance) {
        if (sound == null || !SOUND_RANGE.active()) return distance;
        SoundInstance src = source(sound);
        if (src.getSound() == null) return distance;
        legacyconnector.v1_7_10.net.minecraft.client.audio.ISound view = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE.mcc$legacy(src);
        if (view == null) return distance;
        Object r = SOUND_RANGE.modify(0, distance, view);
        return r instanceof Float f && Float.isFinite(f) && f >= 0.0F ? f : distance;
    }

    /**
     * {@link #SOUND_RANGE} in the engine's play: the modern range is {@code max(volume, 1) * distance}; the factor returned in place of
     * {@code max(volume, 1)} makes it {@code max(volume, 1) * hook distance}, as 1.7.10 widened the hook's distance for loud sounds.
     */
    public static float rangeFactor(SoundInstance sound, float loudness) {
        if (sound == null || !SOUND_RANGE.active()) return loudness;
        Sound resolved = sound.getSound();
        if (resolved == null) return loudness;
        int base = resolved.getAttenuationDistance();
        if (base <= 0) return loudness;
        float distance = attenuationDistance(sound, base);
        return distance == base ? loudness : loudness * distance / base;
    }

    /** {@link #INVISIBLE_OPACITY}: the ARGB tint of a seen invisible entity's model (vanilla: alpha 0.15). */
    public static int invisibleColor(LivingEntity entity, int color) {
        if (entity == null || !INVISIBLE_OPACITY.active()) return color;
        Object view = EntityBridge.wrap(entity);
        if (view == null) return color;
        Object[] a = INVISIBLE_OPACITY.answer(view);
        if (a == null || !(a[0] instanceof Float opacity) || !Float.isFinite(opacity) || opacity == 0.15F) return color;
        int alpha = Math.round(Mth.clamp(opacity, 0.0F, 1.0F) * 255.0F);
        return alpha << 24 | color & 0xFFFFFF;
    }

    /**
     * {@link #SAME_BREAKING_TOOL}: whether the held stack still counts as the one the block is being broken with, or null to leave it to the
     * game. 1.7.10 only compared two stacks (no stack on either side was decided without the hook).
     */
    public static Boolean sameBreakingTool(ItemStack held, ItemStack breakingWith) {
        if (held == null || breakingWith == null || held.isEmpty() || breakingWith.isEmpty() || !SAME_BREAKING_TOOL.active()) return null;
        Object[] a = SAME_BREAKING_TOOL.answer(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(held),
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(breakingWith));
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #BLOCK_CHANGE_RECEIVED}. */
    public static void blockChangeReceived(BlockPos pos, BlockState state) {
        if (pos == null || state == null || !BLOCK_CHANGE_RECEIVED.active()) return;
        BLOCK_CHANGE_RECEIVED.fire(pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyBlock(state), BlockBridge.legacyMeta(state));
    }

    /** The legacy GUI a screen hosts, or null (the game's own container screens). */
    private static legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer hostedGui(AbstractContainerScreen<?> screen) {
        return screen != null && screen.getMenu() instanceof LegacyMenu menu
                && menu.clientGui() instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui ? gui : null;
    }

    /** {@link #SLOT_DRAW_START} / {@link #SLOT_DRAW_END}: hooks draw with legacy GL calls at the slot's GUI coordinates (the pose is at the GUI's corner). */
    public static void slotDrawn(Site site, AbstractContainerScreen<?> screen, GuiGraphics graphics, Slot slot) {
        if (graphics == null || !(slot instanceof LegacySlot legacySlot) || !site.active()) return;
        var gui = hostedGui(screen);
        if (gui == null) return;
        RenderContext.beginGui(graphics);
        try {
            site.fire(gui, legacySlot.legacy());
        } finally {
            RenderContext.end();
        }
    }

    /** {@link #SLOT_STACK_ITEM} / {@link #SLOT_STACK_OVERLAY}: the stack to draw (a hook's null draws nothing, as in 1.7.10). */
    public static ItemStack slotStack(Site site, AbstractContainerScreen<?> screen, ItemStack stack, Slot slot) {
        if (stack == null || stack.isEmpty() || !(slot instanceof LegacySlot legacySlot) || !site.active()) return stack;
        var gui = hostedGui(screen);
        if (gui == null) return stack;
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        Object[] a = site.answer(view, gui, legacySlot.legacy());
        if (a == null || a[0] == view) return stack;
        return a[0] instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack changed ? changed.mcc$modern() : ItemStack.EMPTY;
    }

    /**
     * {@link #HOTBAR_KEY} for a number key the game matched to hotbar slot binding {@code key} over a slot of a legacy-hosted GUI: false when a
     * hook refuses the swap. The key code given is the binding's own (the pressed key is that binding's key).
     */
    public static boolean hotbarKey(AbstractContainerScreen<?> screen, Slot hovered, KeyMapping key) {
        if (!(hovered instanceof LegacySlot legacySlot) || key == null || !HOTBAR_KEY.active()) return true;
        var gui = hostedGui(screen);
        if (gui == null) return true;
        KeyMapping[] hotbar = net.minecraft.client.Minecraft.getInstance().options.keyHotbarSlots;
        int index = -1;
        for (int i = 0; i < hotbar.length && index < 0; i++) if (hotbar[i] == key) index = i;
        if (index < 0) return true; // the off-hand key, or another binding: no 1.7.10 counterpart
        Object settings = settingsView();
        if (!(settings instanceof legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings s) || s.keyBindsHotbar == null
                || index >= s.keyBindsHotbar.length || s.keyBindsHotbar[index] == null) return true;
        return hotbarKeyAllowed(gui, legacySlot.legacy(), index, s.keyBindsHotbar[index].getKeyCode());
    }

    /** {@link #HOTBAR_KEY} with legacy values (also for the shim's own {@code GuiContainer.checkHotbarKeys}): false when a hook refuses the swap. */
    public static boolean hotbarKeyAllowed(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui,
            legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, int hotbarIndex, int keyCode) {
        if (gui == null || slot == null || !HOTBAR_KEY.active()) return true;
        Object[] a = HOTBAR_KEY.answer(gui, slot, hotbarIndex, keyCode);
        return a == null || !(a[0] instanceof Boolean allowed) || allowed;
    }

    // ------------------------------------------------------------------ client chunk pass (light updates)

    /**
     * WorldClient.tick: stands in for {@code chunkProvider.unloadQueuedChunks()}, 1.7.10's client relight-check pass. The hook calls that method on the
     * provider to run it, or leaves it out (a skipped pass). Place: 1.21's client light pass ({@code ClientLevel.pollLightUpdates} in
     * {@code LevelRenderer.renderLevel}), which works off a queue, so a skipped pass only defers its updates. Values: the client chunk provider.
     */
    public static final CoremodSites.Site CLIENT_CHUNK_UPDATES = CoremodSites.site("client chunk updates (light pass)",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ChunkProviderClient.class},
            "net/minecraft/client/multiplayer/WorldClient.func_72835_b()V#replace:func_73156_b()Z").returns(boolean.class);

    /** Game ticks a hook may hold the light pass back; after that it runs anyway, so lighting cannot stay stale. */
    private static final int MAX_SKIPPED_TICKS = 20;
    /** The light pass a {@link #CLIENT_CHUNK_UPDATES} hook may run (render thread only, while the hook runs). */
    private static Runnable pendingLight;
    /** The game time the light pass last ran at (-1: not yet). */
    private static long lightRanAt = -1L;
    private static net.minecraft.client.multiplayer.ClientLevel providerLevel;
    private static legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ChunkProviderClient provider;

    static {
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(left -> {
            if (left != providerLevel) return;
            providerLevel = null;
            provider = null;
        });
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            providerLevel = null;
            provider = null;
            lightRanAt = -1L;
        });
    }

    /** {@link #CLIENT_CHUNK_UPDATES}: runs {@code pass} (the 1.21 light pass) through the hooks. */
    public static void lightUpdates(net.minecraft.client.multiplayer.ClientLevel level, Runnable pass) {
        if (!CLIENT_CHUNK_UPDATES.active() || level == null) {
            pass.run();
            return;
        }
        if (providerLevel != level) {
            providerLevel = level;
            provider = new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ChunkProviderClient(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level));
            lightRanAt = -1L;
        }
        boolean[] ran = {false};
        Runnable previous = pendingLight;
        pendingLight = () -> {
            if (ran[0]) return; // once per pass, however often the hook calls
            ran[0] = true;
            pass.run();
        };
        try {
            CLIENT_CHUNK_UPDATES.answer(provider);
        } finally {
            pendingLight = previous;
        }
        long now = level.getGameTime();
        if (!ran[0] && (lightRanAt < 0L || now - lightRanAt >= MAX_SKIPPED_TICKS || now < lightRanAt)) pendingLight(pass, ran);
        if (ran[0]) lightRanAt = now;
    }

    private static void pendingLight(Runnable pass, boolean[] ran) {
        ran[0] = true;
        pass.run();
    }

    /** The provider's {@code unloadQueuedChunks()}: runs the light pass a {@link #CLIENT_CHUNK_UPDATES} hook stands in for (render thread, inside the hook). */
    public static boolean runPendingLightUpdates() {
        Runnable r = pendingLight;
        if (r == null || !net.minecraft.client.Minecraft.getInstance().isSameThread()) return false;
        r.run();
        return true;
    }
}
