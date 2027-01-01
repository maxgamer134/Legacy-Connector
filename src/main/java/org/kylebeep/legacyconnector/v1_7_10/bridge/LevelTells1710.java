package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemRecord;
import legacyconnector.v1_7_10.net.minecraft.world.IWorldAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.kylebeep.legacyconnector.core.LevelTells;

/** What a level lets be heard and seen, for the {@code IWorldAccess}es of its 1.7.10 world. */
public final class LevelTells1710 implements LevelTells.Teller {
    public static final LevelTells1710 LISTENERS = new LevelTells1710();

    private LevelTells1710() {}

    private static void tell(Level level, Consumer<IWorldAccess> event) {
        World world = World.mcc$wrap(level);
        if (world != null) world.mcc$tell(event);
    }

    private static EntityPlayer player(Player player) {
        return player != null && EntityBridge.wrap(player) instanceof EntityPlayer view ? view : null;
    }

    /** A sound's name as 1.7.10 had it. */
    static String name(PlayLevelSoundEvent sound) {
        var key = sound.getSound().value().getLocation();
        return key.getNamespace().equals("minecraft") ? SoundNames1710.of(key) : key.toString();
    }

    @Override
    public void sound(Level level, Player except, double x, double y, double z, PlayLevelSoundEvent sound, String name) {
        String called = name != null ? name : name(sound);
        var view = player(except);
        // the volume and pitch that were asked for: 1.7.10 took only the name from its event
        float volume = sound.getOriginalVolume(), pitch = sound.getOriginalPitch();
        if (view != null) tell(level, l -> l.playSoundToNearExcept(view, called, x, y, z, volume, pitch));
        else tell(level, l -> l.playSound(called, x, y, z, volume, pitch));
    }

    /** The sound packet went to {@code WorldClient.playSound}, which hands it to the sound engine and asks no {@code IWorldAccess}. */
    @Override
    public boolean hearsServersSounds() {
        return false;
    }

    @Override
    public void effect(Level level, Player except, int type, BlockPos pos, int data) {
        int[] old = LevelEvents1710.toLegacy(level, type, data);
        if (old == null) return;
        var view = player(except);
        tell(level, l -> l.playAuxSFX(view, old[0], pos.getX(), pos.getY(), pos.getZ(), old[1]));
        // the client's renderer had its world play the record, which told every listener once more
        if (old[0] == 1005 && level.isClientSide()) {
            String record = Item.getItemById(old[1]) instanceof ItemRecord disc ? disc.recordName : null;
            tell(level, l -> l.playRecord(record, pos.getX(), pos.getY(), pos.getZ()));
        }
    }

    @Override
    public void broadcast(Level level, int type, BlockPos pos, int data) {
        int old = LevelEvents1710.broadcastOf(type);
        if (old >= 0) tell(level, l -> l.broadcastSound(old, pos.getX(), pos.getY(), pos.getZ(), data));
    }

    @Override
    public void cracks(Level level, int breaker, BlockPos pos, int progress) {
        tell(level, l -> l.destroyBlockPartially(breaker, pos.getX(), pos.getY(), pos.getZ(), progress));
    }
}
