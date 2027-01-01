package org.kylebeep.legacyconnector.compat.mekanism;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalBuilder;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.providers.IChemicalProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Members of Mekanism 10.4's chemicals and stacks that 10.7 dropped (rows of {@code lib-calls.tsv}); links against 10.7, so only those rows reach it. */
public final class ChemicalCompat {
    private ChemicalCompat() {}

    private static final IForgeRegistry<?>[] REGISTRIES = new IForgeRegistry<?>[ChemicalKind.values().length];

    /** One of the four registries: the entries of that kind in the merged one, and the empty chemical. */
    static synchronized IForgeRegistry<?> registry(ChemicalKind kind) {
        IForgeRegistry<?> r = REGISTRIES[kind.ordinal()];
        if (r == null) {
            REGISTRIES[kind.ordinal()] = r = new ForgeRegistryWrapper<>(MekanismAPI.CHEMICAL_REGISTRY,
                    ForgeRegistry.View.filter(c -> c instanceof Chemical chemical && kind.matches(chemical)));
        }
        return r;
    }

    // ---- GasBuilder, InfuseTypeBuilder, PigmentBuilder and SlurryBuilder.builder(texture): the kind stays known (lib-members.tsv tells the four apart)

    public static ChemicalBuilder gas(ResourceLocation texture) {
        return ChemicalBuilder.builder(ChemicalKind.GAS.texture(texture));
    }

    public static ChemicalBuilder infuseType(ResourceLocation texture) {
        return ChemicalBuilder.builder(ChemicalKind.INFUSION.texture(texture));
    }

    public static ChemicalBuilder pigment(ResourceLocation texture) {
        return ChemicalBuilder.builder(ChemicalKind.PIGMENT.texture(texture));
    }

    public static ChemicalBuilder slurry(ResourceLocation texture) {
        return ChemicalBuilder.builder(ChemicalKind.SLURRY.texture(texture));
    }

    /** {@code new GasStack(IGasProvider, amount)}: 10.7 takes the chemical. Its registry objects were providers themselves in 10.4 and are not in 10.7. */
    public static Chemical chemical(IChemicalProvider provider) {
        return chemicalOf(provider);
    }

    public static Chemical chemicalOf(Object provider) {
        return provider instanceof java.util.function.Supplier<?> s && !(provider instanceof IChemicalProvider) ? (Chemical) s.get() : ((IChemicalProvider) provider).getChemical();
    }

    /** {@code new SlurryRegistryObject(dirty, clean)}: 10.7 wants its own holders of the two registered slurries. */
    public static mekanism.common.registration.impl.DeferredChemical<Chemical> deferred(net.neoforged.neoforge.registries.DeferredHolder<Chemical, ? extends Chemical> registered) {
        return new mekanism.common.registration.impl.DeferredChemical<>(registered.getKey());
    }

    /** {@code new GasStack(GasStack, amount)}. */
    public static Chemical chemical(ChemicalStack stack) {
        return stack.isEmpty() ? MekanismAPI.EMPTY_CHEMICAL : stack.getChemical();
    }

    public static boolean isTypeEqual(ChemicalStack stack, ChemicalStack other) {
        return chemical(stack) == chemical(other);
    }

    public static boolean isTypeEqual(ChemicalStack stack, Chemical chemical) {
        return chemical(stack) == chemical;
    }

    /** {@code ChemicalUtils.insert} of 10.4 over a handler's tanks: those that hold the chemical first, then the empty ones; {@code empty} when all of it went in. */
    public static ChemicalStack insert(ChemicalStack stack, Action action, ChemicalStack empty, java.util.function.IntSupplier tanks,
            it.unimi.dsi.fastutil.ints.Int2ObjectFunction<ChemicalStack> inTank, InsertChemical insert) {
        int count = tanks.getAsInt();
        if (count == 1) return insert.insert(0, stack, action);
        var order = new it.unimi.dsi.fastutil.ints.IntArrayList();
        int same = 0;
        for (int tank = 0; tank < count; tank++) {
            ChemicalStack there = inTank.get(tank);
            if (there.isEmpty()) order.add(tank);
            else if (isTypeEqual(there, stack)) order.add(same++, tank);
        }
        ChemicalStack left = stack;
        for (int tank : order) {
            left = insert.insert(tank, left, action);
            if (left.isEmpty()) return empty;
        }
        return left;
    }

    /**
     * {@code ChemicalUtils.extract(amount)} of 10.4: out of the tanks in their order, all of the chemical the first one gave; {@code empty} when nothing
     * came out. As there, what the first tank gave is the stack that grows.
     */
    public static ChemicalStack extract(long amount, Action action, ChemicalStack empty, java.util.function.IntSupplier tanks,
            it.unimi.dsi.fastutil.ints.Int2ObjectFunction<ChemicalStack> inTank, ExtractChemical extract) {
        int count = tanks.getAsInt();
        if (count == 1) return extract.extract(0, amount, action);
        ChemicalStack out = empty;
        long left = amount;
        for (int tank = 0; tank < count; tank++) {
            if (!out.isEmpty() && !isTypeEqual(out, inTank.get(tank))) continue;
            ChemicalStack some = extract.extract(tank, left, action);
            if (some.isEmpty()) continue;
            left -= some.getAmount();
            if (out.isEmpty()) out = some;
            else out.grow(some.getAmount());
            if (left == 0) break;
        }
        return out;
    }

    /** {@code ChemicalUtils.extract(stack)} of 10.4: as much as {@code stack} has, of its chemical only. */
    public static ChemicalStack extract(ChemicalStack stack, Action action, ChemicalStack empty, java.util.function.IntSupplier tanks,
            it.unimi.dsi.fastutil.ints.Int2ObjectFunction<ChemicalStack> inTank, ExtractChemical extract) {
        int count = tanks.getAsInt();
        if (count == 1) {
            ChemicalStack there = inTank.get(0);
            return there.isEmpty() || !isTypeEqual(there, stack) ? empty : extract.extract(0, stack.getAmount(), action);
        }
        ChemicalStack out = empty;
        long left = stack.getAmount();
        for (int tank = 0; tank < count; tank++) {
            if (!isTypeEqual(stack, inTank.get(tank))) continue;
            ChemicalStack some = extract.extract(tank, left, action);
            if (some.isEmpty()) continue;
            left -= some.getAmount();
            if (out.isEmpty()) out = some;
            else out.grow(some.getAmount());
            if (left == 0) break;
        }
        return out;
    }

    public static ChemicalStack emptyStack(IChemicalHandler handler) {
        return handler instanceof KindHandler k ? k.getEmptyStack() : ChemicalStack.EMPTY;
    }

    // ---- NBT and packets: 10.4's own form, so that what a mod saved in a 1.20.1 world is read back

    static Chemical readChemical(CompoundTag nbt) {
        if (nbt == null) return MekanismAPI.EMPTY_CHEMICAL;
        for (ChemicalKind kind : ChemicalKind.values()) {
            // the loader merged the four readFromNBT: the key tells whose it was
            ResourceLocation id = nbt.contains(kind.nbtKey, 8) ? ResourceLocation.tryParse(nbt.getString(kind.nbtKey)) : null;
            if (id != null && MekanismAPI.CHEMICAL_REGISTRY.containsKey(id)) return MekanismAPI.CHEMICAL_REGISTRY.get(id);
        }
        return MekanismAPI.EMPTY_CHEMICAL;
    }

    static void writeChemical(CompoundTag nbt, Chemical chemical) {
        nbt.putString(ChemicalKind.of(chemical).nbtKey, chemical.getRegistryName().toString());
    }

    public static ChemicalStack readFromNBT(CompoundTag nbt) {
        Chemical chemical = readChemical(nbt);
        long amount = chemical.isEmptyType() ? 0 : nbt.getLong("amount");
        return amount <= 0 ? ChemicalStack.EMPTY : new ChemicalStack(chemical, amount);
    }

    public static CompoundTag write(ChemicalStack stack, CompoundTag nbt) {
        writeChemical(nbt, chemical(stack));
        nbt.putLong("amount", stack.getAmount());
        return nbt;
    }

    static Chemical readChemical(FriendlyByteBuf buffer) {
        return MekanismAPI.CHEMICAL_REGISTRY.byIdOrThrow(buffer.readVarInt());
    }

    static void writeChemical(FriendlyByteBuf buffer, Chemical chemical) {
        buffer.writeVarInt(MekanismAPI.CHEMICAL_REGISTRY.getIdOrThrow(chemical));
    }

    public static ChemicalStack readFromPacket(FriendlyByteBuf buffer) {
        Chemical chemical = readChemical(buffer);
        return chemical.isEmptyType() ? ChemicalStack.EMPTY : new ChemicalStack(chemical, buffer.readVarLong());
    }

    public static void writeToPacket(ChemicalStack stack, FriendlyByteBuf buffer) {
        writeChemical(buffer, chemical(stack));
        if (!stack.isEmpty()) buffer.writeVarLong(stack.getAmount());
    }

    // ---- ChemicalUtils' own forms of them

    /** {@code ChemicalUtils.writeChemicalStack}: whether there is one, then the stack. */
    public static void writeChemicalStack(FriendlyByteBuf buffer, ChemicalStack stack) {
        buffer.writeBoolean(!stack.isEmpty());
        if (!stack.isEmpty()) writeToPacket(stack, buffer);
    }

    /** {@code ChemicalUtils.readGasStack} and the three others. */
    public static ChemicalStack readChemicalStack(FriendlyByteBuf buffer) {
        return buffer.readBoolean() ? readFromPacket(buffer) : ChemicalStack.EMPTY;
    }

    public static Chemical readChemicalFromNBT(CompoundTag nbt, Chemical empty, String key, java.util.function.Function<ResourceLocation, Chemical> byId) {
        return nbt == null || nbt.isEmpty() ? empty : byId.apply(ResourceLocation.parse(nbt.getString(key)));
    }

    public static Chemical readChemicalFromRegistry(ResourceLocation id, Chemical empty, legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<Chemical> registry) {
        Chemical found = id == null ? null : registry.getValue(id);
        return found == null ? empty : found;
    }
}
