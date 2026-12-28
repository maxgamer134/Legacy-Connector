package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * 1.19.2's {@code Holder.Reference.getType()}: mods bind the intrusive holder of an object they built and leave out of the registry only when the
 * holder answers INTRUSIVE (a null answer left it unbound, and the item registry's freeze put the mod down as failed).
 */
class HolderType1192Test {
    private static final HolderOwner<Object> OWNER = new HolderOwner<>() {};

    @Test
    void aHolderAnswersItsType() {
        assertEquals(Holder.Reference.Type.INTRUSIVE, HolderSets1192.referenceType(Holder.Reference.createIntrusive(OWNER, new Object())));
        ResourceKey<Object> key = ResourceKey.create((ResourceKey) Registries.ITEM, Identifier.fromNamespaceAndPath("somemod", "thing"));
        assertEquals(Holder.Reference.Type.STAND_ALONE, HolderSets1192.referenceType(Holder.Reference.createStandAlone(OWNER, key)));
    }
}
