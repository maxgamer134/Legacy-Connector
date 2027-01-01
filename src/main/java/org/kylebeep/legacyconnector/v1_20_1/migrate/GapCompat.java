package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Small signature changes between 1.20.1 and 1.21.1 that the ATM 9 gap report of 2026-11-13 listed (rows in {@code mc-calls.tsv}): constructors that
 * gained a parameter, loot table ids that became resource keys, records that lost their getters.
 */
public final class GapCompat {
    private GapCompat() {}

    /** {@code new BlockSourceImpl(level, pos)}: the dispenser source is a record now; the state and block entity are read from the level. */
    public static net.minecraft.core.dispenser.BlockSource newBlockSource(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return new net.minecraft.core.dispenser.BlockSource(level, pos, level.getBlockState(pos), be instanceof DispenserBlockEntity d ? d : null);
    }

    /** {@code StructureManager.getStructureWithPieceAt(pos, ResourceKey<Structure>)}: the key is looked up in the structure registry. */
    public static StructureStart structureWithPieceAt(StructureManager manager, BlockPos pos, ResourceKey<?> key) {
        @SuppressWarnings("unchecked")
        Structure structure = manager.registryAccess().registryOrThrow(Registries.STRUCTURE).get((ResourceKey<Structure>) key);
        return structure == null ? StructureStart.INVALID_START : manager.getStructureWithPieceAt(pos, structure);
    }

    /**
     * {@code ChunkStatus.getRange()}: how many chunks around the one in work the step to this status reads (8 for the structure references). 1.21.1 keeps
     * that in the generation pyramid.
     */
    public static int chunkStatusRange(net.minecraft.world.level.chunk.status.ChunkStatus status) {
        return net.minecraft.world.level.chunk.status.ChunkPyramid.GENERATION_PYRAMID.getStepTo(status).directDependencies().getRadius();
    }

    private static ResourceKey<LootTable> table(ResourceLocation id) {
        return ResourceKey.create(Registries.LOOT_TABLE, id);
    }

    /** {@code BrushableBlockEntity.setLootTable(ResourceLocation, long)}. */
    public static void setLootTable(BrushableBlockEntity entity, ResourceLocation id, long seed) {
        entity.setLootTable(table(id), seed);
    }

    /** {@code AbstractMinecartContainer.setLootTable(ResourceLocation, long)} (chest, hopper minecarts). */
    public static void setLootTable(net.minecraft.world.entity.vehicle.AbstractMinecartContainer minecart, ResourceLocation id, long seed) {
        minecart.setLootTable(table(id), seed);
    }

    /** {@code new SpawnData(entityTag, customSpawnRules)}: 1.21.1 added the equipment table (none). */
    public static net.minecraft.world.level.SpawnData newSpawnData(CompoundTag entity, Optional<net.minecraft.world.level.SpawnData.CustomSpawnRules> rules) {
        return new net.minecraft.world.level.SpawnData(entity, rules, Optional.empty());
    }

    /** {@code Player.triggerRecipeCrafted(Recipe, List)}: 1.21.1 takes the holder (the recipe's id is looked up in the recipe manager). */
    public static void triggerRecipeCrafted(Player player, Recipe<?> recipe, List<ItemStack> items) {
        ResourceLocation id = RecipeCompat.getId(recipe);
        if (id == null) id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "unknown");
        player.triggerRecipeCrafted(new RecipeHolder<>(id, recipe), items);
    }

    /** {@code ClientboundForgetLevelChunkPacket.getX()}: the packet is a record of the chunk position now. */
    public static int forgetX(net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket packet) {
        return packet.pos().x;
    }

    public static int forgetZ(net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket packet) {
        return packet.pos().z;
    }

    /**
     * {@code ClientboundSetEntityMotionPacket.getXa/getYa/getZa()}: 1.20.1 returned the packet's own int field (the motion times 8000 as the vanilla constructor
     * stores it, or whatever a mixin put there: CoFH Core stores half-float bits), 1.21.1 returns that field divided by 8000 as a double. Multiplying back gives
     * the field again: a/8000.0*8000.0 is within half an ulp of a for a 32-bit int, so the rounding is exact.
     */
    public static int motionXa(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return (int) Math.round(packet.getXa() * 8000.0);
    }

    public static int motionYa(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return (int) Math.round(packet.getYa() * 8000.0);
    }

    public static int motionZa(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet) {
        return (int) Math.round(packet.getZa() * 8000.0);
    }

    // ---- round 2: arrows, spawn rules, experience drops, simple containers

    /** The 1.20.1 parameter of {@code ArrowItem.isInfinite} was a Player; the shooter in 1.21.1 may be any living entity (null for a mob). */
    public static net.minecraft.world.entity.player.Player asPlayer(net.minecraft.world.entity.LivingEntity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player p ? p : null;
    }

    /**
     * {@code BlockState.isValidSpawn(level, pos, placementType, entityType)} (Forge 40-47): the block's own override ({@link LegacySpawnRuleSource}),
     * else Forge's default, the state's spawn predicate.
     */
    public static boolean stateIsValidSpawn(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos,
            net.minecraft.world.entity.SpawnPlacementType type, net.minecraft.world.entity.EntityType<?> entityType) {
        return blockIsValidSpawn(state.getBlock(), state, level, pos, type, entityType);
    }

    /** {@code block.isValidSpawn(state, level, pos, placementType, entityType)}: the block's own override, else the state's spawn predicate. */
    public static boolean blockIsValidSpawn(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.entity.SpawnPlacementType type, net.minecraft.world.entity.EntityType<?> entityType) {
        if (block instanceof LegacySpawnRuleSource own) return own.isValidSpawn(state, level, pos, type, entityType);
        return state.isValidSpawn(level, pos, entityType);
    }

    /** {@code super.isValidSpawn(...)} inside an override: Forge's default, the state's spawn predicate. */
    public static boolean blockIsValidSpawnDefault(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.entity.SpawnPlacementType type, net.minecraft.world.entity.EntityType<?> entityType) {
        return state.isValidSpawn(level, pos, entityType);
    }

    /** {@code BlockState.getExpDrop(level, random, pos, fortune, silkTouch)}: as {@link #expDrop}. */
    public static int stateExpDrop(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.LevelReader level,
            net.minecraft.util.RandomSource random, BlockPos pos, int fortune, int silkTouch) {
        return expDrop(state.getBlock(), state, level, pos, fortune, silkTouch);
    }

    /**
     * A legacy {@code getExpDrop(.., fortune, silkTouch)} question (Forge 1.16-1.20.1) asked of the block: NeoForge asks with the breaker's tool, so the block
     * gets a tool carrying those enchantment levels ({@link #toolWith}), and the answer passes the enchantments' experience effects as the game's own break
     * does ({@code EnchantmentHelper.processBlockExperience}: silk touch gives none, as Forge's blocks answered). Without a server level to run the
     * effects in (a client level), silk touch answers 0 directly.
     */
    public static int expDrop(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelReader level, BlockPos pos, int fortune, int silkTouch) {
        return expDrop(null, block, state, level, pos, fortune, silkTouch);
    }

    /**
     * {@code super.getExpDrop(state, level, .., pos, fortune, silkTouch)} inside a legacy override (Forge 1.16-1.20.1): Forge's answer of the game class
     * the mod's block extends, asked the same way as {@link #expDrop}: no experience for a plain block, the ore's, spawner's or sculk block's own for
     * those (Forge patched them to override it; NeoForge 1.21.1's classes answer the same through its {@code getExpDrop}, called on the game class
     * without going back through the mod's bridged override).
     */
    public static int expDropAbove(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelReader level, BlockPos pos, int fortune, int silkTouch) {
        return expDrop(GAME_EXP_DROP.get(block.getClass()), block, state, level, pos, fortune, silkTouch);
    }

    private static int expDrop(java.lang.invoke.MethodHandle game, net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelReader level, BlockPos pos, int fortune, int silkTouch) {
        if (!(level instanceof net.minecraft.world.level.LevelAccessor accessor)) return 0;
        ItemStack tool = toolWith(level.registryAccess(), fortune, silkTouch);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        int xp;
        if (game == null) {
            xp = block.getExpDrop(state, accessor, pos, blockEntity, null, tool);
        } else {
            xp = gameExpDrop(block, state, accessor, pos, blockEntity, null, tool);
        }
        if (accessor instanceof net.minecraft.world.level.ServerLevelAccessor server) {
            return net.minecraft.world.item.enchantment.EnchantmentHelper.processBlockExperience(server.getLevel(), tool, xp);
        }
        return silkTouch > 0 ? 0 : xp;
    }

    /** NeoForge's {@code getExpDrop} of the game class a mod's block extends, without the mod's own. */
    static int gameExpDrop(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockEntity blockEntity, net.minecraft.world.entity.Entity breaker, ItemStack tool) {
        try {
            return (int) GAME_EXP_DROP.get(block.getClass()).invoke(block, state, level, pos, blockEntity, breaker, tool);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The tool of a legacy question that gave only enchantment levels: an item of no tool kind (a stick, which no block treats as its tool) carrying
     * fortune and silk touch at those levels; no stack (bare hand) when both are 0. A level the world's enchantment registry lacks is left out.
     */
    public static ItemStack toolWith(net.minecraft.core.HolderLookup.Provider registries, int fortune, int silkTouch) {
        if (fortune <= 0 && silkTouch <= 0) return ItemStack.EMPTY;
        ItemStack tool = new ItemStack(net.minecraft.world.item.Items.STICK);
        var enchantments = registries.lookup(Registries.ENCHANTMENT);
        if (enchantments.isEmpty()) return tool;
        if (fortune > 0) enchantments.get().get(net.minecraft.world.item.enchantment.Enchantments.FORTUNE).ifPresent(h -> tool.enchant(h, fortune));
        if (silkTouch > 0) enchantments.get().get(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH).ifPresent(h -> tool.enchant(h, silkTouch));
        return tool;
    }

    /** {@code block.getExpDrop(state, level, random, pos, fortune, silkTouch)} (Forge 1.19-1.20.1): as {@link #expDrop}. */
    public static int blockExpDrop(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelReader level, net.minecraft.util.RandomSource random, BlockPos pos, int fortune, int silkTouch) {
        return expDrop(block, state, level, pos, fortune, silkTouch);
    }

    /** {@code super.getExpDrop(state, level, random, pos, fortune, silkTouch)} inside an override: as {@link #expDropAbove}. */
    public static int blockExpDropDefault(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelReader level, net.minecraft.util.RandomSource random, BlockPos pos, int fortune, int silkTouch) {
        return expDropAbove(block, state, level, pos, fortune, silkTouch);
    }

    /** NeoForge's {@code getExpDrop} of the nearest game class ({@code net.minecraft}) above a block class: mods' classes never live in that package. */
    private static final ClassValue<java.lang.invoke.MethodHandle> GAME_EXP_DROP = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            Class<?> game = type;
            while (game != null && !game.getName().startsWith("net.minecraft.")) game = game.getSuperclass();
            if (game == null) throw new IllegalStateException(type.getName() + " has no game block class above it");
            try {
                GapCompat.class.getModule().addReads(game.getModule());
                return java.lang.invoke.MethodHandles.privateLookupIn(game, java.lang.invoke.MethodHandles.lookup()).findSpecial(game, "getExpDrop",
                        java.lang.invoke.MethodType.methodType(int.class, net.minecraft.world.level.block.state.BlockState.class,
                                net.minecraft.world.level.LevelAccessor.class, BlockPos.class, BlockEntity.class, net.minecraft.world.entity.Entity.class,
                                ItemStack.class), game);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("getExpDrop of " + game.getName(), e);
            }
        }
    };

    /** The random source of the level (the 1.20.1 {@code getExpDrop} got one). */
    public static net.minecraft.util.RandomSource randomOf(net.minecraft.world.level.LevelAccessor level) {
        return level.getRandom();
    }

    /** The fortune level of the tool a block was broken with (the 1.20.1 {@code getExpDrop} got the level as an argument). */
    public static int fortune(net.minecraft.world.item.ItemStack tool) {
        return enchantLevel(tool, net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
    }

    public static int silkTouch(net.minecraft.world.item.ItemStack tool) {
        return enchantLevel(tool, net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH);
    }

    private static int enchantLevel(net.minecraft.world.item.ItemStack tool, ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        if (tool == null || tool.isEmpty()) return 0;
        return tool.getEnchantmentLevel(MigrateContext.provider().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key));
    }

    /** {@code DamageSource.isIndirect()}: the direct entity is not the one that caused the damage (the negation of 1.21.1's {@code isDirect}). */
    public static boolean isIndirect(net.minecraft.world.damagesource.DamageSource source) {
        return !source.isDirect();
    }

    /** Whether a container's class has its own {@code createTag} / {@code fromTag} (a mod's override of the old one is bridged to 1.21.1's). */
    private record OwnTags(boolean create, boolean from) {}

    private static final ClassValue<OwnTags> OWN_TAGS = new ClassValue<>() {
        @Override
        protected OwnTags computeValue(Class<?> type) {
            var provider = net.minecraft.core.HolderLookup.Provider.class;
            return new OwnTags(own(type, "createTag", net.minecraft.nbt.ListTag.class, provider), own(type, "fromTag", void.class, net.minecraft.nbt.ListTag.class, provider));
        }

        private boolean own(Class<?> type, String name, Class<?> returns, Class<?>... args) {
            // only that method is looked at: a server has no client classes another one may name
            var found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, name, java.lang.invoke.MethodType.methodType(returns, args));
            return found == null || found.declaredBy() != net.minecraft.world.SimpleContainer.class
                    && found.declaredBy() != net.minecraft.world.inventory.PlayerEnderChestContainer.class;
        }
    };

    /** {@code SimpleContainer.createTag()}: the stacks as {@link ItemStackNbt#save} writes them (1.20.1's keys, 1.21.1's beside them); a class with its own method is asked. */
    public static net.minecraft.nbt.ListTag containerCreateTag(net.minecraft.world.SimpleContainer container) {
        if (OWN_TAGS.get(container.getClass()).create()) return container.createTag(MigrateContext.provider());
        if (container instanceof net.minecraft.world.inventory.PlayerEnderChestContainer) return withOldKeys(container.createTag(MigrateContext.provider()), 0);
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) list.add(ItemStackNbt.save(stack, new net.minecraft.nbt.CompoundTag()));
        }
        return list;
    }

    /** {@code SimpleContainer.fromTag(list)}: stacks in either form; 1.21.1's own method read a 1.20.1 world's as one item each, without their data. */
    public static void containerFromTag(net.minecraft.world.SimpleContainer container, net.minecraft.nbt.ListTag tag) {
        if (OWN_TAGS.get(container.getClass()).from()) {
            container.fromTag(tag, MigrateContext.provider());
            return;
        }
        if (container instanceof net.minecraft.world.inventory.PlayerEnderChestContainer) { // by slot, unlike the other containers
            java.util.Map<Integer, Integer> large = new java.util.HashMap<>();
            container.fromTag(todaysForm(tag, large), MigrateContext.provider());
            large.forEach((slot, count) -> { if (slot < container.getContainerSize()) container.getItem(slot).setCount(count); });
            return;
        }
        container.clearContent();
        for (int i = 0; i < tag.size(); i++) {
            ItemStack stack = ItemStackNbt.of(tag.getCompound(i));
            if (!stack.isEmpty()) container.addItem(stack);
        }
    }

    /** The entries from {@code first} on that have today's keys only get 1.20.1's {@code Count} and {@code tag} beside them. */
    private static net.minecraft.nbt.ListTag withOldKeys(net.minecraft.nbt.ListTag list, int first) {
        for (int i = first; i < list.size(); i++) {
            if (!(list.get(i) instanceof net.minecraft.nbt.CompoundTag entry) || entry.contains("Count")) continue;
            ItemStack stack = ItemStackNbt.of(entry);
            if (!stack.isEmpty()) ItemStackNbt.save(stack, entry);
        }
        return list;
    }

    /** The entries ({@code Slot} and a stack in either form) as 1.21.1 reads them. Its codec takes no count above 99: those go to {@code large} by slot. */
    private static net.minecraft.nbt.ListTag todaysForm(net.minecraft.nbt.ListTag list, java.util.Map<Integer, Integer> large) {
        net.minecraft.nbt.ListTag out = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < list.size(); i++) {
            net.minecraft.nbt.CompoundTag entry = list.getCompound(i).copy();
            ItemStack stack = ItemStackNbt.of(entry);
            if (stack.isEmpty()) continue; // both methods empty every slot first
            if (stack.getCount() > 99) {
                large.put(entry.getByte("Slot") & 255, stack.getCount());
                stack = stack.copyWithCount(99);
            }
            entry.remove("components"); // the codec leaves the key out for a plain stack
            out.add(stack.save(MigrateContext.provider(), entry));
        }
        return out;
    }

    /** {@code Inventory.save(list)}: with 1.20.1's keys beside today's. */
    public static net.minecraft.nbt.ListTag inventorySave(net.minecraft.world.entity.player.Inventory inventory, net.minecraft.nbt.ListTag list) {
        int before = list.size();
        net.minecraft.nbt.ListTag saved = inventory.save(list);
        return withOldKeys(saved, saved == list ? before : 0);
    }

    /** {@code Inventory.load(list)}: stacks in either form (a 1.20.1 world's were read as one item each, without their data). */
    public static void inventoryLoad(net.minecraft.world.entity.player.Inventory inventory, net.minecraft.nbt.ListTag list) {
        java.util.Map<Integer, Integer> large = new java.util.HashMap<>();
        inventory.load(todaysForm(list, large));
        large.forEach((slot, count) -> {
            if (slot < inventory.items.size()) inventory.items.get(slot).setCount(count);
            else if (slot >= 100 && slot < 100 + inventory.armor.size()) inventory.armor.get(slot - 100).setCount(count);
            else if (slot >= 150 && slot < 150 + inventory.offhand.size()) inventory.offhand.get(slot - 150).setCount(count);
        });
    }

    /** The state 1.21.1's {@code CropBlock.getGrowthSpeed} reads where 1.20.1 took the block. */
    public static net.minecraft.world.level.block.state.BlockState defaultState(net.minecraft.world.level.block.Block block) {
        return block.defaultBlockState();
    }

    /** {@code EnchantmentHelper.getRandomItemWith(enchantment, entity)}: a random equipped stack that carries the enchantment, with its slot (null when none does). */
    public static java.util.Map.Entry<net.minecraft.world.entity.EquipmentSlot, ItemStack> randomItemWith(LegacyEnchantment enchantment,
            net.minecraft.world.entity.LivingEntity entity) {
        return randomItemWith(enchantment, entity, stack -> true);
    }

    public static java.util.Map.Entry<net.minecraft.world.entity.EquipmentSlot, ItemStack> randomItemWith(LegacyEnchantment enchantment,
            net.minecraft.world.entity.LivingEntity entity, java.util.function.Predicate<ItemStack> filter) {
        var hooked = org.kylebeep.legacyconnector.v1_20_1.EnchantmentQueries1201.randomItem(enchantment, entity, filter);
        if (hooked != null) return hooked.orElse(null);
        List<java.util.Map.Entry<net.minecraft.world.entity.EquipmentSlot, ItemStack>> found = new java.util.ArrayList<>();
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty() && HolderCompat.stackEnchantmentLevel(stack, enchantment) > 0 && filter.test(stack)) found.add(java.util.Map.entry(slot, stack));
        }
        return found.isEmpty() ? null : found.get(entity.getRandom().nextInt(found.size()));
    }

    /**
     * {@code BaseContainerBlockEntity.setCustomName(Component)}: the name is only readable in 1.21.1 ({@code getCustomName}); it is written to the (private)
     * field. Applying only a {@code custom_name} component also applied the absent lock and container components: the lock was reset and every item of the
     * container was cleared. Without the field, {@link #setCustomNameViaComponents} renames through the container's whole component state.
     */
    public static void setCustomName(net.minecraft.world.level.block.entity.BaseContainerBlockEntity container, net.minecraft.network.chat.Component name) {
        if (CONTAINER_NAME != null) {
            try {
                CONTAINER_NAME.set(container, name);
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                // falls through
            }
        }
        setCustomNameViaComponents(container, name);
    }

    /**
     * The rename without the field: every component the block entity has now ({@code collectComponents}: its name, lock, contents and the components it
     * keeps) goes back in with the new name, as the patch, so the lock, the items and the kept components stay as they were.
     */
    static void setCustomNameViaComponents(net.minecraft.world.level.block.entity.BaseContainerBlockEntity container, net.minecraft.network.chat.Component name) {
        var all = new net.minecraft.core.component.PatchedDataComponentMap(net.minecraft.core.component.DataComponentMap.EMPTY);
        all.setAll(container.collectComponents());
        all.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
        container.applyComponents(net.minecraft.core.component.DataComponentMap.EMPTY, all.asPatch());
    }

    /**
     * The 1.19.2 {@code setCustomName(Component)} of a mod container that answers its own interface with it (a name-setter API of the mod implemented by
     * Minecraft's method in 1.19.2): mc-defaults.tsv adds it to concrete subclasses that do not declare it.
     */
    public static void containerSetCustomName(Object container, net.minecraft.network.chat.Component name) {
        setCustomName((net.minecraft.world.level.block.entity.BaseContainerBlockEntity) container, name);
    }

    private static final java.lang.reflect.Field CONTAINER_NAME = containerNameField();

    private static java.lang.reflect.Field containerNameField() {
        try {
            java.lang.reflect.Field f = net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class.getDeclaredField("name");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code AreaEffectCloud.setPotion(Potion)}: the cloud holds potion contents now. */
    public static void cloudSetPotion(net.minecraft.world.entity.AreaEffectCloud cloud, net.minecraft.world.item.alchemy.Potion potion) {
        var had = cloudContents(cloud); // 1.20.1 set its potion field alone: the effects and a fixed colour stay
        cloud.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(
                java.util.Optional.of(net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder(potion)), had.customColor(), had.customEffects()));
    }

    private static final java.lang.reflect.Field CLOUD_POTION = cloudPotionField();

    private static java.lang.reflect.Field cloudPotionField() {
        try {
            java.lang.reflect.Field f = net.minecraft.world.entity.AreaEffectCloud.class.getDeclaredField("potionContents");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The potion contents of a cloud (private field in 1.21.1); the empty contents when unreadable. */
    public static net.minecraft.world.item.alchemy.PotionContents cloudContents(net.minecraft.world.entity.AreaEffectCloud cloud) {
        try {
            if (CLOUD_POTION != null && CLOUD_POTION.get(cloud) instanceof net.minecraft.world.item.alchemy.PotionContents contents) return contents;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // falls through
        }
        return net.minecraft.world.item.alchemy.PotionContents.EMPTY;
    }

    /** {@code AreaEffectCloud.getPotion()}: read from the (private) potion contents of the cloud; the empty potion when there is none. */
    public static net.minecraft.world.item.alchemy.Potion cloudGetPotion(net.minecraft.world.entity.AreaEffectCloud cloud) {
        try {
            if (CLOUD_POTION != null && CLOUD_POTION.get(cloud) instanceof net.minecraft.world.item.alchemy.PotionContents contents && contents.potion().isPresent()) {
                return contents.potion().get().value();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // falls through to the empty potion
        }
        return RoundCompat.defaultEntry(net.minecraft.core.registries.BuiltInRegistries.POTION);
    }
}
