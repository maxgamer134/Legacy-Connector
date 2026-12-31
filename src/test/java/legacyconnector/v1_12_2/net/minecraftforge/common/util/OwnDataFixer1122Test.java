package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixesManager;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IFixableData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A data fixer a mod makes itself: Forge's {@code CompoundDataFixer} and {@code DataFixesManager.createFixer}. */
class OwnDataFixer1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static IFixableData named(String to) {
        return new IFixableData() {
            @Override
            public int getFixVersion() {
                return 1;
            }

            @Override
            public NBTTagCompound fixTagCompound(NBTTagCompound c) {
                c.setString("id", to);
                return c;
            }
        };
    }

    private static NBTTagCompound entity(String id, int version) {
        var out = new NBTTagCompound();
        out.setString("id", id);
        out.setInteger("DataVersion", version);
        return out;
    }

    /** Walkers are what goes down to the items a player holds: a new fixer has none until some are registered. */
    @Test
    void aNewOneIsEmpty() {
        var held = new NBTTagList();
        held.appendTag(entity("some:old", 1343));
        var player = new NBTTagCompound();
        player.setInteger("DataVersion", 1343);
        player.setTag("Inventory", held);
        var own = new CompoundDataFixer();
        own.init("some", 1).registerFix(FixTypes.ITEM_INSTANCE, named("some:new"));
        assertEquals("some:old", own.process(FixTypes.PLAYER, player).getTagList("Inventory", 10).getCompoundTagAt(0).getString("id"));
        assertEquals("some:new", own.process(FixTypes.ITEM_INSTANCE, entity("some:old", 1343)).getString("id"));
        var games = CompoundDataFixer.mcc$withWalkers();
        games.init("some", 1).registerFix(FixTypes.ITEM_INSTANCE, named("some:new"));
        assertEquals("some:new", games.process(FixTypes.PLAYER, player).getTagList("Inventory", 10).getCompoundTagAt(0).getString("id"));
    }

    @Test
    void whoMayStart() {
        var own = new CompoundDataFixer();
        assertThrows(IllegalArgumentException.class, () -> own.init("Some", 1));
        assertThrows(IllegalArgumentException.class, () -> own.init("a".repeat(65), 1));
        assertThrows(IllegalStateException.class, () -> own.init("minecraft", 1));
        own.init("some", 1);
        assertThrows(IllegalStateException.class, () -> own.init("some", 2));
        assertThrows(IllegalStateException.class, () -> own.process(FixTypes.ENTITY, new NBTTagCompound(), 100));
        var options = new NBTTagCompound();
        assertSame(options, own.process(FixTypes.OPTIONS, options, 1343));
    }

    /** The name 1.11 changed: the game's fixes run on such data, for a mod that made its own fixer for its own files. */
    @Test
    void theGamesFixesAreInItsNewFixer() {
        var fixer = DataFixesManager.createFixer();
        assertNotSame(fixer, DataFixesManager.createFixer());
        assertNotSame(fixer, DataFixesManager.getDataFixer());
        assertEquals("minecraft:zombie", fixer.process(FixTypes.ENTITY, entity("Zombie", 100)).getString("id"));
        assertEquals("some:beast", fixer.process(FixTypes.ENTITY, entity("some:beast", 100)).getString("id"));
        assertEquals("Zombie", fixer.process(FixTypes.ENTITY, entity("Zombie", 1343)).getString("id"), "saved by 1.12.2");
        assertEquals("Zombie", new CompoundDataFixer().process(FixTypes.ENTITY, entity("Zombie", 100)).getString("id"));
    }
}
