package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;

/**
 * Stands in for {@code net.minecraft.world.item.RecordItem} (1.20.1): music discs are a data component ({@code jukebox_playable}) of a plain item in 1.21.1, with
 * the song in a data pack registry. The item registers and stacks like a disc and carries its sound and length for the mod's own code; {@link LegacyJukeboxSongs}
 * writes the {@code jukebox_song} entry (generated data pack) and the default {@code jukebox_playable} component, so vanilla's jukebox plays it.
 */
public class LegacyRecordItem extends Item {
    private final int analogOutput;
    private final Supplier<SoundEvent> sound;
    private final int lengthInTicks;
    /** False for a disc of 1.16 to 1.18, whose constructor took no length: the song's length is read from its sound file ({@link LegacyJukeboxSongs}). */
    private final boolean lengthGiven;

    public LegacyRecordItem(int analogOutput, Supplier<SoundEvent> sound, Item.Properties properties, int lengthInTicks) {
        this(analogOutput, sound, properties, lengthInTicks, true);
    }

    private LegacyRecordItem(int analogOutput, Supplier<SoundEvent> sound, Item.Properties properties, int lengthInTicks, boolean lengthGiven) {
        super(properties.stacksTo(1));
        this.analogOutput = analogOutput;
        this.sound = sound;
        this.lengthInTicks = lengthInTicks;
        this.lengthGiven = lengthGiven;
    }

    /** The vanilla 1.20.1 constructor: its length is in seconds (the 13 disc passes 178), Forge's {@code Supplier} one takes ticks. */
    public LegacyRecordItem(int analogOutput, SoundEvent sound, Item.Properties properties, int lengthInSeconds) {
        this(analogOutput, () -> sound, properties, ticks(lengthInSeconds));
    }

    /**
     * Length given to a record of 1.16 to 1.18, whose constructors took none (a disc played until its sound ended), when its sound file cannot be read:
     * the song's length is otherwise the sound's own ({@link LegacyJukeboxSongs}).
     */
    public static final int LENGTH_1182_TICKS = 180 * 20;

    /** Forge 1.18.2's {@code RecordItem(int, SoundEvent, Properties)}: no length, the usual disc length stands in. */
    public LegacyRecordItem(int analogOutput, SoundEvent sound, Item.Properties properties) {
        this(analogOutput, () -> sound, properties, LENGTH_1182_TICKS, false);
    }

    /** Forge 1.18.2's {@code RecordItem(int, Supplier<SoundEvent>, Properties)}. */
    public LegacyRecordItem(int analogOutput, Supplier<SoundEvent> sound, Item.Properties properties) {
        this(analogOutput, sound, properties, LENGTH_1182_TICKS, false);
    }

    /** Seconds of a record to ticks (a library constructor that passed the vanilla length in seconds: {@code lib-calls.tsv}). */
    public static int ticks(int lengthInSeconds) {
        return lengthInSeconds * 20;
    }

    public int getAnalogOutput() {
        return analogOutput;
    }

    public SoundEvent getSound() {
        return sound.get();
    }

    public int getLengthInTicks() {
        return lengthInTicks;
    }

    /** True when the mod gave the length (1.19+ constructors); false when it is {@link #LENGTH_1182_TICKS}, standing in for the sound's own. */
    public boolean isLengthGiven() {
        return lengthGiven;
    }

    /** The disc's description line ("C418 - 11"). */
    public net.minecraft.network.chat.MutableComponent getDisplayName() {
        return net.minecraft.network.chat.Component.translatable(getDescriptionId() + ".desc");
    }

    /**
     * 1.20.1's private {@code RecordItem.BY_NAME} (sound to disc), which mods read by reflection to pick a disc (Sophisticated Backpacks puts a random
     * one in a mob's backpack): a live view of the registered legacy discs. 1.21.1's own discs are plain items with a jukebox component and are not in it.
     */
    @SuppressWarnings("unused")
    private static final java.util.Map<SoundEvent, LegacyRecordItem> BY_NAME = new java.util.AbstractMap<>() {
        @Override
        public java.util.Set<java.util.Map.Entry<SoundEvent, LegacyRecordItem>> entrySet() {
            java.util.Map<SoundEvent, LegacyRecordItem> discs = new java.util.LinkedHashMap<>();
            for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
                if (item instanceof LegacyRecordItem disc) {
                    SoundEvent sound = disc.getSound();
                    if (sound != null) discs.putIfAbsent(sound, disc);
                }
            }
            return java.util.Collections.unmodifiableMap(discs).entrySet();
        }
    };

    public static LegacyRecordItem getBySound(SoundEvent sound) {
        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof LegacyRecordItem disc && disc.getSound() == sound) return disc;
        }
        return null;
    }
}
