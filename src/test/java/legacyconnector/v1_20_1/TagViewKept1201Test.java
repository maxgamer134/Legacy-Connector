package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.tags.ItemTags;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's tag manager answered the same view for the same tag. */
class TagViewKept1201Test {
    @BeforeAll static void boot() { org.kylebeep.legacyconnector.GameForTests.boot(); }

    @Test
    void oneViewPerTag() {
        var tags = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ITEMS.tags();
        assertSame(tags.getTag(ItemTags.LOGS), tags.getTag(ItemTags.LOGS));
        assertNotSame(tags.getTag(ItemTags.LOGS), tags.getTag(ItemTags.PLANKS));
    }
}
