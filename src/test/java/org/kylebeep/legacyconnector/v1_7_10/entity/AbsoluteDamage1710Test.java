package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource;
import net.minecraft.tags.DamageTypeTags;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Monsters1710;

/** {@code setDamageIsAbsolute}: the old game went past the Resistance effect and the enchantments for such a source, whatever type it is now. */
class AbsoluteDamage1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static boolean absolute(DamageSource source) throws ReflectiveOperationException {
        return source.mcc$modern(BlocksLevel.of(Map.of()).withWorldData().withDamage()).is(DamageTypeTags.BYPASSES_EFFECTS);
    }

    @Test
    void anAbsoluteSourceSaysSo() throws ReflectiveOperationException {
        assertTrue(absolute(new DamageSource("radiation").setDamageIsAbsolute()), "a mod's type");
        assertTrue(absolute(new DamageSource("generic").setDamageIsAbsolute()), "a name of the game's");
        var mob = HostedMob1710.in(Monsters1710.Zombie.class, BlocksLevel.of(Map.of()).withWorldData().withDamage());
        assertTrue(absolute(new EntityDamageSource("mob", mob).setDamageIsAbsolute()));
    }

    @Test
    void anotherDoesNot() throws ReflectiveOperationException {
        assertFalse(absolute(new DamageSource("radiation")));
        assertFalse(absolute(new DamageSource("radiation").setDamageBypassesArmor()), "past the armour only");
        assertFalse(absolute(new DamageSource("generic")));
    }

    @Test
    void theOtherAnswersAreTheTypes() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var modern = new DamageSource("radiation").setDamageIsAbsolute().mcc$modern(level);
        assertFalse(modern.is(DamageTypeTags.IS_FIRE));
        assertFalse(modern.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
    }
}
