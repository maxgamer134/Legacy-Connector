package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.Level;

/** {@code =args} tokens of {@code new FireworkParticles.Starter(level, ..., tag)} (until 1.20.1; 1.21.1 takes the explosions as a list). */
public final class Fireworks1201 {
    private Fireworks1201() {}

    /** The {@code Explosions} of a rocket's {@code Fireworks} tag; none for null. */
    public static List<FireworkExplosion> explosions(CompoundTag tag) {
        List<FireworkExplosion> out = new ArrayList<>();
        if (tag == null) return out;
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "Explosions", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) out.add(RemovedCalls1201.fireworkExplosion(list.getCompoundOrEmpty(i)));
        return out;
    }

    /** 1.14/1.15 passed a {@code Level}. */
    public static ClientLevel clientLevel(Level level) {
        return (ClientLevel) level;
    }
}
