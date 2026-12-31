package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemRecord;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.kylebeep.legacyconnector.core.LevelTells;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.LevelEvents1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** What a level lets be heard and seen, for the {@code IWorldEventListener}s of its 1.12.2 world. */
public final class LevelTells1122 implements LevelTells.Teller {
    public static final LevelTells1122 LISTENERS = new LevelTells1122();

    private LevelTells1122() {}

    private static void tell(Level level, Consumer<IWorldEventListener> event) {
        var world = WorldBridge1122.wrap(level);
        if (world != null) world.mcc$tellGame(event);
    }

    private static EntityPlayer player(Player player) {
        return player != null && EntityBridge1122.wrap(player) instanceof EntityPlayer view ? view : null;
    }

    @Override
    public void sound(Level level, Player except, double x, double y, double z, PlayLevelSoundEvent sound, String name) {
        if (EntitySounds1122.quiet(level)) return;
        var world = WorldBridge1122.wrap(level);
        if (world == null || world.mcc$listeners().isEmpty()) return;
        var legacy = Sounds1122.legacy(sound.getSound().value());
        if (legacy == null) return;
        var view = player(except);
        var category = SoundCategory.mcc$of(sound.getSource());
        world.mcc$tellGame(l -> l.playSoundToAllNearExcept(view, legacy, category, x, y, z, sound.getNewVolume(), sound.getNewPitch()));
    }

    @Override
    public void effect(Level level, Player except, int type, net.minecraft.core.BlockPos pos, int data) {
        int[] old = LevelEvents1122.toLegacy(level, type, data);
        if (old == null) return;
        var view = player(except);
        BlockPos at = BlockPos.mcc$of(pos).toImmutable();
        tell(level, l -> l.playEvent(view, old[0], at, old[1]));
        // the client's renderer had its world play the record, which told every listener once more
        if (old[0] == 1010 && level.isClientSide()) tell(level, l -> l.playRecord(Item.getItemById(old[1]) instanceof ItemRecord disc ? disc.getSound() : null, at));
    }

    @Override
    public void broadcast(Level level, int type, net.minecraft.core.BlockPos pos, int data) {
        BlockPos at = BlockPos.mcc$of(pos).toImmutable();
        tell(level, l -> l.broadcastSound(type, at, data));
    }

    @Override
    public void cracks(Level level, int breaker, net.minecraft.core.BlockPos pos, int progress) {
        BlockPos at = BlockPos.mcc$of(pos).toImmutable();
        tell(level, l -> l.sendBlockBreakProgress(breaker, at, progress));
    }
}
