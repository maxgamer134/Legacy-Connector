package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What mods kept on a player of an older world comes over. */
class OldForgeDataTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void thePlayerKeepsForgeDataThroughTheUpgrade() {
        CompoundTag persisted = new CompoundTag();
        persisted.putBoolean("givenBook", true);
        CompoundTag forge = new CompoundTag();
        forge.put("PlayerPersisted", persisted);
        CompoundTag player = new CompoundTag();
        player.put("ForgeData", forge);
        ListTag pos = new ListTag();
        for (int i = 0; i < 3; i++) pos.add(DoubleTag.valueOf(1));
        player.put("Pos", pos);
        for (int from : new int[] {99, 1343, 3465}) {
            CompoundTag fixed = (CompoundTag) DataFixers.getDataFixer().update(References.PLAYER, new Dynamic<>(NbtOps.INSTANCE, (Tag) player.copy()), from,
                    net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
            CompoundTag live = new CompoundTag();
            OldForgeData.adopt(fixed, () -> live);
            assertEquals(forge, live, "from " + from);
        }
    }

    @Test
    void newerDataWins() {
        CompoundTag saved = new CompoundTag();
        CompoundTag forge = new CompoundTag();
        forge.putInt("n", 1);
        saved.put("ForgeData", forge);
        saved.put("NeoForgeData", new CompoundTag());
        CompoundTag live = new CompoundTag();
        OldForgeData.adopt(saved, () -> live);
        assertEquals(new CompoundTag(), live);
    }
}
