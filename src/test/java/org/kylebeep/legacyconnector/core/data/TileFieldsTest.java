package org.kylebeep.legacyconnector.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

/** The fields a command names at the top level of a hosted tile entity's tag are the old tile entity's own. */
class TileFieldsTest {
    private static CompoundTag tag(String text) {
        try {
            return TagParser.parseTag(text);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aTagOfTheGamesOwnKeysSaysNothing() {
        assertNull(TileFields.of(tag("{x:1,y:2,z:3,id:\"a:b\",components:{}}"), false));
        assertNull(TileFields.of(tag("{x:1,hosted:{a:1}}"), true));
    }

    @Test
    void fieldsAloneAreTheData() {
        assertEquals(tag("{x:1,color:5}"), TileFields.of(tag("{x:1,color:5}"), false));
    }

    @Test
    void mergedFieldsCountOverTheSavedOnes() {
        var merged = tag("{x:1,legacy:{HoneyLevel:0,Bees:[],flower:{X:1,Y:2}},HoneyLevel:3,flower:{X:9}}");
        assertEquals(tag("{HoneyLevel:3,Bees:[],flower:{X:9,Y:2}}"), TileFields.of(merged, true));
        assertEquals(tag("{HoneyLevel:0,Bees:[],flower:{X:1,Y:2}}"), merged.getCompound("legacy"), "the tag itself stays");
    }

    @Test
    void aSavedChunksOtherKeysAreNotTaken() {
        assertEquals(tag("{a:1}"), TileFields.of(tag("{legacy:{a:1},someMixin:{b:2},a:7}"), false));
    }

    @Test
    void anUpdateTagHoldsNoFields() {
        // LegacyBlockEntity.getUpdateTag: a custom-channel packet, a sign's lines, and a description packet whose own data stands beside the keys
        assertNull(TileFields.of(tag("{\"mcc$tileId\":\"chest\",\"mcc$channel\":\"c\",\"mcc$fml\":[B;1b,2b]}"), false));
        assertNull(TileFields.of(tag("{x:1,\"mcc$tileId\":\"Sign\",\"mcc$line0\":\"a\"}"), true));
        assertNull(TileFields.of(tag("{facing:3,\"mcc$type\":1,\"mcc$tileId\":\"chest\"}"), false), "what the packet says is for onDataPacket");
        assertEquals(tag("{a:1}"), TileFields.of(tag("{legacy:{a:1},\"mcc$tileId\":\"chest\"}"), true));
    }
}
