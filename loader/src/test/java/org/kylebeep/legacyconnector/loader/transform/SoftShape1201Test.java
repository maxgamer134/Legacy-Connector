package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.SoftShape1201.Answer;
import org.kylebeep.legacyconnector.loader.transform.SoftShape1201.Decision;
import org.kylebeep.legacyconnector.loader.transform.SoftShape1201.Treatment;

class SoftShape1201Test {
    private static Decision d(String name, String desc) {
        return SoftShape1201.decide(name, desc, false, false, true);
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
    void voidMembersAreNoOpsExceptDataMovers() {
        assertEquals(Treatment.NOOP, d("addListener", "(Ljava/lang/Object;)V").treatment());
        assertEquals(Treatment.NOOP, d("onChanged", "()V").treatment());
        assertEquals(Treatment.THROW, d("writeToNbt", "(Lnet/minecraft/nbt/CompoundTag;)V").treatment());
        assertEquals(Treatment.THROW, d("saveAll", "()V").treatment());
    }

    @Test
    void constructorsFactoriesAndStateChangersThrow() {
        assertEquals(Treatment.THROW, d("<init>", "()V").treatment());
        assertEquals(Treatment.THROW, d("create", "()Lnet/minecraft/world/item/Item;").treatment());
        assertEquals(Treatment.THROW, d("extractItem", "(IIZ)Lnet/minecraft/world/item/ItemStack;").treatment());
        assertEquals(Treatment.THROW, d("getThing", "(Ljava/util/List;Ljava/util/List;)Lnet/minecraft/world/item/Item;").treatment());
        assertEquals(Treatment.THROW, SoftShape1201.decide("getValues", "()Ljava/util/Map;", false, false, false).treatment());
        assertEquals(Treatment.THROW, d("compute", "()Lnet/minecraft/world/item/Item;").treatment());
    }

    @Test
    void fluentAndConstructionPrimitives() {
        assertEquals(Treatment.FLUENT, SoftShape1201.decide("strength", "(F)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;", true, false, true).treatment());
        assertEquals(Treatment.THROW, d("tick", "()Z").treatment());
        assertEquals(Treatment.DEFAULT, SoftShape1201.decide("tick", "()Z", false, true, true).treatment());
    }
}
