package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IFixableData;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer;
import org.junit.jupiter.api.Test;

/** A structure template's block entities get the mods' fixes when it is read; a current one of the world's folder does not. */
class TemplateDataFix1122Test {
    private static CompoundDataFixer fixer() {
        var fixer = CompoundDataFixer.mcc$withWalkers();
        fixer.init("lc_test", 1).registerFix(FixTypes.BLOCK_ENTITY, new IFixableData() {
            @Override
            public int getFixVersion() {
                return 1;
            }

            @Override
            public NBTTagCompound fixTagCompound(NBTTagCompound c) {
                c.setInteger("runs", c.getInteger("runs") + 1);
                return c;
            }
        });
        return fixer;
    }

    private static NBTTagCompound template() {
        var tile = new NBTTagCompound();
        tile.setString("id", "lc_test:tile");
        var block = new NBTTagCompound();
        block.setTag("nbt", tile);
        var blocks = new NBTTagList();
        blocks.appendTag(block);
        var out = new NBTTagCompound();
        out.setTag("blocks", blocks);
        return out;
    }

    private static int runs(NBTTagCompound template) {
        return template.getTagList("blocks", 10).getCompoundTagAt(0).getCompoundTag("nbt").getInteger("runs");
    }

    @Test
    void aModsTemplateGetsTheFixes() {
        var tag = template();
        tag.setInteger("DataVersion", 1343);
        var out = TemplateManager.mcc$fixed(fixer(), tag, false);
        assertEquals(1, runs(out));
        assertEquals(0, runs(tag));
        assertEquals(1343, out.getInteger("DataVersion"));
    }

    @Test
    void aTemplateWithoutADataVersionIsWalkedForVanillaAndForTheMod() {
        // as in Forge: data version 500 is behind "minecraft" too, and each fixer that is behind walks the template once
        var out = TemplateManager.mcc$fixed(fixer(), template(), false);
        assertEquals(2, runs(out));
        assertFalse(out.hasKey("DataVersion"));
    }

    @Test
    void oneTheWorldSavedWithVersionsIsNotFixedAgain() {
        var fixer = fixer();
        var tag = template();
        tag.setInteger("DataVersion", 1343);
        fixer.writeVersionData(tag);
        assertEquals(0, runs(TemplateManager.mcc$fixed(fixer, tag, true)));
    }

    @Test
    void oneTheWorldSavedWithoutVersionsIsLeftAlone() {
        var tag = template();
        tag.setInteger("DataVersion", 1343);
        assertSame(tag, TemplateManager.mcc$fixed(fixer(), tag, true));
    }
}
