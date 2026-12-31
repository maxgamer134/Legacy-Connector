package legacyconnector.v1_12_2.net.minecraft.util.datafix;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

/** A mod's data fix runs on data older than its version, in version order. */
class ModDataFixes1122Test {
    private static IFixableData fix(int version) {
        return new IFixableData() {
            @Override
            public int getFixVersion() {
                return version;
            }

            @Override
            public NBTTagCompound fixTagCompound(NBTTagCompound compound) {
                compound.setString("ran", compound.getString("ran") + version + ";");
                return compound;
            }
        };
    }

    private static String ran(DataFixer fixer, int dataVersion) {
        var tag = new NBTTagCompound();
        tag.setInteger("DataVersion", dataVersion);
        return fixer.process(FixTypes.BLOCK_ENTITY, tag).getString("ran");
    }

    @Test
    void newerFixesRunInOrder() {
        var fixer = new DataFixer(10);
        fixer.registerFix(FixTypes.BLOCK_ENTITY, fix(5));
        fixer.registerFix(FixTypes.BLOCK_ENTITY, fix(3));
        fixer.registerFix(FixTypes.BLOCK_ENTITY, fix(11));

        assertEquals("3;5;", ran(fixer, 2));
        assertEquals("5;", ran(fixer, 3));
        assertEquals("", ran(fixer, 5));
        assertEquals("", ran(fixer, 1343));
    }
}
