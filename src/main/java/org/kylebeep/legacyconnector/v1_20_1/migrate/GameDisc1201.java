package org.kylebeep.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.context.UseOnContext;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;

/**
 * One of the game's own music discs as the {@code RecordItem} it was up to 1.20.1. A mod's hook into {@code RecordItem.useOn} (a block of the mod that takes
 * discs) is merged into {@link LegacyRecordItem}, which the game's discs, plain items in 1.21.1, are not: this one answers for the item and runs the hooked
 * method for it. It is no registered item, so a handler comparing itself with {@code Items.MUSIC_DISC_...} has to ask {@link #asItem()} or the stack.
 */
public final class GameDisc1201 extends LegacyRecordItem {
    private static final String USE_ON = "(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;";
    /** 0 not asked yet, 1 no translated mixin hooks the disc's use (1.21.1's path), 2 one does; decided once ({@link LegacyHookTargets}). */
    private static byte path;

    private Item item;
    private JukeboxSong song;

    /** Never run: an item's constructor registers it ({@link #of}). */
    private GameDisc1201() {
        super(0, (SoundEvent) null, new Item.Properties(), 0);
    }

    static GameDisc1201 of(Item item, JukeboxSong song) {
        GameDisc1201 disc = UnsafeHacks.newInstance(GameDisc1201.class);
        disc.item = item;
        disc.song = song;
        return disc;
    }

    private static boolean hooked() {
        // the class is loaded here, after its mixins were read
        if (path == 0) path = LegacyHookTargets.hooked(LegacyRecordItem.class.getName().replace('.', '/'), "useOn", USE_ON) ? (byte) 2 : (byte) 1;
        return path == 2;
    }

    /** 1.20.1's {@code RecordItem.useOn} for a plain item that plays a song; PASS when no mod hooks it or the stack has no song. */
    public static InteractionResult use(UseOnContext context) {
        if (!hooked()) return InteractionResult.PASS;
        return JukeboxSong.fromStack(context.getLevel().registryAccess(), context.getItemInHand())
                .map(song -> of(context.getItemInHand().getItem(), song.value()).useOn(context)).orElse(InteractionResult.PASS);
    }

    @Override
    public SoundEvent getSound() {
        return song.soundEvent().value();
    }

    @Override
    public int getLengthInTicks() {
        return song.lengthInTicks();
    }

    @Override
    public boolean isLengthGiven() {
        return true;
    }

    @Override
    public int getAnalogOutput() {
        return song.comparatorOutput();
    }

    @Override
    public MutableComponent getDisplayName() {
        return song.description().copy();
    }

    @Override
    public Item asItem() {
        return item;
    }

    @Override
    public DataComponentMap components() {
        return item.components();
    }

    @Override
    public String getDescriptionId() {
        return item.getDescriptionId();
    }

    @Override
    public String toString() {
        return item.toString();
    }
}
