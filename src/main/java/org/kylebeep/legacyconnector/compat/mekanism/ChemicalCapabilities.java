package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import legacyconnector.v1_20_1.Caps1201;

/**
 * Mekanism 10.4's four chemical capabilities on 10.7's one. A 1.20.1 mod that asks a machine for its gas handler gets the gases of 10.7's handler
 * ({@link KindViews}); a 1.20.1 mod's own blocks, items and entities answer 10.7's capability with the handlers they have of the four.
 */
public final class ChemicalCapabilities {
    private ChemicalCapabilities() {}

    /** Makes the capability of {@link IGasHandler}. */
    public static final class Gas implements Supplier<Capability<IGasHandler>> {
        @Override
        public Capability<IGasHandler> get() {
            return bound("mekanism/api/chemical/gas/IGasHandler", ChemicalKind.GAS);
        }
    }

    /** {@code Capabilities.GAS_HANDLER} of 10.4. */
    public static Capability<IGasHandler> gas() {
        return CapabilityManager.get(new CapabilityToken<IGasHandler>() {});
    }

    /** Makes the capability of {@link IInfusionHandler}. */
    public static final class Infusion implements Supplier<Capability<IInfusionHandler>> {
        @Override
        public Capability<IInfusionHandler> get() {
            return bound("mekanism/api/chemical/infuse/IInfusionHandler", ChemicalKind.INFUSION);
        }
    }

    /** {@code Capabilities.INFUSION_HANDLER} of 10.4. */
    public static Capability<IInfusionHandler> infusion() {
        return CapabilityManager.get(new CapabilityToken<IInfusionHandler>() {});
    }

    /** Makes the capability of {@link IPigmentHandler}. */
    public static final class Pigment implements Supplier<Capability<IPigmentHandler>> {
        @Override
        public Capability<IPigmentHandler> get() {
            return bound("mekanism/api/chemical/pigment/IPigmentHandler", ChemicalKind.PIGMENT);
        }
    }

    /** {@code Capabilities.PIGMENT_HANDLER} of 10.4. */
    public static Capability<IPigmentHandler> pigment() {
        return CapabilityManager.get(new CapabilityToken<IPigmentHandler>() {});
    }

    /** Makes the capability of {@link ISlurryHandler}. */
    public static final class Slurry implements Supplier<Capability<ISlurryHandler>> {
        @Override
        public Capability<ISlurryHandler> get() {
            return bound("mekanism/api/chemical/slurry/ISlurryHandler", ChemicalKind.SLURRY);
        }
    }

    /** {@code Capabilities.SLURRY_HANDLER} of 10.4. */
    public static Capability<ISlurryHandler> slurry() {
        return CapabilityManager.get(new CapabilityToken<ISlurryHandler>() {});
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> Capability<T> bound(String name, ChemicalKind kind) {
        Function<Object, Object> view = all -> KindViews.of(kind, (IChemicalHandler) all);
        return new Capability<T>(name, (BlockCapability) Capabilities.CHEMICAL.block(), (EntityCapability) Capabilities.CHEMICAL.entity(),
                (ItemCapability) Capabilities.CHEMICAL.item(), (Function) view);
    }

    /** The one 10.7 handler of an object that answers 1.20.1's getCapability, or null when it has none of the four. */
    static IChemicalHandler handlers(ICapabilityProvider provider, Direction side) {
        return KindViews.combine(new KindHandler[] {ask(provider, gas(), side), ask(provider, infusion(), side), ask(provider, pigment(), side), ask(provider, slurry(), side)});
    }

    private static <T extends KindHandler> T ask(ICapabilityProvider provider, Capability<T> cap, Direction side) {
        return provider.getCapability(cap, side).resolve().orElse(null);
    }

    /** What {@code Forge1201Runtime} does for items, fluids and energy: 1.20.1 mods' objects answer 10.7's capability. */
    public static void register(RegisterCapabilitiesEvent event) {
        Set<String> mods = Forge1201Runtime.modIds();
        for (var entry : BuiltInRegistries.BLOCK_ENTITY_TYPE.entrySet()) {
            if (!mods.contains(entry.getKey().location().getNamespace())) continue;
            event.registerBlockEntity(Capabilities.CHEMICAL.block(), entry.getValue(),
                    (be, side) -> be instanceof ICapabilityProvider p ? Caps1201.bridged(be, () -> handlers(p, side)) : null);
        }
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            if (!mods.contains(entry.getKey().location().getNamespace()) || !(entry.getValue() instanceof Caps1201.InitCapabilities1201)) continue;
            event.registerItem(Capabilities.CHEMICAL.item(), (stack, context) -> {
                ICapabilityProvider p = Caps1201.itemProvider(stack);
                return p == null ? null : Caps1201.bridged(stack, () -> handlers(p, null));
            }, entry.getValue());
            event.registerItem(Capabilities.RADIATION_SHIELDING, (stack, context) -> {
                ICapabilityProvider p = Caps1201.itemProvider(stack);
                return p == null ? null : Caps1201.bridged(stack, () -> p.getCapability(RadiationCapability.shielding(), null).resolve().orElse(null));
            }, entry.getValue());
        }
        for (var entry : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            if (!mods.contains(entry.getKey().location().getNamespace())) continue;
            event.registerEntity(Capabilities.CHEMICAL.entity(), entry.getValue(),
                    (entity, context) -> entity instanceof ICapabilityProvider p ? Caps1201.bridged(entity, () -> handlers(p, context instanceof Direction d ? d : null)) : null);
        }
    }
}
