package legacyconnector.v1_12_2.net.minecraft.inventory;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Container.slotChangedCraftingGrid of 1.12.2: isDynamic || !doLimitedCrafting || isUnlocked. */
class LimitedCrafting1122Test {
    @Test
    void onlyALockedOrdinaryRecipeIsHeldBack() {
        for (boolean dynamic : new boolean[] {false, true}) {
            for (boolean limited : new boolean[] {false, true}) {
                for (boolean unlocked : new boolean[] {false, true}) {
                    assertEquals(!(!dynamic && limited && !unlocked), Container.mcc$mayCraft(dynamic, limited, unlocked));
                }
            }
        }
    }
}
