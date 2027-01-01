package legacyconnector.v1_7_10.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's item made from 1.7.10's spawn egg is called by its own word and the mob's name. */
class OwnEggName1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theMobIsInTheName() {
        var egg = new ItemMonsterPlacer();
        egg.setUnlocalizedName("ownegg");
        // without a language the keys stand for the words; another test in this JVM may have loaded one
        assertEquals("item.ownegg.name " + legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("entity.Zombie.name"), egg.getItemStackDisplayName(new ItemStack(egg, 1, 54)));
        assertEquals("item.ownegg.name", egg.getItemStackDisplayName(new ItemStack(egg, 1, 31999)), "no mob has this number");
    }
}
