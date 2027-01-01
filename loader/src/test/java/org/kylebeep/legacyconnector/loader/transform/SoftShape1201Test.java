package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.SoftShape1201.Answer;
import org.kylebeep.legacyconnector.loader.transform.SoftShape1201.Decision;
import org.kylebeep.legacyconnector.loader.transform.SoftShape1201.Treatment;

class SoftShape1201Test {
    private static Decision d(String name, String desc) {
        return SoftShape1201.decide(null, name, desc, false, false, true);
    }

    @Test
    void pureQueriesAnswerDefaults() {
        assertEquals(new Decision(Treatment.DEFAULT, Answer.MAP), d("getValues", "()Ljava/util/Map;"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.ZERO), d("isEmpty", "()Z"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.ZERO), d("getCount", "(I)I"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.LIST), d("getEntries", "()Ljava/util/Collection;"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.OPTIONAL), d("findFirst", "(Ljava/lang/String;)Ljava/util/Optional;"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.NULL), d("getTarget", "(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/Block;"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.EMPTY_STRING), d("getName", "()Ljava/lang/String;"));
    }

    @Test
    void mixinAccessorNamesAreReadWithoutTheirModPrefix() {
        assertEquals(new Decision(Treatment.DEFAULT, Answer.SET), d("modid_getReplaceableBlocks", "()Ljava/util/Set;"));
        assertEquals(new Decision(Treatment.DEFAULT, Answer.LIST), d("modid$getEntries", "()Ljava/util/List;"));
        assertEquals(Treatment.THROW, d("modid_createThing", "()Ljava/lang/Object;").treatment());
        assertEquals(Treatment.THROW, d("modid_saveData", "()Ljava/lang/Object;").treatment());
        // a prefix only counts when the rest is a known verb, and only a lower-case word before the first separator is a prefix
        assertEquals(Treatment.THROW, d("frob_thing", "()Ljava/util/Set;").treatment());
        assertEquals("Foo_getBar", SoftShape1201.withoutModPrefix("Foo_getBar"));
        assertEquals("getBar", SoftShape1201.withoutModPrefix("mod2_getBar"));
    }

    @Test
    void voidMembersAreNoOpsExceptThoseOfData() {
        assertEquals(Treatment.NOOP, d("addListener", "(Ljava/lang/Object;)V").treatment());
        assertEquals(Treatment.NOOP, d("onChanged", "()V").treatment());
        assertEquals(Treatment.THROW, d("insert", "(Lnet/minecraft/world/item/ItemStack;)V").treatment());
    }

    /** A file that is cut off must not replace a good one, and a packet with a hole is read wrongly from there on. */
    @Test
    void membersThatWriteOrReadAWholeFileOrPacketThrow() {
        String tag = "Lnet/minecraft/nbt/CompoundTag;", buffer = "Lnet/minecraft/network/FriendlyByteBuf;";
        for (String desc : new String[] {"(" + tag + "Ljava/io/DataOutput;)V", "(" + tag + "Ljava/io/File;)V", "(" + tag + "Ljava/nio/file/Path;)V", "(Ljava/io/Writer;)V",
                "(Lcom/google/gson/stream/JsonWriter;)V", "(Ljava/nio/channels/FileChannel;)V", "(" + buffer + ")V", "(" + tag + buffer + ")Z", "()V"}) {
            assertEquals(Treatment.THROW, d("write", desc).treatment(), desc);
        }
        assertEquals(Treatment.THROW, d("toNetwork", "(" + buffer + ")V").treatment());
        assertEquals(Treatment.NOOP, d("handle", "(" + buffer + ")V").treatment(), "not known to write or read: quiet as before");
        assertEquals(Treatment.THROW, d("load", "(Ljava/io/File;)V").treatment(), "a mod that goes on without what the file holds writes over it");
        assertEquals(Treatment.THROW, SoftShape1201.decide("net/minecraft/nbt/NbtIo", "write", "(" + tag + ")V", false, false, true).treatment());
        assertEquals(Treatment.THROW, SoftShape1201.decide("net/minecraft/network/FriendlyByteBuf", "writeIt", "(" + tag + ")V", false, false, true).treatment());
        assertEquals(Treatment.NOOP, d("addFolder", "(Ljava/io/File;)V").treatment());
    }

    /** A throw while a chunk or a player is saved loses all of it, so what is not kept is only said. */
    @Test
    void membersThatWriteOrReadDataSayThatItIsNotKept() {
        String tag = "Lnet/minecraft/nbt/CompoundTag;";
        assertEquals(new Decision(Treatment.LOST, Answer.VOID), d("writeToNbt", "(" + tag + ")V"));
        assertEquals(new Decision(Treatment.LOST, Answer.VOID), d("addSaveData", "(" + tag + ")V"));
        assertEquals(new Decision(Treatment.LOST, Answer.VOID), d("setDirty", "()V"));
        assertEquals(Treatment.NOOP, d("render", "(F" + tag + ")V").treatment(), "draws what is in the tag");
        assertEquals(new Decision(Treatment.LOST, Answer.VOID), d("deserializeCaps", "(" + tag + ")V"));
        assertEquals(new Decision(Treatment.LOST, Answer.TAG), d("saveOptional", "()" + tag));
        assertEquals(new Decision(Treatment.LOST, Answer.JSON), d("serializeToJson", "()Lcom/google/gson/JsonElement;"));
        assertEquals(new Decision(Treatment.LOST, Answer.ZERO), d("save", "(" + tag + ")Z"));
        assertEquals(Treatment.THROW, d("serialize", "(Ljava/lang/Object;)Lnet/minecraft/world/item/Item;").treatment());
        assertEquals(Treatment.THROW, SoftShape1201.decide(null, "save", "()V", false, false, false).treatment());
    }

    @Test
    void constructorsFactoriesAndStateChangersThrow() {
        assertEquals(Treatment.THROW, d("<init>", "()V").treatment());
        assertEquals(Treatment.THROW, d("create", "()Lnet/minecraft/world/item/Item;").treatment());
        assertEquals(Treatment.THROW, d("extractItem", "(IIZ)Lnet/minecraft/world/item/ItemStack;").treatment());
        assertEquals(Treatment.THROW, d("getThing", "(Ljava/util/List;Ljava/util/List;)Lnet/minecraft/world/item/Item;").treatment());
        assertEquals(Treatment.THROW, SoftShape1201.decide(null, "getValues", "()Ljava/util/Map;", false, false, false).treatment());
        assertEquals(Treatment.THROW, d("compute", "()Lnet/minecraft/world/item/Item;").treatment());
    }

    @Test
    void fluentAndConstructionPrimitives() {
        assertEquals(Treatment.FLUENT, SoftShape1201.decide(null, "strength", "(F)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;", true, false, true).treatment());
        assertEquals(Treatment.THROW, d("tick", "()Z").treatment());
        assertEquals(Treatment.DEFAULT, SoftShape1201.decide(null, "tick", "()Z", false, true, true).treatment());
    }
}
