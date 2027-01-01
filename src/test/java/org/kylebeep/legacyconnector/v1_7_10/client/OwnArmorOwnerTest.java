package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;

/** Whose list of armor names counts for an item of the game's own class: most mods up to 1.5.2 made {@code new ItemArmor(id, material, index, part)} (#786). */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OwnArmorOwnerTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void noActiveMod() {
        LoadController.mcc$setActive(null);
    }

    private static LegacyModRecord record(String id) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("version", "1.0");
        return new LegacyModRecord("1.4.7", id, "example." + id, null, null, meta);
    }

    @Test
    void theGamesOwnClassBelongsToTheModThatMadeIt() {
        Ids.enter("1.4.7", null);
        LegacyModRecord coal = record("coal"), suit = record("suit");
        ItemArmor[] made = new ItemArmor[2];
        int n = 0;
        for (LegacyModRecord mod : new LegacyModRecord[] {coal, suit}) {
            LoadController.mcc$setActive(new LegacyModContainer1710(mod));
            made[n] = new ItemArmor(ItemArmor.ArmorMaterial.IRON, 5, 1);
            Ids.claimItem(made[n], 5000 + n++);
        }
        LoadController.mcc$setActive(null);
        assertSame(coal, OwnArmorNames.owner(made[0]));
        assertSame(suit, OwnArmorNames.owner(made[1]));
        assertNull(OwnArmorNames.owner(new ItemArmor(ItemArmor.ArmorMaterial.IRON, 5, 1)));
    }
}
