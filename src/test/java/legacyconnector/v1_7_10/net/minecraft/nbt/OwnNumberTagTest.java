package legacyconnector.v1_7_10.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import testmod1710.LoadOrder1710;

/** A number tag of a mod's own class stays in the compound and answers itself, until something else is written there. */
class OwnNumberTagTest {
    @Test
    void theModsTagAnswers() {
        var tag = new NBTTagCompound();
        var own = new LoadOrder1710.Once((byte) 3);
        tag.setTag("n", own);
        assertSame(own, tag.getTag("n"));
        assertEquals(9, tag.getByte("n"));
        assertEquals(3, tag.getByte("n"));
        assertEquals(3, tag.mcc$modern().getByte("n"));
    }

    @Test
    void anEqualNumberWrittenLaterTakesItsPlace() {
        var tag = new NBTTagCompound();
        tag.setTag("n", new LoadOrder1710.Once((byte) 3));
        tag.setByte("n", (byte) 3); // the present game has one tag object for each byte
        assertEquals(3, tag.getByte("n"));
        tag.setTag("n", new LoadOrder1710.Once((byte) 3));
        tag.removeTag("n");
        assertEquals(0, tag.getByte("n"));
        assertNull(tag.getTag("n"));
    }
}
