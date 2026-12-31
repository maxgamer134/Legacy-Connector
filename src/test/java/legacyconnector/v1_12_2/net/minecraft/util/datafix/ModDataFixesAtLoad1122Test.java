package legacyconnector.v1_12_2.net.minecraft.util.datafix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer;
import org.junit.jupiter.api.Test;

/** What the walkers reach gets the mods' fixes, judged by the versions of the data around it. */
class ModDataFixesAtLoad1122Test {
    private static IFixableData rename(String from, String to) {
        return new IFixableData() {
            @Override
            public int getFixVersion() {
                return 1;
            }

            @Override
            public NBTTagCompound fixTagCompound(NBTTagCompound c) {
                if (c.getString("id").equals(from)) c.setString("id", to);
                return c;
            }
        };
    }

    private static CompoundDataFixer items() {
        var fixer = CompoundDataFixer.mcc$withWalkers();
        fixer.init("lc_test", 1).registerFix(FixTypes.ITEM_INSTANCE, rename("lc_test:old", "lc_test:new"));
        return fixer;
    }

    private static NBTTagCompound item(String id) {
        var item = new NBTTagCompound();
        item.setString("id", id);
        return item;
    }

    private static NBTTagList listOf(NBTTagCompound... entries) {
        var list = new NBTTagList();
        for (NBTTagCompound entry : entries) list.appendTag(entry);
        return list;
    }

    private static NBTTagCompound saved(int version) {
        var out = new NBTTagCompound();
        out.setInteger("DataVersion", 1343);
        if (version >= 0) {
            var forge = new NBTTagCompound();
            forge.setInteger("lc_test", version);
            out.setTag("ForgeDataVersion", forge);
        }
        return out;
    }

    @Test
    void aWalkersItemsGetTheModsItemFixes() {
        var fixer = items();
        fixer.registerVanillaWalker(FixTypes.BLOCK_ENTITY, (f, c, v) -> DataFixesManager.processItemStack(f, c, v, "held"));
        var tile = saved(-1);
        tile.setString("id", "lc_test:tile");
        tile.setTag("held", item("lc_test:old"));
        assertEquals("lc_test:new", fixer.process(FixTypes.BLOCK_ENTITY, tile).getCompoundTag("held").getString("id"));
        assertEquals("lc_test:old", tile.getCompoundTag("held").getString("id"));
    }

    @Test
    void aChunksTileEntitiesGetTheModsFixesUnlessSavedByThisVersion() {
        var fixer = CompoundDataFixer.mcc$withWalkers();
        fixer.init("lc_test", 1).registerFix(FixTypes.BLOCK_ENTITY, rename("minecraft:oldtile", "lc_test:tile"));
        assertEquals("lc_test:tile", tileAfter(fixer, -1));
        assertEquals("minecraft:oldtile", tileAfter(fixer, 1));
    }

    private static String tileAfter(CompoundDataFixer fixer, int version) {
        var tile = new NBTTagCompound();
        tile.setString("id", "minecraft:oldtile");
        var level = new NBTTagCompound();
        level.setTag("TileEntities", listOf(tile));
        var chunk = saved(version);
        chunk.setTag("Level", level);
        return fixer.process(FixTypes.CHUNK, chunk).getCompoundTag("Level").getTagList("TileEntities", 10).getCompoundTagAt(0).getString("id");
    }

    private static NBTTagCompound player() {
        var player = new NBTTagCompound();
        player.setTag("Inventory", listOf(item("lc_test:old")));
        player.setTag("EnderItems", listOf(item("lc_test:old")));
        return player;
    }

    private static String held(NBTTagCompound player, String list) {
        return player.getTagList(list, 10).getCompoundTagAt(0).getString("id");
    }

    @Test
    void aPlayersItemsGetTheModsFixes() {
        var player = player();
        player.setInteger("DataVersion", 1343);
        var out = items().process(FixTypes.PLAYER, player);
        assertEquals("lc_test:new", held(out, "Inventory"));
        assertEquals("lc_test:new", held(out, "EnderItems"));
        assertEquals("lc_test:old", held(player, "Inventory"));
    }

    @Test
    void thePlayerInLevelDatIsJudgedByTheVersionsOfTheData() {
        var data = saved(1);
        data.setTag("Player", player());
        assertEquals("lc_test:old", held(items().process(FixTypes.LEVEL, data).getCompoundTag("Player"), "Inventory"));
        var old = saved(0);
        old.setTag("Player", player());
        assertEquals("lc_test:new", held(items().process(FixTypes.LEVEL, old).getCompoundTag("Player"), "Inventory"));
    }

    @Test
    void aShulkerBoxItemsContentsGetTheModsFixes() {
        var contents = new NBTTagCompound();
        contents.setTag("Items", listOf(item("lc_test:old")));
        var tag = new NBTTagCompound();
        tag.setTag("BlockEntityTag", contents);
        var box = item("minecraft:red_shulker_box");
        box.setTag("tag", tag);
        box.setInteger("DataVersion", 1343);
        var out = items().process(FixTypes.ITEM_INSTANCE, box).getCompoundTag("tag").getCompoundTag("BlockEntityTag");
        assertEquals("lc_test:new", held(out, "Items"));
        assertFalse(out.hasKey("id"));
    }

    @Test
    void aFixNewerThanItsModIsLeftOutAsForgeDid() {
        var fixer = CompoundDataFixer.mcc$withWalkers();
        fixer.init("lc_test", 0).registerFix(FixTypes.ITEM_INSTANCE, rename("lc_test:old", "lc_test:new"));
        var item = item("lc_test:old");
        item.setInteger("DataVersion", 1343);
        assertEquals("lc_test:old", fixer.process(FixTypes.ITEM_INSTANCE, item).getString("id"));
    }

    @Test
    void withoutModFixesTheDataItselfIsHandedBack() {
        var player = player();
        assertSame(player, CompoundDataFixer.mcc$withWalkers().process(FixTypes.PLAYER, player));
    }

    /** Up to 1.10.2 the game's entities were ItemFrame and Zombie, a mod's was modid.Name: only the game's own have the game's keys. */
    @Test
    void theOldNamesOfTheGamesEntitiesAreKnown() {
        for (String id : new String[] {"minecraft:item_frame", "ItemFrame", "lc_test.Frame", "lc_test:frame"}) {
            var frame = saved(0);
            frame.setString("id", id);
            frame.setTag("Item", item("lc_test:old"));
            boolean games = !id.startsWith("lc_test");
            assertEquals(games ? "lc_test:new" : "lc_test:old", items().process(FixTypes.ENTITY, frame).getCompoundTag("Item").getString("id"), id);
        }
        for (String id : new String[] {"minecraft:villager", "Villager"}) {
            var recipe = new NBTTagCompound();
            recipe.setTag("sell", item("lc_test:old"));
            var offers = new NBTTagCompound();
            offers.setTag("Recipes", listOf(recipe));
            var villager = saved(0);
            villager.setString("id", id);
            villager.setTag("Offers", offers);
            var out = items().process(FixTypes.ENTITY, villager).getCompoundTag("Offers").getTagList("Recipes", 10).getCompoundTagAt(0);
            assertEquals("lc_test:new", out.getCompoundTag("sell").getString("id"), id);
        }
    }
}
