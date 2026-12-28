package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.Registry1182;

/**
 * Forge 36: a mod asks for the register of another mod's registry by entry class ({@code DeferredRegister.create(MultiPartType.class, modid)}) while it
 * constructs, and the owner names the registry later, in the NewRegistry event ({@code RegistryBuilder.setType(MultiPartType.class)}). The register
 * must move to that registry, or its entries never reach it.
 */
class LateNamedRegistry1182Test {
    /** An entry class no registry is known for. */
    static final class PartType {}

    @Test
    void aRegisterAskedForByClassMovesToTheRegistryMadeLater() {
        // what create(PartType.class, modid) answers while no registry is known for the class
        DeferredRegister<?> early = Registries1182.provisional(PartType.class, "projectred-transmission");
        ResourceKey<net.minecraft.core.Registry<PartType>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("cb_multipart", "multipart_types"));
        assertNotEquals(key, early.getRegistryKey());
        Registry1182.modRegistry(key, PartType.class);
        assertEquals(key, early.getRegistryKey());
        // asked for after the registry is named: that registry at once
        assertEquals(key, Registries1182.keyOf(PartType.class));
    }

    /** An entry class of a registry a mod makes with Forge 40's {@code makeRegistry(Type.class, builder)}. */
    static final class ChemicalType {}

    @Test
    void aRegistryMadeByClassGetsItsLegacyRegisterEvent() {
        // Mekanism fills its chemical registries' default entries in RegistryEvent.Register<Gas>: the registry must be typed for that event
        ResourceKey<net.minecraft.core.Registry<ChemicalType>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("somemod", "chemical"));
        DeferredRegister<ChemicalType> register = DeferredRegister.create(key, "somemod");
        try {
            Registries1182.makeRegistry(register, ChemicalType.class, legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder::new);
        } catch (NullPointerException | java.util.NoSuchElementException noModList) { // the second when another test left an empty mod list
            // making NeoForge's registry needs a running mod list (none in a unit test); the typing comes before it
        }
        assertEquals(ChemicalType.class, Registry1182.typeOf(key));
    }

    /** An entry class of a registry a mod makes with Forge 36's {@code create(Type.class, modid)} then {@code makeRegistry(name, builder)}. */
    static final class GasType {}

    @Test
    void aRegistryMadeByNameAfterARegisterByClassGetsItsLegacyRegisterEvent() {
        // 1.16: the register is asked for by entry class, the registry named later; the owner fills its default entry in RegistryEvent.Register<type>
        @SuppressWarnings("unchecked")
        DeferredRegister<GasType> register = (DeferredRegister<GasType>) Registries1182.provisional(GasType.class, "somemod");
        ResourceKey<net.minecraft.core.Registry<GasType>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("somemod", "gas"));
        try {
            Registries1182.makeRegistry(register, "gas", legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder::new);
        } catch (NullPointerException | java.util.NoSuchElementException noModList) { // the second when another test left an empty mod list
            // making NeoForge's registry needs a running mod list (none in a unit test); the naming and typing come before it
        }
        assertEquals(key, register.getRegistryKey());
        assertEquals(GasType.class, Registry1182.typeOf(key), "typed for RegistryEvent.Register<GasType>");
    }

    /** An entry class of a registry a mod makes in the NewRegistry event ({@code event.create(new RegistryBuilder().setType(Type.class))}). */
    static final class StatType {}

    @Test
    void aRegistryMadeInTheNewRegistryEventGetsItsLegacyRegisterEvent() {
        // Silent Gear names and registers its stats in RegistryEvent.Register<ItemStat>: without the event every stat's getRegistryName() was null
        Identifier name = Identifier.fromNamespaceAndPath("somemod", "stat");
        // newRegistryCreate makes NeoForge's registry (needs a running mod list, none in a unit test), then types it through this
        var builder = new legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder<StatType>().setName(name).setType(StatType.class);
        legacyconnector.v1_20_1.ForgeApi1201.typeForLegacyEvent(ResourceKey.createRegistryKey(name), builder);
        assertEquals(StatType.class, Registry1182.typeOf(ResourceKey.createRegistryKey(name)));
    }
}
