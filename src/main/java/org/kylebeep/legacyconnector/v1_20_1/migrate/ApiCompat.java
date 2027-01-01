package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.DataResult;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.core.HitSide;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Small 1.20.1 calls that 1.21.1 changed the shape of (registry-aware NBT, {@code NbtIo} taking {@code Path}s and an accounter, hooks that moved between NeoForge
 * classes), as static helpers the loader redirects to ({@code mc-calls.tsv}). Everything keeps the 1.20.1 meaning; where 1.21.1 needs a registry access it
 * comes from {@link MigrateContext}.
 */
public final class ApiCompat {
    private ApiCompat() {}

    // ------------------------------------------------------------------ NBT

    /** The same call typed as the extension interface the Forge method was declared on. */
    public static CompoundTag serializeNBT(net.neoforged.neoforge.common.extensions.IItemStackExtension stack) {
        return serializeNBT((ItemStack) stack);
    }

    /** {@code ItemStack.serializeNBT()} (Forge's {@code IForgeItemStack}): the 1.20.1 {@code save(new CompoundTag())}. */
    public static CompoundTag serializeNBT(ItemStack stack) {
        return ItemStackNbt.save(stack, new CompoundTag());
    }

    /** {@code BlockEntity.saveWithoutMetadata()}: the registry access of the block entity's level, else the running game's. */
    public static CompoundTag saveWithoutMetadata(BlockEntity be) {
        return OldItemKeys1201.shown(be.saveWithoutMetadata(provider(be)));
    }

    private static net.minecraft.core.HolderLookup.Provider provider(BlockEntity be) {
        Level level = be.getLevel();
        return level != null ? level.registryAccess() : MigrateContext.provider();
    }

    /** {@code DataResult.getOrThrow(boolean allowPartial, Consumer<String> onError)}. */
    public static Object getOrThrow(DataResult<?> result, boolean allowPartial, Consumer<String> onError) {
        if (allowPartial) {
            var partial = result.resultOrPartial(onError);
            return partial.orElseThrow(() -> new IllegalStateException("No result"));
        }
        return result.getOrThrow(message -> {
            onError.accept(message);
            return new IllegalStateException(message);
        });
    }

    public static CompoundTag readCompressed(InputStream in) throws IOException {
        return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
    }

    public static CompoundTag readCompressed(File file) throws IOException {
        return NbtIo.readCompressed(file.toPath(), NbtAccounter.unlimitedHeap());
    }

    /** {@code NbtIo.parseCompressed(file, visitor)} (and the 1.20.1 form with an accounter): 1.21.1 takes a path and an accounter. */
    public static void parseCompressed(File file, net.minecraft.nbt.StreamTagVisitor visitor) throws IOException {
        NbtIo.parseCompressed(file.toPath(), visitor, NbtAccounter.unlimitedHeap());
    }

    public static void parseCompressed(File file, net.minecraft.nbt.StreamTagVisitor visitor, NbtAccounter accounter) throws IOException {
        NbtIo.parseCompressed(file.toPath(), visitor, accounter);
    }

    public static void parseCompressed(InputStream in, net.minecraft.nbt.StreamTagVisitor visitor) throws IOException {
        NbtIo.parseCompressed(in, visitor, NbtAccounter.unlimitedHeap());
    }

    public static void writeCompressed(CompoundTag tag, File file) throws IOException {
        NbtIo.writeCompressed(tag, file.toPath());
    }

    public static CompoundTag read(File file) throws IOException {
        return NbtIo.read(file.toPath());
    }

    public static void write(CompoundTag tag, File file) throws IOException {
        NbtIo.write(tag, file.toPath());
    }

    // ------------------------------------------------------------------ buffers and fluids

    /** {@code FriendlyByteBuf.writeItemStack(stack, limitedTag)} of Forge: the same wire form as {@code writeItem}, the whole tag when not limited. */
    public static FriendlyByteBuf writeItemStack(FriendlyByteBuf buf, ItemStack stack, boolean limitedTag) {
        return MiscCompat.writeItem(buf, stack, limitedTag);
    }

    /**
     * {@code FriendlyByteBuf.writeFluidStack(stack)}: the one wire form of the layer, NeoForge's optional fluid stack stream codec ({@link Round4Compat}).
     * The same call reached through {@code IFriendlyByteBufExtension} (a method reference {@code buf::writeFluidStack}) goes there too; a mod that wrote one
     * way and read the other (Create's fluid tag ingredients) read an NBT tag out of codec bytes and the client could not decode the recipe list.
     */
    public static void writeFluidStack(FriendlyByteBuf buf, FluidStack stack) {
        Round4Compat.writeFluidStack(buf, stack);
    }

    /** {@code FriendlyByteBuf.readFluidStack()}: see {@link #writeFluidStack}. */
    public static FluidStack readFluidStack(FriendlyByteBuf buf) {
        return Round4Compat.readFluidStack(buf);
    }

    private static boolean warnedNullFluid;

    /**
     * {@code new FluidStack(Fluid, int)}: Forge took a null fluid, logged "Null fluid supplied to fluidstack" and made an empty stack; NeoForge throws.
     * Same here (logged once).
     */
    public static FluidStack newFluidStack(Fluid fluid, int amount) {
        if (fluid == null) {
            if (!warnedNullFluid) {
                warnedNullFluid = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").error("Null fluid supplied to fluidstack (a 1.20.1 mod's unregistered fluid); an empty stack is used",
                        new IllegalStateException("null fluid"));
            }
            return FluidStack.EMPTY;
        }
        return new FluidStack(fluid, amount);
    }

    /** {@code new FluidStack(Fluid, int, CompoundTag)}: the tag becomes the custom data component. */
    public static FluidStack fluidWithTag(Fluid fluid, int amount, CompoundTag tag) {
        FluidStack stack = newFluidStack(fluid, amount);
        if (tag != null && !stack.isEmpty()) stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag.copy()));
        return stack;
    }

    /** The fluid argument of a fluid stack subclass's super call: 1.21.1 takes the holder. */
    public static net.minecraft.core.Holder<Fluid> fluidHolder(Fluid fluid) {
        return fluid.builtInRegistryHolder();
    }

    /** A 1.20.1 stack tag as the components it becomes: the custom data, or nothing for no tag. */
    public static net.minecraft.core.component.DataComponentPatch customDataPatch(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return net.minecraft.core.component.DataComponentPatch.EMPTY;
        return net.minecraft.core.component.DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(tag.copy())).build();
    }

    // ------------------------------------------------------------------ blocks and block entities

    /** {@code Block.getLootTable()}: the id (1.21.1 answers a resource key). */
    public static ResourceLocation blockLootTable(Block block) {
        return block.getLootTable().location();
    }

    /** {@code ClientboundBlockEntityDataPacket.create(be, Function<BlockEntity, CompoundTag>)}. */
    @SuppressWarnings("unchecked")
    public static ClientboundBlockEntityDataPacket blockEntityPacket(BlockEntity be, Function<BlockEntity, CompoundTag> writer) {
        return ClientboundBlockEntityDataPacket.create(be, (b, access) -> writer.apply(b));
    }

    /**
     * {@code ClientboundBlockEntityDataPacket.getTag()}: null for a packet without data, as in 1.18 to 1.20.1. 1.21.1 answers an empty tag, which an
     * {@code onDataPacket} that hands it to its {@code load} read as "every field is gone": a block entity with the default update tag lost on the client
     * what it had worked out itself when it was placed.
     */
    public static CompoundTag blockEntityTag(ClientboundBlockEntityDataPacket packet) {
        return nullIfEmpty(packet.getTag());
    }

    static CompoundTag nullIfEmpty(CompoundTag tag) {
        return tag == null || tag.isEmpty() ? null : tag;
    }

    /** {@code BlockEntity.invalidateCaps()}: capabilities are queried live now; the cache of NeoForge is told to forget the position. */
    public static void invalidateCaps(BlockEntity be) {
        legacyconnector.v1_20_1.Caps1201.invalidate(be);
        Level level = be.getLevel();
        if (level != null && !level.isClientSide) be.invalidateCapabilities();
    }

    /** {@code BlockEntity.reviveCaps()}, {@code Entity.reviveCaps()}: capabilities have no lifecycle of their own any more. */
    public static void noCapsLifecycle(Object receiver) {}

    /** {@code Entity.invalidateCaps()}, also as the {@code super} call of a mod's own: the listeners of attached providers are told. */
    public static void invalidateEntityCaps(Object entity) {
        legacyconnector.v1_20_1.Caps1201.invalidate(entity);
    }

    private static volatile java.lang.reflect.Method upgradeHoverHook;
    private static volatile boolean upgradeHoverHookFailed;

    /**
     * 1.20.1 {@code ArmorTrim.appendUpgradeHoverText(stack, registryAccess, lines)} called by a mod: the stack's trim lines (upgrade title, pattern,
     * material), then the put-back method of the same name (private static, as Mixin adds statics; {@code ArmorTrimUpgradeHoverLegacy1201Mixin}),
     * which runs mods' injections into it, as the 1.20.1 method did after its own lines.
     */
    public static void appendUpgradeHoverText(ItemStack stack, net.minecraft.core.RegistryAccess registryAccess, java.util.List<net.minecraft.network.chat.Component> lines) {
        net.minecraft.world.item.armortrim.ArmorTrim trim = stack.get(DataComponents.TRIM);
        if (trim != null) {
            trim.addToTooltip(net.minecraft.world.item.Item.TooltipContext.of(registryAccess), lines::add, net.minecraft.world.item.TooltipFlag.NORMAL);
        }
        java.lang.reflect.Method m = upgradeHoverHook;
        if (m == null && !upgradeHoverHookFailed) {
            try {
                m = net.minecraft.world.item.armortrim.ArmorTrim.class.getDeclaredMethod("appendUpgradeHoverText", ItemStack.class,
                        net.minecraft.core.RegistryAccess.class, java.util.List.class);
                m.setAccessible(true);
                upgradeHoverHook = m;
            } catch (ReflectiveOperationException | RuntimeException e) {
                upgradeHoverHookFailed = true;
            }
        }
        if (m == null) return;
        try {
            m.invoke(null, stack, registryAccess, lines);
        } catch (ReflectiveOperationException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error err) throw err;
        }
    }

    // ------------------------------------------------------------------ hooks that moved

    /** Return value of a mod's {@code Item.getBurnTime(stack, type)} override: -1 meant "the vanilla value" in 1.20.1, 1.21.1 throws on it; take the furnace fuel data map's. */
    public static int burnResult(int result, ItemStack stack, RecipeType<?> type) {
        if (result >= 0) return result;
        var fuel = stack.getItemHolder().getData(net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FURNACE_FUELS);
        return fuel == null ? 0 : fuel.burnTime();
    }

    /**
     * A mod's read of the private {@code Ingredient.itemStacks} cache (1.20.1 filled it by {@code getItems()}; "if null, call getItems(), then use the field").
     * The field is read as it is, so that branch still runs: CoFH's counted ingredient writes its count into the freshly filled stacks (without it every Thermal
     * machine recipe showed single inputs). A Forge custom ingredient on the layer's stand-in never fills the field: it answers with {@code getItems()}.
     */
    private static final java.util.Set<net.minecraft.world.item.crafting.Ingredient> UNFILLED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Ingredients whose getItems() this thread is running on behalf of {@link #ingredientStacks}. */
    private static final ThreadLocal<java.util.Set<Object>> IN_GET_ITEMS = ThreadLocal.withInitial(() -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    public static ItemStack[] ingredientStacks(net.minecraft.world.item.crafting.Ingredient ingredient) {
        // a subclass (the layer's AbstractIngredient, a mod's or library's own ingredient) answers getItems() itself and may never fill the cache field: 1.20.1
        // code that reads the field after calling getItems() (a counted ingredient wrapper) would get null
        if (ingredient == null) return null;
        if (ingredient.getClass() != net.minecraft.world.item.crafting.Ingredient.class) {
            // a filled field is what 1.20.1 read
            ItemStack[] own = ingredient.itemStacks;
            if (own != null) return own;
            // an empty field read by the ingredient's own getItems() ("if null, fill it, return the field": Draconic Evolution's IngredientStack, KubeJS's
            // ingredients) is the field too: answering it with getItems() again recursed until the stack overflowed (recipe sync of the ATM9 pack run)
            java.util.Set<Object> busy = IN_GET_ITEMS.get();
            if (busy.contains(ingredient)) return null;
            busy.add(ingredient);
            try {
                return ingredient.getItems();
            } finally {
                busy.remove(ingredient);
            }
        }
        ItemStack[] cached = ingredient.itemStacks;
        if (cached != null) return cached;
        // "read null, call getItems(), read again": when getItems() leaves the field empty (a native optimisation mixin answers from its own cache), the
        // second read takes getItems()'s array and keeps it in the field, so the mod's writes into it (counts) stick
        synchronized (UNFILLED) {
            if (UNFILLED.remove(ingredient)) {
                ItemStack[] items = ingredient.getItems();
                if (ingredient.itemStacks == null) ingredient.itemStacks = items;
                return ingredient.itemStacks;
            }
            UNFILLED.add(ingredient);
        }
        return null;
    }

    public static int getBurnTime(ItemStack stack, RecipeType<?> type) {
        // 1.20.1 items answered -1 for "the vanilla value"; 1.21.1 throws on a negative burn time: such an item takes the furnace fuel data map's value
        if (!stack.isEmpty() && stack.getItem().getBurnTime(stack, type) < 0) {
            var fuel = stack.getItemHolder().getData(net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FURNACE_FUELS);
            return net.neoforged.neoforge.event.EventHooks.getItemBurnTime(stack, fuel == null ? 0 : fuel.burnTime(), type);
        }
        return stack.getBurnTime(type);
    }

    public static boolean onCropsGrowPre(Level level, BlockPos pos, BlockState state, boolean def) {
        return CommonHooks.canCropGrow(level, pos, state, def);
    }

    public static void onCropsGrowPost(Level level, BlockPos pos, BlockState state) {
        CommonHooks.fireCropGrowPost(level, pos, state);
    }

    /** {@code ForgeHooks.onBlockBreakEvent}: the experience to drop (always 0: it is a separate event now), or -1 when an event handler cancelled the break. */
    public static int onBlockBreakEvent(Level level, GameType mode, ServerPlayer player, BlockPos pos) {
        BlockEvent.BreakEvent event = CommonHooks.fireBlockBreak(level, mode, player, pos, level.getBlockState(pos));
        return event.isCanceled() ? -1 : 0;
    }

    public static boolean isCorrectToolForDrops(BlockState state, Player player) {
        return player.hasCorrectToolForDrops(state);
    }

    /** {@code ForgeEventFactory.canCreateFluidSource(level, pos, state, otherwise)}: what a listener says, also where that is the game's own answer, else {@code otherwise}. */
    public static boolean canCreateFluidSource(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, boolean otherwise) {
        return fluidSource(net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new FluidSource(level, pos, state)), otherwise);
    }

    static boolean fluidSource(FluidSource event, boolean otherwise) {
        return switch (legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(event)) {
            case ALLOW -> true;
            case DENY -> false;
            default -> event.said ? event.canConvert() : otherwise;
        };
    }

    /** NeoForge's event keeps only the answer, not whether anybody gave it. */
    static final class FluidSource extends net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent {
        private boolean said;

        FluidSource(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
            super(level, pos, state);
        }

        @Override
        public void setCanConvert(boolean convert) {
            super.setCanConvert(convert);
            said = true;
        }
    }

    /** {@code ForgeHooks.getCriticalHit}: the event of a critical hit, null when the hit is none (NeoForge returns the event in any case). */
    public static net.neoforged.neoforge.event.entity.player.CriticalHitEvent getCriticalHit(Player player, Entity target, boolean vanillaCritical, float damageModifier) {
        var event = CommonHooks.fireCriticalHit(player, target, vanillaCritical, damageModifier);
        return event.isCriticalHit() ? event : null;
    }

    public static PlayerInteractEvent.LeftClickBlock onLeftClickBlock(Player player, BlockPos pos, net.minecraft.core.Direction face) {
        return CommonHooks.onLeftClickBlock(player, pos, face, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
    }

    /** The looting level argument went away from the event ({@code onLivingDrops} reads it from the damage source). */
    public static boolean onLivingDrops(LivingEntity entity, DamageSource source, Collection<ItemEntity> drops, int lootingLevel, boolean recentlyHit) {
        return CommonHooks.onLivingDrops(entity, source, drops, recentlyHit);
    }

    // ------------------------------------------------------------------ particles, trees, teleporting

    /** {@code TorchBlock(props, ParticleOptions)}: 1.21.1 takes the simple particle type (anything else burns with flames). */
    public static net.minecraft.core.particles.SimpleParticleType simpleParticle(net.minecraft.core.particles.ParticleOptions options) {
        return options instanceof net.minecraft.core.particles.SimpleParticleType s ? s : net.minecraft.core.particles.ParticleTypes.FLAME;
    }

    /**
     * Replaces the removed 1.20.1 ParticleOptions.Deserializer with the
     * 1.21.1 particle codec APIs. Palladium's ParticleAbility still calls
     * getDeserializer().fromCommand() every client tick, so this cannot be a
     * null stand-in even though Minecraft itself no longer stores a
     * deserializer on ParticleType.
     */
    @SuppressWarnings("unchecked")
    public static <T extends net.minecraft.core.particles.ParticleOptions>
            LegacyParticleDeserializer<T> noDeserializer(net.minecraft.core.particles.ParticleType<T> type) {
        // the mod's own deserializer, when the type was made with one
        LegacyParticleDeserializer<?> own = PARTICLE_DESERIALIZERS.get(type);
        if (own != null) return (LegacyParticleDeserializer<T>) own;
        return new LegacyParticleDeserializer<>() {
            @Override
            public T fromCommand(net.minecraft.core.particles.ParticleType<T> ignored,
                    com.mojang.brigadier.StringReader reader)
                    throws com.mojang.brigadier.exceptions.CommandSyntaxException {
                // SimpleParticleType's legacy deserializer returned the type
                // unchanged and consumed no extra options.
                if (type instanceof net.minecraft.core.particles.SimpleParticleType simple) {
                    return (T) simple;
                }

                // The 1.21.1 ParticleArgument parser uses the particle registry
                // plus each ParticleType's codec, replacing the removed
                // ParticleOptions.Deserializer#fromCommand implementation.
                net.minecraft.resources.ResourceLocation id =
                        net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(type);
                if (id == null) {
                    throw net.minecraft.commands.arguments.ParticleArgument.ERROR_UNKNOWN_PARTICLE
                            .createWithContext(reader, type);
                }

                String options = reader.getRemaining();
                String command = id.toString();
                if (options != null && !options.isBlank()) {
                    command += " " + options.trim();
                }
                net.minecraft.core.particles.ParticleOptions parsed =
                        net.minecraft.commands.arguments.ParticleArgument.readParticle(
                                new com.mojang.brigadier.StringReader(command), MigrateContext.provider());
                if (parsed.getType() != type) {
                    throw net.minecraft.commands.arguments.ParticleArgument.ERROR_UNKNOWN_PARTICLE
                            .createWithContext(reader, id);
                }
                return (T) parsed;
            }

            @Override
            public T fromNetwork(net.minecraft.core.particles.ParticleType<T> ignored,
                    net.minecraft.network.FriendlyByteBuf buffer) {
                // SimpleParticleType has no payload in the legacy protocol.
                if (type instanceof net.minecraft.core.particles.SimpleParticleType simple) {
                    return (T) simple;
                }

                // Registry-aware particle codecs require the context carried
                // by the 1.21.1 RegistryFriendlyByteBuf.
                net.minecraft.network.RegistryFriendlyByteBuf registryBuffer =
                        buffer instanceof net.minecraft.network.RegistryFriendlyByteBuf existing
                                ? existing
                                : new net.minecraft.network.RegistryFriendlyByteBuf(
                                        buffer,
                                        MigrateContext.registries(),
                                        net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
                return type.streamCodec().decode(registryBuffer);
            }
        };
    }

    /** A {@code ParticleType.codec()} of the old shape (a plain codec) as the registry-aware stream codec the type needs on the wire. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.network.codec.StreamCodec particleStreamCodec(com.mojang.serialization.Codec codec) {
        return net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(codec);
    }

    /** The deserializer each 1.20.1 particle type was made with ({@code new ParticleType(overrideLimiter, deserializer)}; 1.21.1 takes only the flag). */
    private static final java.util.Map<Object, LegacyParticleDeserializer<?>> PARTICLE_DESERIALIZERS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** After {@code new ParticleType(flag, deserializer)} (a mod's subclass): the deserializer is kept for the type's stream codec and getDeserializer. */
    public static void rememberParticleDeserializer(Object type, Object deserializer) {
        if (type != null && deserializer instanceof LegacyParticleDeserializer<?> d) PARTICLE_DESERIALIZERS.put(type, d);
    }

    /**
     * The options of a particle whose type was made with a mod's deserializer, as the command text after the particle's name has them: up to 1.20.1 the
     * deserializer read that text. Null for every other type, and for 1.21.1's form of the options (<code>{...}</code>), which the codec reads.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.particles.ParticleOptions particleFromCommand(net.minecraft.core.particles.ParticleType<?> type, com.mojang.brigadier.StringReader reader)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        LegacyParticleDeserializer own = PARTICLE_DESERIALIZERS.get(type);
        if (own == null || reader.canRead() && reader.peek() == '{') return null;
        return own.fromCommand(type, reader);
    }

    /** One map codec per legacy particle type built from its reader and writer (the type answers the same codec each time). */
    private static final java.util.Map<Object, com.mojang.serialization.MapCodec<?>> PARTICLE_MAP_CODECS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * {@code codec()} of a mod's 1.20.1 particle type ({@code self:} row): the old codec as a map codec; when the mod answers the old codec with null
     * (it sent its particles with its own writer and deserializer only), a map codec made of those, so commands and saved data (an area effect
     * cloud's particle) can still name the particle.
     */
    @SuppressWarnings({"rawtypes"})
    public static com.mojang.serialization.MapCodec particleMapCodecOf(Object self) {
        com.mojang.serialization.Codec codec = ((LegacyParticleType) self).codec();
        if (codec != null) return EntityCompat.toMapCodec(codec);
        return PARTICLE_MAP_CODECS.computeIfAbsent(self, t -> legacyParticleMapCodec((net.minecraft.core.particles.ParticleType) t,
                PARTICLE_DESERIALIZERS.get(t), MigrateContext::registries));
    }

    /**
     * The map codec of a legacy particle type without a codec. Read: {@code {command:"<text>"}} is the 1.20.1 command text after the particle's name
     * ({@code /particle mod:name{command:"1 0 0"}}), read by the type's deserializer as 1.20.1's {@code /particle mod:name 1 0 0} did; {@code {data:[B;...]}}
     * is the particle's network form, read by the deserializer's {@code fromNetwork}. Written as {@code data} with the options' own
     * {@code writeToNetwork}, so a saved particle reads back exactly.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static com.mojang.serialization.MapCodec<net.minecraft.core.particles.ParticleOptions> legacyParticleMapCodec(net.minecraft.core.particles.ParticleType type,
            LegacyParticleDeserializer deserializer, java.util.function.Supplier<net.minecraft.core.RegistryAccess> registries) {
        return new com.mojang.serialization.MapCodec<>() {
            @Override
            public <T> java.util.stream.Stream<T> keys(com.mojang.serialization.DynamicOps<T> ops) {
                return java.util.stream.Stream.of(ops.createString("command"), ops.createString("data"));
            }

            @Override
            public <T> com.mojang.serialization.DataResult<net.minecraft.core.particles.ParticleOptions> decode(com.mojang.serialization.DynamicOps<T> ops,
                    com.mojang.serialization.MapLike<T> input) {
                String name = type.getClass().getName();
                if (deserializer == null) return com.mojang.serialization.DataResult.error(() -> "particle " + name + " has neither a codec nor a deserializer");
                T command = input.get("command");
                if (command != null) {
                    return ops.getStringValue(command).flatMap(text -> {
                        try {
                            // 1.20.1 handed the reader positioned right after the name: deserializers expect the space before their arguments
                            return com.mojang.serialization.DataResult.success(
                                    (net.minecraft.core.particles.ParticleOptions) deserializer.fromCommand(type, new com.mojang.brigadier.StringReader(" " + text)));
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException e) {
                            return com.mojang.serialization.DataResult.error(() -> "particle " + name + " command \"" + text + "\": " + e.getMessage());
                        }
                    });
                }
                T data = input.get("data");
                if (data == null) return com.mojang.serialization.DataResult.error(() -> "particle " + name + " needs command or data");
                return ops.getByteBuffer(data).flatMap(bytes -> {
                    net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(
                            io.netty.buffer.Unpooled.wrappedBuffer(bytes), registries.get());
                    try {
                        return com.mojang.serialization.DataResult.success((net.minecraft.core.particles.ParticleOptions) deserializer.fromNetwork(type, buf));
                    } catch (RuntimeException e) {
                        return com.mojang.serialization.DataResult.error(() -> "particle " + name + " data: " + e);
                    } finally {
                        buf.release();
                    }
                });
            }

            @Override
            public <T> com.mojang.serialization.RecordBuilder<T> encode(net.minecraft.core.particles.ParticleOptions options, com.mojang.serialization.DynamicOps<T> ops,
                    com.mojang.serialization.RecordBuilder<T> prefix) {
                java.lang.invoke.MethodHandle write = PARTICLE_WRITE.get(options.getClass());
                ParticleDeserializers1201.OfGame game = deserializer instanceof ParticleDeserializers1201.OfGame g ? g : null;
                if (write == null && game == null) return prefix.withErrorsFrom(com.mojang.serialization.DataResult.error(
                        () -> "particle options " + options.getClass().getName() + " cannot be written"));
                net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), registries.get());
                try {
                    if (write == null) game.write(type, options, buf);
                    else write.invoke(options, buf);
                    byte[] bytes = new byte[buf.readableBytes()];
                    buf.readBytes(bytes);
                    return prefix.add("data", ops.createByteList(java.nio.ByteBuffer.wrap(bytes)));
                } catch (VirtualMachineError e) {
                    throw e;
                } catch (Throwable e) {
                    return prefix.withErrorsFrom(com.mojang.serialization.DataResult.error(() -> "particle options " + options.getClass().getName() + ": " + e));
                } finally {
                    buf.release();
                }
            }

            @Override
            public String toString() {
                return "LegacyParticleMapCodec";
            }
        };
    }

    /** The options class's own 1.20.1 {@code writeToNetwork(FriendlyByteBuf)}, or null. */
    private static final ClassValue<java.lang.invoke.MethodHandle> PARTICLE_WRITE = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            OwnMethods1201.Own own = OwnMethods1201.nearest(type, c -> true, "writeToNetwork", void.class, net.minecraft.network.FriendlyByteBuf.class);
            return own == null ? null : own.handle();
        }
    };

    /** The options class's own 1.20.1 {@code writeToString()}, or null. */
    private static final ClassValue<java.lang.invoke.MethodHandle> PARTICLE_TEXT = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            OwnMethods1201.Own own = OwnMethods1201.nearest(type, c -> true, "writeToString", String.class);
            return own == null ? null : own.handle();
        }
    };

    /** Runs the options' own {@code writeToNetwork(buf)}; false when their class declares none. */
    static boolean writeOwn(net.minecraft.core.particles.ParticleOptions options, net.minecraft.network.FriendlyByteBuf buf) {
        java.lang.invoke.MethodHandle write = PARTICLE_WRITE.get(options.getClass());
        if (write == null) return false;
        OwnMethods1201.invoke(write, options, buf);
        return true;
    }

    /** What the options' own {@code writeToString()} answers, or null when their class declares none. */
    static String ownText(net.minecraft.core.particles.ParticleOptions options) {
        java.lang.invoke.MethodHandle text = PARTICLE_TEXT.get(options.getClass());
        return text == null ? null : (String) OwnMethods1201.invoke(text, options);
    }

    /**
     * {@code streamCodec()} of a mod's 1.20.1 particle type ({@code self:} row): 1.20.1 sent particle options with the options' own
     * {@code writeToNetwork} and read them with the type's deserializer ({@code fromNetwork}); the codec served commands and saved data only, and some
     * mods answer it with null. That pair is the stream codec when the type was made with a deserializer and the options write themselves; otherwise
     * the old codec, made registry-aware.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.network.codec.StreamCodec particleStreamCodecOf(Object self) {
        return legacyParticleStreamCodec((net.minecraft.core.particles.ParticleType) self, ((LegacyParticleType) self).codec(), PARTICLE_DESERIALIZERS.get(self));
    }

    /** The map codec of a particle type that only has a deserializer. */
    public static com.mojang.serialization.MapCodec<net.minecraft.core.particles.ParticleOptions> particleMapCodec(net.minecraft.core.particles.ParticleType<?> type,
            LegacyParticleDeserializer<?> deserializer) {
        return legacyParticleMapCodec(type, deserializer, MigrateContext::registries);
    }

    /** The network codec of a particle type that only has a deserializer. */
    @SuppressWarnings("unchecked")
    public static net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, net.minecraft.core.particles.ParticleOptions> particleStreamCodec(
            net.minecraft.core.particles.ParticleType<?> type, LegacyParticleDeserializer<?> deserializer) {
        return legacyParticleStreamCodec(type, null, deserializer);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static net.minecraft.network.codec.StreamCodec legacyParticleStreamCodec(net.minecraft.core.particles.ParticleType type, com.mojang.serialization.Codec codec,
            LegacyParticleDeserializer deserializer) {
        if (deserializer == null) {
            if (codec == null) throw new IllegalStateException("particle type " + type.getClass().getName() + " has neither a codec nor a deserializer");
            return particleStreamCodec(codec);
        }
        net.minecraft.network.codec.StreamCodec fallback = codec == null ? null : particleStreamCodec(codec);
        return new net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, net.minecraft.core.particles.ParticleOptions>() {
            @Override
            public net.minecraft.core.particles.ParticleOptions decode(net.minecraft.network.RegistryFriendlyByteBuf buf) {
                return (net.minecraft.core.particles.ParticleOptions) deserializer.fromNetwork(type, buf);
            }

            @Override
            public void encode(net.minecraft.network.RegistryFriendlyByteBuf buf, net.minecraft.core.particles.ParticleOptions options) {
                java.lang.invoke.MethodHandle write = PARTICLE_WRITE.get(options.getClass());
                if (write == null) {
                    // the game's own options class read by its own deserializer: written in the form that one reads
                    if (deserializer instanceof ParticleDeserializers1201.OfGame game) {
                        game.write(type, options, buf);
                        return;
                    }
                    if (fallback == null) throw new IllegalStateException("particle options " + options.getClass().getName() + " cannot be written");
                    fallback.encode(buf, options);
                    return;
                }
                try {
                    write.invoke(options, buf);
                } catch (RuntimeException | Error e) {
                    throw e;
                } catch (Throwable e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    /** The legacy grower behind each {@code TreeGrower} made for a sapling: asked for its feature when the tree grows (see {@code TreeGrowerLegacyMixin}). */
    private static final java.util.Map<net.minecraft.world.level.block.grower.TreeGrower, LegacyTreeGrower> LEGACY_GROWERS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static final net.minecraft.world.level.block.grower.TreeGrower NO_GROWER = new net.minecraft.world.level.block.grower.TreeGrower(
            "legacy_none", java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty());

    /** {@code new SaplingBlock(AbstractTreeGrower, props)}: a {@code TreeGrower} that asks the old grower for its feature key when a tree grows. */
    public static net.minecraft.world.level.block.grower.TreeGrower saplingGrower(LegacyTreeGrower grower) {
        // a sapling made without a grower grows its trees itself (it overrides advanceTree; the old SaplingBlock only kept the null): one that grows none
        if (grower == null) return NO_GROWER;
        net.minecraft.world.level.block.grower.TreeGrower host = grower.legacyconnector$hostGrower();
        if (host != null) return host;   // one of the game's own growers (1.16's OakTree and the like): the game's grower itself
        net.minecraft.world.level.block.grower.TreeGrower made = new net.minecraft.world.level.block.grower.TreeGrower(
                "legacy_" + grower.getClass().getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_"), java.util.Optional.empty(), java.util.Optional.empty(),
                java.util.Optional.empty());
        LEGACY_GROWERS.put(made, grower);
        return made;
    }

    /** The legacy grower a sapling's {@code TreeGrower} was made for, or null for a grower of the game or of a 1.21.1 mod. */
    @javax.annotation.Nullable
    public static LegacyTreeGrower legacyGrower(net.minecraft.world.level.block.grower.TreeGrower grower) {
        return grower == null ? null : LEGACY_GROWERS.get(grower);
    }

    /** Called by the mixin of {@code TreeGrower.getConfiguredFeature}: true when the grower is a legacy one and the answer is set. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean legacyGrowerFeature(net.minecraft.world.level.block.grower.TreeGrower grower, net.minecraft.util.RandomSource random, boolean flowers,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable cir) {
        LegacyTreeGrower legacy = LEGACY_GROWERS.get(grower);
        if (legacy == null) return false;
        try {
            cir.setReturnValue(legacy.getConfiguredFeature(random, flowers));
        } catch (RuntimeException e) {
            cir.setReturnValue(null); // a grower that needs a level to answer: no tree
        }
        return true;
    }

    /**
     * {@code Entity.changeDimension(level, teleporter)}: as Forge 1.20.1 ran it, the teleporter is first asked for the arrival ({@code getPortalInfo}: a mod's
     * portal forcer finds or builds its portal there and answers the position in it), then {@code placeEntity} moves the entity. The default teleporter arrives at
     * the same position in the other level.
     */
    public static Entity changeDimension(Entity entity, net.minecraft.server.level.ServerLevel level, legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter teleporter) {
        return DimensionTravel1201.changeDimension(entity, level, teleporter);
    }

    /**
     * Forge's {@code ITeleporter.getPortalInfo(entity, destWorld, defaultPortalInfo)} on a {@code PortalForcer} (vanilla's implemented the teleporter with
     * the default, which answers {@code defaultPortalInfo.apply(destWorld)}): a forcer that is a legacy teleporter answers itself, so a mod's override
     * still decides (Create asks the level's forcer where a track portal leads).
     */
    public static LegacyPortalInfo portalForcerInfo(net.minecraft.world.level.portal.PortalForcer forcer, Entity entity, net.minecraft.server.level.ServerLevel destWorld,
            java.util.function.Function<net.minecraft.server.level.ServerLevel, LegacyPortalInfo> defaultPortalInfo) {
        if ((Object) forcer instanceof legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter teleporter) {
            return teleporter.getPortalInfo(entity, destWorld, defaultPortalInfo);
        }
        return defaultPortalInfo.apply(destWorld);
    }

    // ------------------------------------------------------------------ parameters that came or went

    public static double zero(double ignored) {
        return 0.0;
    }

    public static float tickRate(float ignored) {
        return 20.0f;
    }

    /** The helpers below produce a parameter 1.21.1 added (null); the loader names them by the type of the old argument they are given. */
    public static Player noPlayer(net.minecraft.world.level.LevelAccessor ignored) {
        return null;
    }

    public static Player noPlayer(net.minecraft.world.level.BlockGetter ignored) {
        return null;
    }

    public static ItemStack noWeapon(ItemStack ignored) {
        return null;
    }

    public static boolean levelIsClient(net.minecraft.world.level.LevelReader level) {
        return level.isClientSide();
    }

    /** {@code Block.getCloneItemStack(BlockGetter, pos, state)}: 1.21.1 asks a {@code LevelReader}; a plain getter that is not one answers empty. */
    public static ItemStack cloneItemStack(Block block, net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        return level instanceof net.minecraft.world.level.LevelReader reader ? block.getCloneItemStack(reader, pos, state) : ItemStack.EMPTY;
    }

    /** {@code SpawnEggItem.getType(CompoundTag)}: the {@code EntityTag.id} of the old stack tag. */
    public static net.minecraft.world.entity.EntityType<?> spawnEggType(net.minecraft.world.item.SpawnEggItem egg, CompoundTag tag) {
        if (tag != null && tag.contains("EntityTag", Tag.TAG_COMPOUND)) {
            CompoundTag entity = tag.getCompound("EntityTag");
            if (entity.contains("id", Tag.TAG_STRING)) return net.minecraft.world.entity.EntityType.byString(entity.getString("id")).orElse(null);
        }
        return egg.getType(new ItemStack(egg));
    }

    /** {@code LiquidBlock.getFluid()}. */
    public static net.minecraft.world.level.material.FlowingFluid liquidFluid(net.minecraft.world.level.block.LiquidBlock block) {
        return block.fluid;
    }

    /** {@code ItemStack.getEnchantmentTags()}: the {@code Enchantments} list of the 1.20.1 stack tag. */
    public static net.minecraft.nbt.ListTag enchantmentTags(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.getTag(stack); // the stack's own list, as in 1.20.1: an entry taken out of it leaves the stack
        return tag == null ? new net.minecraft.nbt.ListTag() : tag.getList("Enchantments", net.minecraft.nbt.Tag.TAG_COMPOUND);
    }

    /** {@code FoodProperties.Builder.meat()} ({@link FoodMeat1201}). */
    public static net.minecraft.world.food.FoodProperties.Builder foodMeat(net.minecraft.world.food.FoodProperties.Builder builder) {
        return FoodMeat1201.meat(builder);
    }

    public static double blockReach(Player player) {
        return player.blockInteractionRange();
    }

    public static double entityReach(Player player) {
        return player.entityInteractionRange();
    }

    /** {@code BuildCreativeModeTabContentsEvent.accept(Supplier<? extends ItemLike>)}. */
    public static void tabAccept(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event, java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item) {
        event.accept(item.get());
    }

    public static void tabAccept(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event, java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item,
                                 net.minecraft.world.item.CreativeModeTab.TabVisibility visibility) {
        event.accept(new ItemStack(item.get()), visibility);
    }

    /** The old pure armor calculation has neither the victim nor the weapon's enchantment context. */
    public static float damageAfterAbsorb(float damage, float armor, float toughness) {
        float reduction = Mth.clamp(armor - damage / (2.0F + toughness / 4.0F), armor * 0.2F, 20.0F);
        return damage * (1.0F - reduction / 25.0F);
    }

    /** Legacy protection queries can run on the client with only the item stacks and damage source. */
    public static int damageProtection(Iterable<ItemStack> items, DamageSource source) {
        int protection = 0;
        boolean vanillaApplies = !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        for (ItemStack stack : items) {
            if (stack.isEmpty()) continue;
            for (var entry : stack.getEnchantments().entrySet()) {
                var key = entry.getKey().unwrapKey().orElse(null);
                if (key == null) continue;
                var legacy = LegacyEnchantments.REGISTRY.get(key.location());
                int level = entry.getIntValue();
                if (legacy != null) protection += legacy.getDamageProtection(level, source);
                else if (vanillaApplies) {
                    if (key.equals(Enchantments.PROTECTION)) protection += level;
                    else if (key.equals(Enchantments.FIRE_PROTECTION) && source.is(DamageTypeTags.IS_FIRE)
                            || key.equals(Enchantments.BLAST_PROTECTION) && source.is(DamageTypeTags.IS_EXPLOSION)
                            || key.equals(Enchantments.PROJECTILE_PROTECTION) && source.is(DamageTypeTags.IS_PROJECTILE)) protection += 2 * level;
                    else if (key.equals(Enchantments.FEATHER_FALLING) && source.is(DamageTypeTags.IS_FALL)) protection += 3 * level;
                }
            }
        }
        return protection;
    }

    /** {@code EnchantmentHelper.getDamageBonus(stack, mobType)}: sharpness, smite and bane of arthropods as 1.20.1 computed them, and mods' own enchantments. */
    public static float damageBonus(ItemStack stack, LegacyMobType type) {
        net.minecraft.core.HolderLookup.Provider provider = MigrateContext.provider();
        var enchantments = provider.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        float bonus = 0.0f;
        int sharp = stack.getEnchantments().getLevel(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS));
        if (sharp > 0) bonus += 1.0f + Math.max(0, sharp - 1) * 0.5f;
        if (type == LegacyMobType.UNDEAD) {
            bonus += stack.getEnchantments().getLevel(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SMITE)) * 2.5f;
        } else if (type == LegacyMobType.ARTHROPOD) {
            bonus += stack.getEnchantments().getLevel(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.BANE_OF_ARTHROPODS)) * 2.5f;
        }
        for (var e : stack.getEnchantments().entrySet()) {
            LegacyEnchantment own = LegacyEnchantmentViews.modEnchantment(e.getKey().value());
            if (own != null) bonus += own.getDamageBonus(e.getIntValue(), type, stack);
        }
        return bonus;
    }

    /** {@code EnchantmentHelper.doPostDamageEffects(attacker, target)}: what the attacker's enchantments do after a hit, not the target's. */
    public static void doPostDamageEffects(LivingEntity attacker, Entity target) {
        if (attacker != null && target != null && attacker.level() instanceof net.minecraft.server.level.ServerLevel level) {
            DamageSource source = attackBy(attacker);
            HitSide.ATTACKER.only(source, () -> net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffects(level, target, source));
        }
    }

    /**
     * A mod's own call of {@code EnchantmentHelper.doPostHurtEffects(victim, attacker)}: what the hurt entity's enchantments do (Thorns). 1.21.1's {@code hurt}
     * does not run them, the attacker's code does. A handler that stands in for the call of {@code Player.attack} and makes it itself adds nothing: there
     * the game runs them.
     */
    public static void postHurtEffects(LivingEntity victim, Entity attacker) {
        if (victim == null || victim == PLAYER_HITS.get() || !(victim.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        DamageSource source = attacker instanceof LivingEntity living ? attackBy(living)
                : attacker == null ? victim.damageSources().generic() : victim.damageSources().source(net.minecraft.world.damagesource.DamageTypes.GENERIC, attacker);
        HitSide.VICTIM.only(source, () -> net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffectsWithItemSource(level, victim, source, null));
    }

    private static DamageSource attackBy(LivingEntity attacker) {
        return attacker instanceof Player p ? attacker.damageSources().playerAttack(p) : attacker.damageSources().mobAttack(attacker);
    }

    private static final ThreadLocal<LivingEntity> PLAYER_HITS = new ThreadLocal<>();

    /** Runs the place in {@code Player.attack} where 1.20.1 made the call for {@code victim}. */
    public static void atPlayerHit(Entity victim, Runnable place) {
        LivingEntity before = PLAYER_HITS.get();
        PLAYER_HITS.set(victim instanceof LivingEntity living ? living : null);
        try {
            place.run();
        } finally {
            if (before == null) PLAYER_HITS.remove();
            else PLAYER_HITS.set(before);
        }
    }

    /** The call of 1.20.1's {@code Player.attack}, for mods' injectors at it ({@code PlayerPostHurtEffectsLegacy1201Mixin}): it does nothing itself. */
    public static void doPostHurtEffects(LivingEntity victim, Entity attacker) {}

    /**
     * Forge 1.20.1's {@code LoadingFailedException.getErrors()} (the class is NeoForge's {@code ModLoadingException} now, which holds issues): one
     * exception per issue, as Forge listed one per failed mod. A mod that reads the client mod loader's error (null while loading went well) checks this.
     */
    public static java.util.List<net.neoforged.fml.ModLoadingException> loadingErrors(net.neoforged.fml.ModLoadingException failure) {
        java.util.List<net.neoforged.fml.ModLoadingException> out = new java.util.ArrayList<>();
        if (failure == null) return out;
        for (net.neoforged.fml.ModLoadingIssue issue : failure.getIssues()) out.add(new net.neoforged.fml.ModLoadingException(issue));
        return out;
    }
}
