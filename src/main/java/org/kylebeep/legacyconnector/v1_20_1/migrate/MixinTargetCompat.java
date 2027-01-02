package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;

/**
 * Helpers of {@code mixin-targets.tsv}: the old arguments a 1.20.1 mixin handler expects, rebuilt from what the 1.21.1 target method passes
 * (see {@code TargetRemap} in the loader), and the Forge particle render call.
 */
public final class MixinTargetCompat {
    private MixinTargetCompat() {}

    /** The {@code PoseStack} parameter 1.21.1 dropped from {@code LevelRenderer.renderLevel} and {@code ParticleEngine.render}: an empty stack (the camera matrices are passed separately now). */
    public static PoseStack freshPoseStack() {
        return new PoseStack();
    }

    /** {@code renderLevel}'s {@code float partialTick}: the delta tracker's. */
    public static float partialTick(DeltaTracker tracker) {
        return tracker.getGameTimeDeltaPartialTick(false);
    }

    /** The old {@code float} colour channels of a packed ARGB {@code int} (1.21.1 passes one packed colour where 1.20.1 took four floats). */
    public static float colorRed(int argb) {
        return (argb >> 16 & 255) / 255.0F;
    }

    public static float colorGreen(int argb) {
        return (argb >> 8 & 255) / 255.0F;
    }

    public static float colorBlue(int argb) {
        return (argb & 255) / 255.0F;
    }

    public static float colorAlpha(int argb) {
        return (argb >>> 24) / 255.0F;
    }

    /** {@code renderHeart}'s {@code yOffset}, the texture row: 1.20.1 drew hardcore hearts 5 rows of 9 pixels below the others. */
    public static int heartRow(boolean hardcore) {
        return hardcore ? 45 : 0;
    }

    /** {@code setTame}'s argument, read back from the animal once it is set. */
    public static boolean isTame(Object animal) {
        return animal instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame();
    }

    /** The packed colour with a channel a mixin replaced ({@code rewrap} rows); unchanged while the channel's float is the one it was read as. */
    public static int withRed(int argb, float red) {
        return red == colorRed(argb) ? argb : argb & 0xFF00FFFF | channel(red) << 16;
    }

    public static int withGreen(int argb, float green) {
        return green == colorGreen(argb) ? argb : argb & 0xFFFF00FF | channel(green) << 8;
    }

    public static int withBlue(int argb, float blue) {
        return blue == colorBlue(argb) ? argb : argb & 0xFFFFFF00 | channel(blue);
    }

    public static int withAlpha(int argb, float alpha) {
        return alpha == colorAlpha(argb) ? argb : argb & 0x00FFFFFF | channel(alpha) << 24;
    }

    /** A float channel as the packed colour holds it (1.21.1's {@code FastColor.as8BitChannel}). */
    private static int channel(float value) {
        return net.minecraft.util.Mth.clamp(net.minecraft.util.FastColor.as8BitChannel(value), 0, 255);
    }

    /**
     * 1.16-1.20 {@code GrindstoneMenu.removeNonCurses(stack, damage, count)} set the damage and count it was given on its copy; 1.21.1's
     * {@code removeNonCursesFrom(stack)} gets a copy that already holds them. The damage and count read from it, and a replaced value put back
     * ({@code rewrap}; 1.16 removed the damage when it was not above 0).
     */
    public static int stackDamage(net.minecraft.world.item.ItemStack stack) {
        return stack.getDamageValue();
    }

    public static int stackCount(net.minecraft.world.item.ItemStack stack) {
        return stack.getCount();
    }

    public static net.minecraft.world.item.ItemStack withStackDamage(net.minecraft.world.item.ItemStack stack, int damage) {
        if (damage != stack.getDamageValue()) stack.setDamageValue(Math.max(damage, 0));
        return stack;
    }

    public static net.minecraft.world.item.ItemStack withStackCount(net.minecraft.world.item.ItemStack stack, int count) {
        if (count != stack.getCount()) stack.setCount(count);
        return stack;
    }

    /** The {@code DataFixer} parameter 1.21.1 dropped ({@code PrimaryLevelData.parse}): the game's data fixer, which 1.20.1 passed there. */
    public static com.mojang.datafixers.DataFixer dataFixer() {
        return net.minecraft.util.datafix.DataFixers.getDataFixer();
    }

    /** The {@code LevelVersion} parameter 1.21.1 dropped from {@code PrimaryLevelData.parse}: read from the level data, as 1.20.1's caller did. */
    public static net.minecraft.world.level.storage.LevelVersion levelVersion(com.mojang.serialization.Dynamic<?> levelData) {
        return net.minecraft.world.level.storage.LevelVersion.parse(levelData);
    }

    /** An {@code int} parameter 1.21.1 dropped (a tick count such as {@code ChatComponent.addMessage}'s): zero. */
    public static int zeroInt() {
        return 0;
    }

    /**
     * Forge 1.19.2's last {@code ModelBlockRenderer.tesselateBlock} argument {@code queryModelSpecificData}: the chunk compiler passed true, and the
     * 1.21.1 renderer always asks the model for its data, so a hook's copy of the old argument reads true.
     */
    public static boolean queryModelSpecificData() {
        return true;
    }

    /**
     * The {@code CompoundTag} parameter 1.21.1 removed from {@code Mob.finalizeSpawn} (spawn-time entity data), and Forge 1.20.1's capability data of
     * {@code new ItemStack(item, count, capNbt)}: none.
     */
    public static net.minecraft.nbt.CompoundTag nullTag() {
        return null;
    }

    /** {@code appendHoverText(ItemStack, Level, ...)} became {@code (ItemStack, Item.TooltipContext, ...)}: the context's level (null on the main menu, like before). */
    // 1.20.1's Pack(id, required, resources, title, info, compatibility, position, fixedPosition, source) is 1.21.1's
    // Pack(location, resources, metadata, selectionConfig): the old arguments, read from the new ones

    public static String packId(net.minecraft.server.packs.PackLocationInfo location) {
        return location.id();
    }

    public static net.minecraft.network.chat.Component packTitle(net.minecraft.server.packs.PackLocationInfo location) {
        return location.title();
    }

    public static net.minecraft.server.packs.repository.PackSource packSource(net.minecraft.server.packs.PackLocationInfo location) {
        return location.source();
    }

    public static boolean packRequired(net.minecraft.server.packs.PackSelectionConfig config) {
        return config.required();
    }

    public static net.minecraft.server.packs.repository.Pack.Position packPosition(net.minecraft.server.packs.PackSelectionConfig config) {
        return config.defaultPosition();
    }

    public static boolean packFixedPosition(net.minecraft.server.packs.PackSelectionConfig config) {
        return config.fixedPosition();
    }

    public static net.minecraft.server.packs.repository.PackCompatibility packCompatibility(net.minecraft.server.packs.repository.Pack.Metadata metadata) {
        return metadata.compatibility();
    }

    /** Forge 1.19.2's pack supplier ({@code Supplier<PackResources>}): 1.21.1's opened at the pack's location. */
    public static java.util.function.Supplier<net.minecraft.server.packs.PackResources> packResourcesSupplier(
            net.minecraft.server.packs.repository.Pack.ResourcesSupplier resources, net.minecraft.server.packs.PackLocationInfo location) {
        return () -> resources.openPrimary(location);
    }

    public static net.minecraft.network.chat.Component packDescription(net.minecraft.server.packs.repository.Pack.Metadata metadata) {
        return metadata.description();
    }

    public static boolean packHidden(net.minecraft.server.packs.repository.Pack.Metadata metadata) {
        return metadata.isHidden();
    }

    /** The 1.20.1 one-method supplier ({@code open(id)}) over 1.21.1's, which opens a pack by its location. */
    public static LegacyResourcesSupplier legacyPackSupplier(net.minecraft.server.packs.repository.Pack.ResourcesSupplier resources,
            net.minecraft.server.packs.PackLocationInfo location) {
        return id -> resources.openPrimary(id.equals(location.id()) ? location
                : new net.minecraft.server.packs.PackLocationInfo(id, location.title(), location.source(), location.knownPackInfo()));
    }

    /** 1.20.1's {@code FilePackResources.file}: the zip file of the pack (1.21.1 keeps it in the pack's shared zip access). */
    public static java.io.File filePackFile(net.minecraft.server.packs.FilePackResources pack) {
        var access = ((org.kylebeep.legacyconnector.mixin.FilePackResourcesAccess) pack).legacyconnector$zipFileAccess();
        return ((org.kylebeep.legacyconnector.mixin.SharedZipFileAccessAccess) access).legacyconnector$file();
    }

    /** A write of 1.20.1's {@code FilePackResources.file} (a final field there): nothing to change, the pack keeps its zip. */
    public static void filePackFileSet(net.minecraft.server.packs.FilePackResources pack, java.io.File file) {
    }

    /** The unused third argument of 1.20.1's {@code ResourceLocation(namespace, path, dummy)}. */
    public static ResourceLocationDummy noDummy() {
        return null;
    }

    /** 1.19.2's {@code BlockModel.getMaterials(getter, missingTextures)} collected missing textures into the set; 1.21.1's resolveParents reports none. */
    public static java.util.Set<?> noMissingMaterials() {
        return new java.util.HashSet<>();
    }

    /**
     * {@code Operation} of 1.20.1's {@code model.renderToBuffer(pose, buffer, light, overlay, red, green, blue, alpha)} over the wrapped call with one packed
     * colour; {@code argb}: the colour the game draws with, kept for every channel the handler passes back unchanged.
     */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> modelDraw(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, int argb) {
        return args -> original.call(args[0], args[1], args[2], args[3], args[4],
                withAlpha(withBlue(withGreen(withRed(argb, (Float) args[5]), (Float) args[6]), (Float) args[7]), (Float) args[8]));
    }

    /** {@code Operation} of 1.19.4's {@code input.tick(slow)} over the wrapped {@code tick(slow, sneakingSpeed)}. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> inputTick(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, float sneakingSpeed) {
        return args -> original.call(args[0], args[1], sneakingSpeed);
    }

    /** The stack a 1.20.1 {@code addEatEffect(stack, level, entity)} hook got: what the entity is eating (1.21.1 hands over its food values alone). */
    public static net.minecraft.world.item.ItemStack eatenStack(Object entity) {
        return entity instanceof net.minecraft.world.entity.LivingEntity e ? e.getUseItem() : net.minecraft.world.item.ItemStack.EMPTY;
    }

    public static net.minecraft.world.level.Level levelOf(Object entity) {
        return ((net.minecraft.world.entity.Entity) entity).level();
    }

    public static net.minecraft.world.entity.LivingEntity living(Object entity) {
        return (net.minecraft.world.entity.LivingEntity) entity;
    }

    /** The empty bottle 1.20.1's {@code PotionUtils.setPotion(stack, potion)} filled where 1.21.1 calls {@code PotionContents.createItemStack(item, potion)}. */
    public static net.minecraft.world.item.ItemStack stackOf(net.minecraft.world.item.Item item) {
        return new net.minecraft.world.item.ItemStack(item);
    }

    public static net.minecraft.world.item.alchemy.Potion potionOf(net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion) {
        return potion.value();
    }

    /** {@code Operation} of 1.20.1's {@code setPotion(stack, potion)}: fills the stack the handler passes, as the old call did (the new one makes its own). */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.world.item.ItemStack> setPotion(com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.world.item.ItemStack> original) {
        return args -> {
            net.minecraft.world.item.ItemStack stack = (net.minecraft.world.item.ItemStack) args[0];
            net.minecraft.world.item.ItemStack made = original.call(stack.getItem(), net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder((net.minecraft.world.item.alchemy.Potion) args[1]));
            stack.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, made.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS));
            return stack;
        };
    }

    /** The loot a 1.18.2 {@code modifyLoot} hook took as a plain list: the same list, so what the hook adds or removes counts. */
    public static java.util.List<?> lootList(it.unimi.dsi.fastutil.objects.ObjectArrayList<?> loot) {
        return loot;
    }

    /** The loot a hook answered instead, as the {@code ObjectArrayList} 1.21.1 answers. */
    public static Object lootAnswer(Object answer, Object original) {
        if (answer == null || answer instanceof it.unimi.dsi.fastutil.objects.ObjectArrayList<?>) return answer;
        return new it.unimi.dsi.fastutil.objects.ObjectArrayList<>((java.util.List<?>) answer);
    }

    /** The int map id 1.20.1 passed (1.21.1: a {@code MapId}). */
    public static int mapIdInt(net.minecraft.world.level.saveddata.maps.MapId id) {
        return id.id();
    }

    /** {@code Operation} of 1.20.1's {@code mapRenderer.update(int id, data)} over the wrapped {@code update(MapId, data)}. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> mapUpdate(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        return args -> original.call(args[0], new net.minecraft.world.level.saveddata.maps.MapId((Integer) args[1]), args[2]);
    }

    /** The potion 1.20.1's {@code potion.getName(prefix)} was called on, from 1.21.1's {@code Potion.getName(potion, prefix)}: none was 1.20.1's empty potion, which the layer reads as water. */
    public static net.minecraft.world.item.alchemy.Potion potionOf(java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion>> potion) {
        return potion.map(net.minecraft.core.Holder::value).orElseGet(() -> net.minecraft.world.item.alchemy.Potions.WATER.value());
    }

    /**
     * {@code Operation} of 1.20.1's {@code potion.getName(prefix)} over the wrapped {@code Potion.getName(potion, prefix)}: the potion the call had when the
     * handler passes it back (no potion stays none), else that potion's holder.
     */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<String> potionName(com.llamalad7.mixinextras.injector.wrapoperation.Operation<String> original,
            java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion>> was) {
        return args -> {
            Object potion = args[0];
            java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion>> holder = potion == potionOf(was) ? was
                    : java.util.Optional.of(net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder((net.minecraft.world.item.alchemy.Potion) potion));
            return original.call(holder, args[1]);
        };
    }

    /** The 1.20.1 mob type of an attacked entity (EnchantmentHelper.getDamageBonus took it; modifyDamage takes the entity): undefined for one that is not living. */
    public static LegacyMobType mobTypeOf(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.LivingEntity living ? MiscCompat.getMobType(living) : LegacyMobType.UNDEFINED;
    }

    public static net.minecraft.world.level.Level levelOf(net.minecraft.world.item.Item.TooltipContext context) {
        return context.level();
    }

    /**
     * {@code Block.appendHoverText(ItemStack, BlockGetter, ...)} became {@code (ItemStack, Item.TooltipContext, ...)}: the context's level as the old
     * {@code BlockGetter} parameter (a wrapper handler calls the helper with the old parameter's exact type as its return type).
     */
    public static net.minecraft.world.level.BlockGetter blockGetterOf(net.minecraft.world.item.Item.TooltipContext context) {
        return context.level();
    }

    /**
     * Forge 1.20.1's {@code Entity.updateFluidHeightAndDoFluidPushing(Predicate<FluidState>)} (which fluids to update) became NeoForge's no-argument method,
     * which updates every fluid type: a predicate that accepts every fluid.
     */
    public static java.util.function.Predicate<?> anyFluid() {
        return fluid -> true;
    }

    /** A {@code boolean} parameter 1.21.1 dropped: false. */
    public static boolean noFlag() {
        return false;
    }

    /**
     * 1.20.1's fishing speed bonus ({@code EnchantmentHelper.getFishingSpeedBonus(stack)}, the Lure level: the hook waits 5 seconds less per level) from
     * 1.21.1's fishing time reduction in seconds ({@code getFishingTimeReduction}, Lure: 5 per level).
     */
    public static int fishingSpeedLevel(float seconds) {
        return (int) (seconds / 5.0F);
    }

    /** The seconds after a handler answered {@code level} for {@link #fishingSpeedLevel} of {@code seconds}: each level it added is 5 seconds more. */
    public static float fishingSpeedSeconds(int level, float seconds) {
        return seconds + (level - fishingSpeedLevel(seconds)) * 5.0F;
    }

    /** The attacker of 1.20.1's {@code EnchantmentHelper.getSweepingDamageRatio(entity)}: the player whose attribute 1.21.1's {@code Player.attack} reads. */
    public static net.minecraft.world.entity.LivingEntity sweeper(net.minecraft.world.entity.player.Player player) {
        return player;
    }

    /** {@code Operation} of 1.20.1's {@code getSweepingDamageRatio(entity)} (a {@code float}) over the wrapped attribute read (a {@code double}). */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> sweepRatio(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Double> original,
            net.minecraft.world.entity.player.Player player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
        return args -> sweepShare(original.call(player, attribute));
    }

    /** {@code Operation} of 1.19.2's static {@code DamageSource.playerAttack(player)} (one operand) over the wrapped call on the level's sources. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.world.damagesource.DamageSource> onSources(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.world.damagesource.DamageSource> original, net.minecraft.world.damagesource.DamageSources sources) {
        return args -> original.call(sources, args[0]);
    }

    /** A redirected sweep share as the attribute's value. */
    public static double sweepValue(float share) {
        return share;
    }

    /** The attribute's value as the sweep share 1.20.1 answered. */
    public static float sweepShare(double value) {
        return (float) value;
    }

    /** The attribute's value after a handler answered {@code share} for it: untouched when the handler changed nothing. */
    public static double sweepAnswer(float share, double value) {
        return share == (float) value ? value : share;
    }

    /**
     * A {@code boolean} parameter 1.21.1 dropped because its method now always does that part: true ({@code Block.dropResources(..., boolean dropXp)}; the
     * six-argument 1.21.1 method always spawns the experience).
     */
    public static boolean trueFlag() {
        return true;
    }

    /**
     * The hand of 1.20.1's {@code BlockBehaviour.use(..., InteractionHand, ...)}: 1.21.1 calls {@code useWithoutItem} only for the main hand (after
     * {@code useItemOn} passed to the default interaction, {@code ServerPlayerGameMode.useItemOn}, {@code MultiPlayerGameMode.performUseItemOn}).
     */
    public static net.minecraft.world.InteractionHand mainHand() {
        return net.minecraft.world.InteractionHand.MAIN_HAND;
    }

    /** An icon stream 1.20.1's {@code Window.setIcon(InputStream, InputStream)} got; 1.21.1 reads the icons from a pack itself: none. */
    public static java.io.InputStream noStream() {
        return null;
    }

    /** A 1.21.1 {@code useItemOn} result as 1.20.1's {@code use} answered it ({@code ItemInteractionResult.result()}). */
    public static Object oldInteractionResult(Object result) {
        return result instanceof net.minecraft.world.ItemInteractionResult r ? r.result() : result;
    }

    /**
     * The {@code ItemInteractionResult} of a 1.20.1 {@code use} result a handler set; an unchanged result keeps 1.21.1's own (PASS_TO_DEFAULT stays). A PASS
     * the handler set means the block did nothing with the click: the default block interaction is skipped too, the item is used next, as 1.20.1 did after a PASS.
     */
    public static Object itemInteractionResult(Object result, Object original) {
        if (original instanceof net.minecraft.world.ItemInteractionResult o && o.result() == result) return original;
        if (!(result instanceof net.minecraft.world.InteractionResult r)) return original;
        return switch (r) {
            case SUCCESS, SUCCESS_NO_ITEM_USED -> net.minecraft.world.ItemInteractionResult.SUCCESS;
            case CONSUME -> net.minecraft.world.ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> net.minecraft.world.ItemInteractionResult.CONSUME_PARTIAL;
            case PASS -> net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            case FAIL -> net.minecraft.world.ItemInteractionResult.FAIL;
        };
    }

    /** Forge's {@code changeDimension(ServerLevel, ITeleporter)}: 1.21.1's {@code DimensionTransition} holds what the teleporter decided; no teleporter object. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter noTeleporter() {
        return null;
    }

    /** Forge's trade loading got the server start event; NeoForge's {@code postVillagerEvents} gets the registries: no event object exists there. */
    public static net.neoforged.neoforge.event.server.ServerAboutToStartEvent noServerAboutToStart() {
        return null;
    }

    /** 1.20.1 {@code IOWorker}'s name argument: the storage type of 1.21.1's {@code RegionStorageInfo} ({@code chunk}, {@code poi}, {@code entities}). */
    public static String storageName(net.minecraft.world.level.chunk.storage.RegionStorageInfo info) {
        return info == null ? null : info.type();
    }

    /** The colour of a 1.21.1 {@code TextColor.parseColor} result, as 1.20.1 answered it: the colour, or null when the text was not one. */
    public static Object colorOfResult(Object result) {
        return result instanceof com.mojang.serialization.DataResult<?> r ? r.result().orElse(null) : null;
    }

    /** The {@code DataResult} of a colour a 1.20.1 {@code parseColor} handler answered: the colour as a success, null as an error; unchanged keeps 1.21.1's own. */
    public static Object colorResult(Object color, Object original) {
        if (original instanceof com.mojang.serialization.DataResult<?> o && o.result().orElse(null) == color) return original;
        if (color instanceof net.minecraft.network.chat.TextColor c) return com.mojang.serialization.DataResult.success(c, com.mojang.serialization.Lifecycle.stable());
        return original instanceof com.mojang.serialization.DataResult<?> o && o.isError() ? original
                : com.mojang.serialization.DataResult.error(() -> "Invalid color");
    }

    /**
     * 1.20.1's {@code RenderType.end(BufferBuilder, int, int, int)} drew the builder's contents; 1.21.1's {@code draw(MeshData)} gets the finished mesh,
     * and no builder exists at that point: none (typed as the translated 1.20.1 class, {@link CompatBufferBuilder}, the handler's parameter).
     */
    public static CompatBufferBuilder noBuffer() {
        return null;
    }

    /** 1.20.1's {@code onDisconnect(Component reason)}: the reason of 1.21.1's {@code DisconnectionDetails}. */
    public static net.minecraft.network.chat.Component disconnectReason(net.minecraft.network.DisconnectionDetails details) {
        return details.reason();
    }

    /** 1.20.1's {@code ThrownPotion.applySplash(List<MobEffectInstance>, Entity)}: the effects 1.21.1 passes as an {@code Iterable}, as a list. */
    public static java.util.List<net.minecraft.world.effect.MobEffectInstance> effectList(Iterable<net.minecraft.world.effect.MobEffectInstance> effects) {
        if (effects instanceof java.util.List<net.minecraft.world.effect.MobEffectInstance> list) return list;
        java.util.List<net.minecraft.world.effect.MobEffectInstance> list = new java.util.ArrayList<>();
        effects.forEach(list::add);
        return list;
    }

    /** 1.18.2's {@code ServerLevel} constructor took the dimension type's holder; 1.21.1 takes the level stem holding it. */
    public static net.minecraft.core.Holder<net.minecraft.world.level.dimension.DimensionType> stemTypeHolder(net.minecraft.world.level.dimension.LevelStem stem) {
        return stem == null ? null : stem.type();
    }

    /**
     * 1.18.2's {@code SurfaceSystem} constructor took the noise registry, the world seed and the random algorithm; 1.21.1 takes a {@code RandomState}
     * and its positional random factory. The registry is the server's, the seed the world's (the random state does not keep it; 0 without a server).
     */
    public static net.minecraft.core.Registry<net.minecraft.world.level.levelgen.synth.NormalNoise.NoiseParameters> noiseRegistry(net.minecraft.world.level.levelgen.RandomState randomState) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.NOISE);
    }

    public static long worldSeed(net.minecraft.world.level.levelgen.RandomState randomState) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? 0L : server.getWorldData().worldGenOptions().seed();
    }

    public static net.minecraft.world.level.levelgen.WorldgenRandom.Algorithm randomAlgorithm(net.minecraft.world.level.levelgen.PositionalRandomFactory factory) {
        return factory instanceof net.minecraft.world.level.levelgen.XoroshiroRandomSource.XoroshiroPositionalRandomFactory
                ? net.minecraft.world.level.levelgen.WorldgenRandom.Algorithm.XOROSHIRO : net.minecraft.world.level.levelgen.WorldgenRandom.Algorithm.LEGACY;
    }

    /** 1.20.1 passed a {@code Potion}, 1.21.1 passes its holder ({@code PotionBrewing.Builder.addMix}). */
    public static net.minecraft.world.item.alchemy.Potion potionHolderOf(net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion) {
        return potion == null ? null : potion.value();
    }

    /** 1.16-1.18.1 passed a {@code Biome}, 1.18.2+ pass its holder ({@code ChunkGenerator.getMobsAt}). */
    public static net.minecraft.world.level.biome.Biome biomeOf(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return biome == null ? null : biome.value();
    }

    /**
     * A boolean whose meaning 1.21.1 inverted (1.16-1.17 {@code ChunkMap.noPlayersCloseForSpawning} is 1.18+ {@code anyPlayerCloseEnoughForSpawning}):
     * the value in the other meaning (null stays null: no value yet at HEAD).
     */
    public static Object notBoolean(Object value) {
        return value instanceof Boolean b ? (Object) !b : value;
    }

    /** {@link #notBoolean(Object)} for a value the handler set (the original value plays no part). */
    public static Object notBoolean(Object value, Object original) {
        return notBoolean(value);
    }

    /** 1.21.1's spawn list ({@code WeightedRandomList}) as the plain list 1.16 {@code getMobsAt} returned (null stays null: no value yet at HEAD). */
    public static Object spawnsAsList(Object spawns) {
        return spawns instanceof net.minecraft.util.random.WeightedRandomList<?> w ? w.unwrap() : spawns;
    }

    /** The handler's plain spawn list back as 1.21.1's weighted list (entries that are not spawner data are left out: the list holds nothing else). */
    public static Object listAsSpawns(Object list, Object original) {
        if (!(list instanceof java.util.List<?> l)) return list;
        java.util.List<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> out = new java.util.ArrayList<>(l.size());
        for (Object o : l) if (o instanceof net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData d) out.add(d);
        return net.minecraft.util.random.WeightedRandomList.create(out);
    }

    /** 1.20.1 passed a {@code MobEffect}, 1.21.1 passes its holder. */
    public static net.minecraft.world.effect.MobEffect effectOf(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        return effect.value();
    }

    /**
     * A target that returned a value in 1.20.1 and returns void now: the old handler takes a {@code CallbackInfoReturnable}, made from the new target's
     * {@code CallbackInfo} (same id and cancellability, no value).
     */
    public static org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> returnableOf(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        return new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<>(ci.getId(), ci.isCancellable(), null);
    }

    /**
     * A returnable for a handler of an old boolean "did it break" result that now runs where the new target breaks the item ({@code breakAt}): the answer
     * starts as {@code true}, since the target is about to break it.
     */
    public static org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> returnableBreaking(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        return new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<>(ci.getId(), ci.isCancellable(), Boolean.TRUE);
    }

    /** After such a handler: an answer of {@code false} ("it did not break") skips the break; {@code true} lets the target go on. */
    public static void propagateBreak(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> cir, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (Boolean.FALSE.equals(cir.getReturnValue()) && ci.isCancellable()) ci.cancel();
    }

    /** The {@code RandomSource} 1.20.1's {@code ItemStack.hurt} was given (the level's; 1.21.1 takes the level). */
    public static net.minecraft.util.RandomSource levelRandom(net.minecraft.server.level.ServerLevel level) {
        return level.getRandom();
    }

    /** The {@code ServerPlayer} (or null) 1.20.1 passed where 1.21.1 passes any living entity. */
    public static net.minecraft.server.level.ServerPlayer serverPlayerOf(net.minecraft.world.entity.LivingEntity entity) {
        return entity instanceof net.minecraft.server.level.ServerPlayer p ? p : null;
    }

    /** The entity id 1.20.1's {@code ClientLevel.addEntity(int, Entity)} was given (1.21.1 reads it from the entity). */
    public static int entityId(net.minecraft.world.entity.Entity entity) {
        return entity.getId();
    }

    /** The chunk generation's level as the old spawn check took it. */
    public static net.minecraft.world.level.LevelAccessor levelOf(net.minecraft.world.level.ServerLevelAccessor level) {
        return level;
    }

    /**
     * The chunk generation's spawn check around a mod's answer for {@code Mob.checkSpawnRules}: NeoForge asks one event here, then the mob's rules and the
     * space it needs. The event's verdict comes first, then the handler's answer in the rules' place, then the space.
     */
    public static boolean chunkSpawnPosition(boolean rules, net.minecraft.world.entity.Mob mob, net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.entity.MobSpawnType type) {
        var event = new net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck(mob, level, type, null);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return switch (event.getResult()) {
            case SUCCEED -> true;
            case FAIL -> false;
            default -> rules && mob.checkSpawnObstruction(level);
        };
    }

    /** The packet consumer 1.20.1's {@code ServerEntity.sendPairingData} was given: 1.21.1 passes NeoForge's acceptor of packets and payloads. */
    public static java.util.function.Consumer<net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener>> packetSink(
            net.neoforged.neoforge.network.bundle.PacketAndPayloadAcceptor<net.minecraft.network.protocol.game.ClientGamePacketListener> acceptor) {
        return acceptor::accept;
    }

    /** After the old handler ran: a cancelled returnable cancels the info (the return value of a void target is dropped). */
    public static void propagate(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> cir, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (cir.isCancelled() && ci.isCancellable()) ci.cancel();
    }

    /** 1.20.1 {@code ReloadableServerResources.loadResources} took the frozen registry access that 1.21.1's layered one composes. */
    public static net.minecraft.core.RegistryAccess.Frozen compositeAccess(net.minecraft.core.LayeredRegistryAccess<?> layered) {
        return layered == null ? null : layered.compositeAccess();
    }

    /** 1.20.1 {@code ReloadableServerResources.updateRegistryTags(RegistryAccess)}: the access 1.21.1's no-argument method updates (the resources' full registries). */
    public static net.minecraft.core.RegistryAccess registryAccessOf(Object resources) {
        return ((net.minecraft.server.ReloadableServerResources) resources).fullRegistries().get();
    }

    /**
     * 1.16 {@code TileEntity.load(BlockState, CompoundTag)} was handed the block state at the block entity's position (the chunk's state when a chunk
     * loads it, the placed state otherwise); 1.17+ block entities hold that state themselves.
     */
    public static net.minecraft.world.level.block.state.BlockState blockStateOf(Object blockEntity) {
        return ((net.minecraft.world.level.block.entity.BlockEntity) blockEntity).getBlockState();
    }

    /** 1.20.1 {@code RegistryDataLoader.loadRegistryContents} was given the registry's key next to the registry. */
    public static net.minecraft.resources.ResourceKey<?> registryKey(net.minecraft.core.WritableRegistry<?> registry) {
        return registry.key();
    }

    /** The id 1.20.1's recipe constructors took; 1.21.1 keeps it beside the recipe. */
    public static net.minecraft.resources.ResourceLocation noRecipeId() {
        return null;
    }

    /** {@code renderLevel}'s {@code long finishNanoTime} (a frame limiter budget): gone in 1.21.1, no deadline. */
    public static long noTime() {
        return 0L;
    }

    /** The buffer source Forge's {@code ParticleEngine.render} took (the level renderer's). */
    public static MultiBufferSource.BufferSource particleBuffers() {
        return Minecraft.getInstance().renderBuffers().bufferSource();
    }

    /**
     * Forge 1.20.1's {@code ParticleEngine.render(PoseStack, BufferSource, LightTexture, Camera, float, Frustum)} drew the particles before the entities (the
     * opaque ones; the vanilla pass followed). 1.21.1's engine splits the passes itself by {@code ParticleRenderType.isTranslucent}: the call draws the
     * opaque types and the types of mods (which the 1.20.1 call drew too and filter themselves, like Photon's layers), vanilla's translucent ones come in the
     * level renderer's own passes.
     */
    public static void particleRenderOpaque(ParticleEngine engine, PoseStack poseStack, MultiBufferSource.BufferSource buffers, LightTexture light, Camera camera,
            float partialTick, Frustum frustum) {
        engine.render(light, camera, partialTick, frustum, type -> !type.isTranslucent() || !type.getClass().getName().startsWith("net.minecraft."));
    }

    /**
     * A mod particle's 1.20.1 {@code shouldCull()} (Forge's frustum switch of {@code ParticleEngine.render}) as the 1.21.1 render box: 1.21.1's engine culls by
     * {@code getRenderBoundingBox} alone, so a particle that opted out of culling gets an unbounded box; one that wants culling keeps its bounding box.
     */
    public static net.minecraft.world.phys.AABB renderBox(boolean shouldCull, Object particle) {
        return shouldCull ? ((net.minecraft.client.particle.Particle) particle).getBoundingBox() : net.minecraft.world.phys.AABB.INFINITE;
    }

    /**
     * Forge 1.20.1 {@code Particle.shouldCull()} of Minecraft's own particle classes ({@code super.shouldCull()} in a mod particle's override, which
     * {@link #renderBox} turns into the render box): Forge's default, true (cull by the bounding box). 1.21.1 has no such method.
     */
    public static boolean particleShouldCull(net.minecraft.client.particle.Particle particle) {
        return true;
    }

    private static final java.nio.ByteBuffer NO_INDICES = java.nio.ByteBuffer.allocateDirect(0).order(java.nio.ByteOrder.nativeOrder());

    /**
     * {@code RenderedBuffer.indexBuffer()}: 1.20.1 answered a slice of the builder's memory, empty when the mesh used the shared sequential index
     * (unsorted quads). 1.21.1's {@code MeshData.indexBuffer()} answers null then; code that copies both buffers gets an empty one, as before.
     */
    public static java.nio.ByteBuffer meshIndexBuffer(com.mojang.blaze3d.vertex.MeshData mesh) {
        java.nio.ByteBuffer b = mesh == null ? null : mesh.indexBuffer();
        if (b == null) return NO_INDICES.duplicate();
        CollectedBuffer.lend(mesh);
        return b;
    }

    /** {@code RenderedBuffer.vertexBuffer()} called by a mod: the slice may outlive the mesh and its builder, so their memory stays (see {@link CollectedBuffer}).
     * No bytes for the empty mesh (see {@link #meshIsEmpty}). */
    public static java.nio.ByteBuffer meshVertexBuffer(@javax.annotation.Nullable com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh == null) return NO_INDICES.duplicate();
        CollectedBuffer.lend(mesh);
        return mesh.vertexBuffer();
    }

    /**
     * {@code RenderedBuffer.isEmpty()} of 1.20.1 and older: whether the builder got no vertices. 1.21.1's {@code build()} answers null instead of an
     * empty mesh, so a null mesh is empty too.
     */
    public static boolean meshIsEmpty(@javax.annotation.Nullable com.mojang.blaze3d.vertex.MeshData mesh) {
        return mesh == null || mesh.drawState().vertexCount() == 0;
    }

    /** {@code RenderedBuffer.drawState()}: no vertices for the empty mesh, in the format its builder was started with. */
    public static com.mojang.blaze3d.vertex.MeshData.DrawState meshDrawState(@javax.annotation.Nullable com.mojang.blaze3d.vertex.MeshData mesh) {
        return mesh != null ? mesh.drawState() : CompatBufferBuilder.emptyDrawState();
    }

    /** {@code RenderedBuffer.release()}: the empty mesh holds nothing. */
    public static void meshClose(@javax.annotation.Nullable com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh != null) mesh.close();
    }

    /** {@code VertexBuffer.upload(RenderedBuffer)}: the empty mesh leaves the buffer with nothing to draw. 1.21.1's {@code upload} reads the null mesh. */
    public static void uploadMesh(com.mojang.blaze3d.vertex.VertexBuffer buffer, @javax.annotation.Nullable com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh != null) buffer.upload(mesh);
        else emptyBuffer(buffer);
    }

    /** What uploading an empty mesh did up to 1.20.1: what the buffer held before is not drawn any more, and drawing a buffer that never held anything works. */
    public static void emptyBuffer(com.mojang.blaze3d.vertex.VertexBuffer buffer) {
        buffer.indexCount = 0;
        if (buffer.mode == null) buffer.mode = com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS;
        if (buffer.indexType == null) buffer.indexType = com.mojang.blaze3d.vertex.VertexFormat.IndexType.SHORT;
    }

    /** Draw states of meshes that got their own index buffer ({@code MeshData.sortQuads}, see {@link #sequentialIndex}); by identity, held weakly. */
    private static final java.util.Set<com.mojang.blaze3d.vertex.MeshData.DrawState> SORTED_DRAW_STATES =
            java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().concurrencyLevel(2).makeMap());

    /** Called when a mesh's quads are sorted, which gives it its own index buffer ({@code MeshData.sortQuads}). */
    public static void markSortedIndices(com.mojang.blaze3d.vertex.MeshData.DrawState state) {
        if (state != null) SORTED_DRAW_STATES.add(state);
    }

    /**
     * 1.20.1 {@code RenderedBuffer.DrawState.sequentialIndex()}: true when the mesh draws with the shared sequential index buffer and carries no
     * indices of its own. 1.21.1's draw state lost the flag; a mesh has its own indices only once its quads were sorted
     * ({@code MeshData.sortQuads}), otherwise {@code indexBuffer()} is null and the draw uses {@code RenderSystem.getSequentialBuffer}, as a sequential
     * 1.20.1 mesh did. Code that builds an element buffer from the mesh's own index data unless the flag is set would otherwise upload an empty buffer
     * and draw the full index count from it.
     */
    public static boolean sequentialIndex(com.mojang.blaze3d.vertex.MeshData.DrawState state) {
        return !SORTED_DRAW_STATES.contains(state);
    }

    /** {@code BufferUploader.drawWithShader(RenderedBuffer)} of a builder that wrote no vertex: 1.21.1's {@code build()} answers null for it, 1.20.1's empty buffer drew nothing. */
    public static void uploadShader(com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh != null) LightmapColorDraws1201.drawWithShader(mesh);
    }

    /** {@code BufferUploader.draw(RenderedBuffer)}, see {@link #uploadShader}. */
    public static void upload(com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.draw(mesh);
    }

    /**
     * 1.20.1 passed an {@code Enchantment}, 1.21.1 passes its holder ({@code ItemStack.enchant}, {@code EnchantRandomlyFunction.enchantItem}). The
     * handler's parameter is the layer's {@link LegacyEnchantment} (the translated 1.20.1 class): the holder's legacy enchantment, a mod's replacement
     * of a vanilla one included, as every other conversion answers it.
     */
    /** X row of {@code Player.attack}: what 1.16's sweep test asked {@code instanceof SwordItem} of, the held stack's item. */
    public static Object itemOf(net.minecraft.world.item.ItemStack stack) {
        return stack.getItem();
    }

    /**
     * X row of {@code Player.attack}: 1.16 swept when the held item was a {@code SwordItem}, 1.21.1 when the stack can perform
     * {@code SWORD_SWEEP}. A mod's redirect of the old test answered for the item; where its answer differs from the old test's, it is the mod's
     * change and stands; where it agrees, the stack's own ability answers (an item that sweeps through NeoForge keeps sweeping).
     */
    public static boolean swordSweep(boolean handler, net.minecraft.world.item.ItemStack stack, net.neoforged.neoforge.common.ItemAbility ability) {
        boolean now = stack.canPerformAction(ability);
        if (ability != net.neoforged.neoforge.common.ItemAbilities.SWORD_SWEEP) return now;
        boolean old = stack.getItem() instanceof net.minecraft.world.item.SwordItem;
        return handler != old ? handler : now;
    }

    /**
     * W row of {@code Player.attack}: 1.16 swept the entities in {@code target.getBoundingBox().inflate(1, 0.25, 1)}; 1.21.1 asks
     * {@code stack.getSweepHitBox(player, target)}, whose default is that box. A mod's redirect answered the box before the inflation.
     */
    public static Object sweepBox(Object box) {
        return box instanceof net.minecraft.world.phys.AABB b ? b.inflate(1.0D, 0.25D, 1.0D) : box;
    }

    /** {@code Y} row of {@code EnchantmentScreen.render}: 1.20.1's {@code Enchantment.byId(clue)}, null when there is none. */
    public static LegacyEnchantment clueEnchantment(java.util.Optional<net.minecraft.core.Holder.Reference<net.minecraft.world.item.enchantment.Enchantment>> clue) {
        return clue.isEmpty() ? null : LegacyEnchantments.legacy(clue.get());
    }

    /** {@code Y} row of {@code EnderEyeItem.use}: the same hit, held as its own type since 1.21. */
    public static net.minecraft.world.phys.HitResult hit(net.minecraft.world.phys.BlockHitResult hit) {
        return hit;
    }

    /** {@code Y} row of the bee's crop goal: up to 1.19.2 a flag said that the crop grows, 1.21.1 holds the grown state (null: it does not). */
    public static boolean grows(net.minecraft.world.level.block.state.BlockState grown) {
        return grown != null;
    }

    /** The age property the goal raises (null when the crop does not grow): the one in which the grown state differs. */
    public static net.minecraft.world.level.block.state.properties.IntegerProperty grownProperty(net.minecraft.world.level.block.state.BlockState crop,
            net.minecraft.world.level.block.state.BlockState grown) {
        if (grown == null || grown.getBlock() != crop.getBlock()) return null;
        for (var p : grown.getProperties()) {
            if (p instanceof net.minecraft.world.level.block.state.properties.IntegerProperty i && !grown.getValue(i).equals(crop.getValue(i))) return i;
        }
        return null;
    }

    /** {@code Y} row of {@code WorldLoader.load}: the access 1.20.1 took from the layered one for the data packs' own registries. */
    public static net.minecraft.core.RegistryAccess.Frozen belowReloadable(net.minecraft.core.LayeredRegistryAccess<net.minecraft.server.RegistryLayer> layers) {
        return layers.getAccessForLoading(net.minecraft.server.RegistryLayer.RELOADABLE);
    }

    /** {@code Y} row of {@code RecipeManager.apply}: the empty map of types 1.20.1 had just made there; the recipes themselves arrive through the map by name. */
    public static java.util.Map<Object, Object> recipesByType(com.google.common.collect.ImmutableMultimap.Builder<?, ?> byType) {
        return new java.util.HashMap<>();
    }

    /** The slots of a smithing recipe as 1.20.1's container (template, base, addition). */
    public static net.minecraft.world.Container smithingContainer(net.minecraft.world.item.crafting.SmithingRecipeInput input) {
        return BridgeHelpers.container(input);
    }

    public static LegacyEnchantment enchantmentOf(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        return LegacyEnchantments.legacy(enchantment);
    }

    /** {@code Operation} of {@code enchantment.canEnchant(stack)} over the wrapped {@code stack.supportsEnchantment(holder)}. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> canEnchant(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original, net.minecraft.world.item.ItemStack stack,
            net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        // another enchantment than the one asked about answers for itself
        return a -> a[0] == null || a[0].equals(enchantmentOf(enchantment)) ? original.call(a[1], enchantment)
                : ((LegacyEnchantment) a[0]).canEnchant((net.minecraft.world.item.ItemStack) a[1]);
    }

    /** {@code Operation} of a call {@code Camera.move(double, double, double)} over the wrapped one, which takes floats and counts sideways to the right. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> moveByFloats(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        return a -> original.call(a[0], ((Number) a[1]).floatValue(), ((Number) a[2]).floatValue(), turned(((Number) a[3]).floatValue()));
    }

    /** 1.20.1 passed a {@code GameEvent}, 1.21.1 passes its holder ({@code ServerLevel.gameEvent}, the vibration users' {@code canReceiveVibration}). */
    public static net.minecraft.world.level.gameevent.GameEvent gameEventOf(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event) {
        return event.value();
    }

    /** 1.20.1 passed a {@code Recipe}, 1.21.1 passes its {@code RecipeHolder} (the recipe book, {@code handlePlaceRecipe}). */
    public static net.minecraft.world.item.crafting.Recipe<?> recipeOf(net.minecraft.world.item.crafting.RecipeHolder<?> holder) {
        return holder.value();
    }

    /**
     * A recipe a {@code @ModifyVariable} put in place of the one {@link #recipeOf} read: its holder, under the id the recipe carries (its own, or the one
     * the layer knows it by, {@link RecipeCompat#getId}), else the id of the recipe it replaces. The same recipe keeps its holder.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.item.crafting.RecipeHolder<?> withRecipe(net.minecraft.world.item.crafting.RecipeHolder<?> holder,
            net.minecraft.world.item.crafting.Recipe<?> recipe) {
        if (holder != null && recipe == holder.value()) return holder;
        if (recipe == null) return null;
        net.minecraft.resources.ResourceLocation id = RecipeCompat.getId(recipe);
        // the placeholder id of a recipe nobody named is no id: the call's own then
        if ((id == null || RecipeCompat.isPlaceholder(id)) && holder != null) id = holder.id();
        return id == null ? holder : new net.minecraft.world.item.crafting.RecipeHolder(id, recipe);
    }

    /** An effect a {@code @ModifyVariable} put in place of the one {@link #effectOf} read: its registry holder (the same effect keeps its holder). */
    public static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> withEffect(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> holder,
            net.minecraft.world.effect.MobEffect effect) {
        if (holder != null && effect == holder.value()) return holder;
        return effect == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect);
    }

    /**
     * An enchantment a {@code @ModifyVariable} put in place of the one {@link #enchantmentOf} read: its live holder (the same enchantment keeps its
     * holder). One with no holder (no world loaded yet) leaves the call's own enchantment, as a mod's enchantment cannot be named before a world.
     */
    public static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> withEnchantment(
            net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder, LegacyEnchantment enchantment) {
        if (enchantment == null) return null;
        if (holder != null && enchantment.equals(LegacyEnchantments.legacy(holder))) return holder;
        net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> h = HolderCompat.holderOrNullOf(enchantment);
        return h == null ? holder : h;
    }

    /**
     * The enchantment map a {@code @ModifyVariable} answered in place of the one {@link #enchantmentMap} read, as the stack's enchantments: the entries
     * the map holds now (the tooltip flag of the call's own enchantments kept). An entry with no holder (no world yet) is left out.
     */
    public static net.minecraft.world.item.enchantment.ItemEnchantments withEnchantmentMap(net.minecraft.world.item.enchantment.ItemEnchantments enchantments,
            java.util.Map<LegacyEnchantment, Integer> map) {
        if (map == null) return enchantments;
        net.minecraft.world.item.enchantment.ItemEnchantments.Mutable out = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                enchantments == null ? net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY : enchantments);
        out.removeIf(h -> true);
        for (var e : map.entrySet()) {
            var h = HolderCompat.holderOrNullOf(e.getKey());
            if (h != null && e.getValue() != null) out.set(h, e.getValue());
        }
        return out.toImmutable();
    }

    /** {@code Entity.changeDimension(ServerLevel)} became {@code changeDimension(DimensionTransition)}: the destination level the old handler was handed. */
    public static net.minecraft.server.level.ServerLevel destinationLevel(net.minecraft.world.level.portal.DimensionTransition transition) {
        org.kylebeep.legacyconnector.core.entity.EndPortalAsks.oldModAsked();
        return transition.newLevel();
    }

    /**
     * A handler of Forge's {@code changeDimension(ServerLevel[, ITeleporter])} that answers another level: Forge searched the entry point after the
     * handler, in the level it answered ({@code Entity.findDimensionEntryPoint} through the vanilla teleporter), while 1.21.1 searched it before, for the
     * level the portal chose. The transition is searched again for the answered level, the way Forge 47 did: the End platform when going to the End, the
     * credits (a player) or the world spawn (anything else) when going from the End to the overworld, otherwise the portal search with the dimension scale,
     * where only the Nether and the levels a Nether portal leads back to have one. Where Forge found no entry point the entity stayed: the transition then
     * keeps it in its own level where it is.
     */
    public static net.minecraft.world.level.portal.DimensionTransition withDestinationLevel(Object self, net.minecraft.world.level.portal.DimensionTransition current,
            net.minecraft.server.level.ServerLevel level) {
        if (level == null || current == null || level == current.newLevel() || !(self instanceof net.minecraft.world.entity.Entity entity)
                || !(entity.level() instanceof net.minecraft.server.level.ServerLevel from)) return current;
        return entryPoint(entity, from, level);
    }

    /** Forge 47's entry point of {@code entity} leaving {@code from} for {@code to}, as a 1.21.1 transition (see {@link #withDestinationLevel}). */
    static net.minecraft.world.level.portal.DimensionTransition entryPoint(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerLevel from,
            net.minecraft.server.level.ServerLevel to) {
        return entryPoint(entity, from, to, true);
    }

    /**
     * The same for a journey through the game's own teleporter ({@code vanilla}) or a mod's: only the game's shows a player who leaves the End the credits,
     * a mod's brings the player to the world spawn. A transition whose level is {@code from} means that there is no entry point and the entity stays.
     */
    static net.minecraft.world.level.portal.DimensionTransition entryPoint(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerLevel from,
            net.minecraft.server.level.ServerLevel to, boolean vanilla) {
        var sound = net.minecraft.world.level.portal.DimensionTransition.PLAY_PORTAL_SOUND;
        boolean player = entity instanceof net.minecraft.server.level.ServerPlayer;
        EntryKind kind = entryKind(from.dimension(), to.dimension(), player);
        switch (kind == EntryKind.CREDITS && !vanilla ? EntryKind.WORLD_SPAWN : kind) {
            case CREDITS -> {
                // Forge's ServerPlayer leaves the End through the win screen (1.21.1's showEndCredits does the same steps): the player is taken out of the
                // level and comes back by respawning, so changeDimension stops at once
                ((net.minecraft.server.level.ServerPlayer) entity).showEndCredits();
                return stay(entity, from);
            }
            case END_PLATFORM -> {
                boolean fromOverworld = from.dimension() == net.minecraft.world.level.Level.OVERWORLD;
                net.minecraft.world.phys.Vec3 at = endArrival(player, fromOverworld);
                net.minecraft.world.level.levelgen.feature.EndPlatformFeature.createEndPlatform(to, endPlatformCenter(at, player), false);
                // a player from the overworld arrives at rest, facing west
                return player && fromOverworld ? new net.minecraft.world.level.portal.DimensionTransition(to, at, net.minecraft.world.phys.Vec3.ZERO, 90f, 0f, sound)
                        : new net.minecraft.world.level.portal.DimensionTransition(to, at, entity.getDeltaMovement(), entity.getYRot(), entity.getXRot(), sound);
            }
            case WORLD_SPAWN -> {
                net.minecraft.core.BlockPos top = to.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to.getSharedSpawnPos());
                return new net.minecraft.world.level.portal.DimensionTransition(to, new net.minecraft.world.phys.Vec3(top.getX() + 0.5, top.getY(), top.getZ() + 0.5),
                        entity.getDeltaMovement(), entity.getYRot(), entity.getXRot(), sound);
            }
            case PORTAL -> {
                net.minecraft.world.level.portal.DimensionTransition portal = portalEntry(entity, from, to);
                return portal != null ? portal : stay(entity, from);
            }
            default -> {
                return stay(entity, from);
            }
        }
    }

    /** Which of Forge 47's entry points an entity leaving {@code from} for {@code to} gets (its {@code findDimensionEntryPoint} and ServerPlayer's changes). */
    enum EntryKind { CREDITS, END_PLATFORM, WORLD_SPAWN, PORTAL, NONE }

    static EntryKind entryKind(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> from, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> to,
            boolean player) {
        if (from == net.minecraft.world.level.Level.END && to == net.minecraft.world.level.Level.OVERWORLD) return player ? EntryKind.CREDITS : EntryKind.WORLD_SPAWN;
        if (to == net.minecraft.world.level.Level.END) return EntryKind.END_PLATFORM;
        // a portal leads only into or out of the Nether
        return from == net.minecraft.world.level.Level.NETHER || to == net.minecraft.world.level.Level.NETHER ? EntryKind.PORTAL : EntryKind.NONE;
    }

    /** Where Forge put an entity arriving in the End: the middle of the spawn block, a player coming from the overworld one block lower. */
    static net.minecraft.world.phys.Vec3 endArrival(boolean player, boolean fromOverworld) {
        net.minecraft.core.BlockPos spawn = net.minecraft.server.level.ServerLevel.END_SPAWN_POINT;
        return new net.minecraft.world.phys.Vec3(spawn.getX() + 0.5, spawn.getY() - (player && fromOverworld ? 1 : 0), spawn.getZ() + 0.5);
    }

    /**
     * The block 1.21.1's {@code createEndPlatform} builds around (obsidian one below it, air up to two above), matching Forge: a player's platform was built
     * under where it arrived, any other entity's under the spawn block's lower neighbour ({@code ServerLevel.makeObsidianPlatform}).
     */
    static net.minecraft.core.BlockPos endPlatformCenter(net.minecraft.world.phys.Vec3 arrival, boolean player) {
        return player ? net.minecraft.core.BlockPos.containing(arrival) : net.minecraft.server.level.ServerLevel.END_SPAWN_POINT.below();
    }

    /** Forge's portal branch: only into or out of the Nether; the exit portal near the scaled position, a player gets a new one where none is found. */
    private static net.minecraft.world.level.portal.DimensionTransition portalEntry(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerLevel from,
            net.minecraft.server.level.ServerLevel to) {
        boolean toNether = to.dimension() == net.minecraft.world.level.Level.NETHER;
        if (from.dimension() != net.minecraft.world.level.Level.NETHER && !toNether) return null;
        net.minecraft.world.level.border.WorldBorder border = to.getWorldBorder();
        double scale = net.minecraft.world.level.dimension.DimensionType.getTeleportationScale(from.dimensionType(), to.dimensionType());
        net.minecraft.core.BlockPos target = border.clampToBounds(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
        // the portal block the entity came through (Forge's portalEntrancePos); an entity sent by code stands where it is
        net.minecraft.core.BlockPos written = Round6Compat.portalEntrancePos(entity);
        net.minecraft.core.BlockPos entrance = written != null ? written : entity.blockPosition();
        net.minecraft.world.level.block.state.BlockState entranceState = from.getBlockState(entrance);
        net.minecraft.BlockUtil.FoundRectangle exit;
        net.minecraft.world.level.portal.DimensionTransition.PostDimensionTransition post;
        java.util.Optional<net.minecraft.core.BlockPos> found = to.getPortalForcer().findClosestPortalPosition(target, toNether, border);
        if (found.isPresent()) {
            net.minecraft.core.BlockPos at = found.get();
            net.minecraft.world.level.block.state.BlockState state = to.getBlockState(at);
            exit = net.minecraft.BlockUtil.getLargestRectangleAround(at, state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS),
                    21, net.minecraft.core.Direction.Axis.Y, 21, p -> to.getBlockState(p) == state);
            // Forge's portal search kept the found portal's chunks loaded for a while (a portal ticket)
            post = net.minecraft.world.level.portal.DimensionTransition.PLAY_PORTAL_SOUND.then(e -> e.placePortalTicket(at));
        } else if (entity instanceof net.minecraft.server.level.ServerPlayer) {
            net.minecraft.core.Direction.Axis axis = entranceState.getOptionalValue(net.minecraft.world.level.block.NetherPortalBlock.AXIS).orElse(net.minecraft.core.Direction.Axis.X);
            java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> made = to.getPortalForcer().createPortal(target, axis);
            if (made.isEmpty()) {
                org.slf4j.LoggerFactory.getLogger(MixinTargetCompat.class).error("Unable to create a portal, likely target out of worldborder");
                return null;
            }
            exit = made.get();
            post = net.minecraft.world.level.portal.DimensionTransition.PLAY_PORTAL_SOUND;
        } else {
            return null;
        }
        // where in the entrance portal the entity stood, to keep that place in the exit portal
        net.minecraft.core.Direction.Axis axis;
        net.minecraft.world.phys.Vec3 relative;
        if (entranceState.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS)) {
            axis = entranceState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS);
            net.minecraft.BlockUtil.FoundRectangle in = net.minecraft.BlockUtil.getLargestRectangleAround(entrance, axis, 21, net.minecraft.core.Direction.Axis.Y, 21,
                    p -> from.getBlockState(p) == entranceState);
            relative = entity.getRelativePortalPosition(axis, in);
        } else {
            axis = net.minecraft.core.Direction.Axis.X;
            relative = new net.minecraft.world.phys.Vec3(0.5, 0, 0);
        }
        return throughPortal(to, exit, axis, relative, entity, post);
    }

    /**
     * The arrival in the exit portal (Forge's {@code PortalShape.createPortalInfo}, the same computation 1.21.1 keeps private in {@code NetherPortalBlock}):
     * the same relative place across and up the exit rectangle, turned by 90 degrees (rotation and motion) when the exit portal lies on the other axis.
     */
    static net.minecraft.world.level.portal.DimensionTransition throughPortal(net.minecraft.server.level.ServerLevel to, net.minecraft.BlockUtil.FoundRectangle exit,
            net.minecraft.core.Direction.Axis entranceAxis, net.minecraft.world.phys.Vec3 relative, net.minecraft.world.entity.Entity entity,
            net.minecraft.world.level.portal.DimensionTransition.PostDimensionTransition post) {
        net.minecraft.core.BlockPos corner = exit.minCorner;
        net.minecraft.core.Direction.Axis exitAxis = to.getBlockState(corner)
                .getOptionalValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS).orElse(net.minecraft.core.Direction.Axis.X);
        net.minecraft.world.entity.EntityDimensions size = entity.getDimensions(entity.getPose());
        boolean same = entranceAxis == exitAxis;
        net.minecraft.world.phys.Vec3 at = portalArrival(exit, exitAxis, relative, size.width(), size.height());
        at = net.minecraft.world.level.portal.PortalShape.findCollisionFreePosition(at, to, entity, size);
        return new net.minecraft.world.level.portal.DimensionTransition(to, at, portalMotion(entity.getDeltaMovement(), same), entity.getYRot() + (same ? 0 : 90),
                entity.getXRot(), post);
    }

    /** The point in the exit rectangle at the entity's relative place across ({@code x}), up ({@code y}) and through ({@code z}) the entrance portal. */
    static net.minecraft.world.phys.Vec3 portalArrival(net.minecraft.BlockUtil.FoundRectangle exit, net.minecraft.core.Direction.Axis exitAxis,
            net.minecraft.world.phys.Vec3 relative, float width, float height) {
        net.minecraft.core.BlockPos corner = exit.minCorner;
        double across = width / 2.0 + (exit.axis1Size - width) * relative.x();
        double up = (exit.axis2Size - height) * relative.y();
        double depth = 0.5 + relative.z();
        boolean alongX = exitAxis == net.minecraft.core.Direction.Axis.X;
        return new net.minecraft.world.phys.Vec3(corner.getX() + (alongX ? across : depth), corner.getY() + up, corner.getZ() + (alongX ? depth : across));
    }

    /** The motion through a portal: turned a quarter (x, z) -> (z, -x) when the exit portal lies on the other axis. */
    static net.minecraft.world.phys.Vec3 portalMotion(net.minecraft.world.phys.Vec3 motion, boolean sameAxis) {
        return sameAxis ? motion : new net.minecraft.world.phys.Vec3(motion.z, motion.y, -motion.x);
    }

    /** No entry point (Forge's changeDimension then returned without moving the entity): the entity stays where it is, in its own level. */
    private static net.minecraft.world.level.portal.DimensionTransition stay(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerLevel level) {
        return new net.minecraft.world.level.portal.DimensionTransition(level, entity.position(), entity.getDeltaMovement(), entity.getYRot(), entity.getXRot(),
                net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
    }

    /** {@code ClientChunkCache.drop(int, int)} became {@code drop(ChunkPos)}. */
    public static int chunkX(net.minecraft.world.level.ChunkPos pos) {
        return pos.x;
    }

    public static int chunkZ(net.minecraft.world.level.ChunkPos pos) {
        return pos.z;
    }

    /**
     * The old {@code Map<Enchantment, Integer>} parameter of {@code EnchantmentHelper.setEnchantments}, rebuilt from 1.21.1's {@code ItemEnchantments}.
     * Each key is the legacy registry's entry for the id (a mod's replacement of a vanilla enchantment, as Forge's registry answered), else the view.
     */
    public static java.util.Map<LegacyEnchantment, Integer> enchantmentMap(net.minecraft.world.item.enchantment.ItemEnchantments enchantments) {
        java.util.Map<LegacyEnchantment, Integer> map = new java.util.LinkedHashMap<>();
        if (enchantments != null) for (var e : enchantments.entrySet()) map.put(LegacyEnchantments.legacy(e.getKey()), e.getIntValue());
        return map;
    }

    /** 1.20.1's {@code Player.disableShield(boolean becauseOfAxe)}: 1.21.1 disables a shield only for an axe hit, so the flag is always true. */
    public static boolean shieldDisabledByAxe() {
        return true;
    }

    /** After an old handler of a value-adapted target ran: a cancelled old returnable hands its converted value to the real one (see {@code TargetRemap.Entry.valueAdapted}). */
    /**
     * 1.16's {@code TagLoader.load(Map)} returned a {@code TagCollection}; its 1.21.1 place {@code build(Map)} returns the tags as a map. A hook of the old
     * method gets no value at HEAD and none it could turn into the map: both directions answer null (the 1.21.1 value stands).
     */
    public static Object noTagCollection(Object built) {
        return null;
    }

    public static Object noBuiltTags(Object collection, Object original) {
        return null;
    }

    /**
     * The entry lists {@code TagLoader.build(Map)} gets, as the hook of 1.16's {@code load(Map)} reads them: each a 1.18.2 {@code Tag.Builder}
     * ({@code TagBuilder1182}, the list kind 1.21.1's loader makes while the hosting is on). A list another mod put in the map is replaced by such a
     * builder with the same entries, in place, so the tags 1.21.1 builds are unchanged. A {@code forge:} name shares its {@code c:} twin's list
     * ({@link ConventionTags1201#shareForgeTwins}), so the hook's edits of {@code forge:x} reach the tag legacy code reads.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.Map legacyTagLists(java.util.Map lists) {
        if (lists == null || !org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182.hosting()) return lists;
        for (Object o : lists.entrySet()) {
            java.util.Map.Entry e = (java.util.Map.Entry) o;
            if (e.getValue() instanceof java.util.List l && !(l instanceof org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182)) {
                org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182 b = new org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182();
                b.addAll(l);
                e.setValue(b);
            }
        }
        // a forge: name and its c: twin are one tag to the hook, as in 1.16 (the layer folded forge: into c: just before)
        ConventionTags1201.shareForgeTwins(lists);
        return lists;
    }

    /** 1.19.2/1.20.1 {@code WorldStem.registryAccess()} (the frozen composite access) from 1.21.1's {@code registries()} (its layers). */
    public static Object frozenOfLayered(Object layered) {
        return layered instanceof net.minecraft.core.LayeredRegistryAccess<?> l ? l.compositeAccess() : null;
    }

    /** A frozen access a handler answered cannot become the layers 1.21.1 answers: the method's own value stays (null keeps it). */
    public static Object layeredOfFrozen(Object frozen, Object original) {
        return null;
    }

    public static void propagateValue(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> old,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> current, Object converted) {
        if (old.isCancelled() && current.isCancellable() && converted != null) current.setReturnValue(converted);
    }

    /**
     * 1.20.1's {@code getPassengersRidingOffset()} / {@code getMountedHeightOffset()} (a {@code double}: the height of the seat above the vehicle's feet) as 1.21.1's
     * {@code getPassengerAttachmentPoint(...)} {@code Vec3}: its height. Null stays null (a {@code @Inject} at HEAD has no value yet).
     */
    public static Object attachmentToHeight(Object attachment) {
        return attachment instanceof net.minecraft.world.phys.Vec3 v ? (Object) v.y : null;
    }

    /** The reverse of {@link #attachmentToHeight}: the handler's height replaces the height of the real attachment point (which keeps its horizontal offset, zero when there is none yet). */
    public static Object heightToAttachment(Object height, Object original) {
        if (!(height instanceof Number n)) return null;
        net.minecraft.world.phys.Vec3 o = original instanceof net.minecraft.world.phys.Vec3 v ? v : net.minecraft.world.phys.Vec3.ZERO;
        return new net.minecraft.world.phys.Vec3(o.x, n.doubleValue(), o.z);
    }

    // 1.20.1's cape/elytra getters (PlayerInfo.getCapeLocation, AbstractClientPlayer.getCloakTextureLocation/getElytraTextureLocation/isCapeLoaded) became one PlayerSkin record (getSkin())

    private static net.minecraft.client.resources.PlayerSkin skin(Object o) {
        return o instanceof net.minecraft.client.resources.PlayerSkin s ? s : null;
    }

    private static Object withTextures(Object original, net.minecraft.resources.ResourceLocation cape, net.minecraft.resources.ResourceLocation elytra, boolean setCape, boolean setElytra) {
        net.minecraft.client.resources.PlayerSkin s = skin(original);
        if (s == null) return null;
        return new net.minecraft.client.resources.PlayerSkin(s.texture(), s.textureUrl(), setCape ? cape : s.capeTexture(), setElytra ? elytra : s.elytraTexture(), s.model(), s.secure());
    }

    /** The value a getter hook leaves ({@code TargetRemap.Entry.getter}): {@code converted} when it answered and that has a place, else the game's. */
    public static Object answered(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<?> old, Object own, Object converted) {
        return old.isCancelled() && converted != null ? converted : own;
    }

    public static Object textureOfSkin(Object skin) {
        return skin(skin) == null ? null : skin(skin).texture();
    }

    public static Object skinWithTexture(Object texture, Object original) {
        net.minecraft.client.resources.PlayerSkin s = skin(original);
        return s == null || !(texture instanceof net.minecraft.resources.ResourceLocation t) ? null
                : new net.minecraft.client.resources.PlayerSkin(t, s.textureUrl(), s.capeTexture(), s.elytraTexture(), s.model(), s.secure());
    }

    /** {@code getModelName()}: "default" or "slim". */
    public static Object modelNameOfSkin(Object skin) {
        return skin(skin) == null ? null : skin(skin).model().id();
    }

    /** Another name than those two (a mod's own player renderer) is the default model: 1.21.1 has no others. */
    public static Object skinWithModelName(Object name, Object original) {
        net.minecraft.client.resources.PlayerSkin s = skin(original);
        return s == null || !(name instanceof String n) ? null : new net.minecraft.client.resources.PlayerSkin(s.texture(), s.textureUrl(), s.capeTexture(),
                s.elytraTexture(), net.minecraft.client.resources.PlayerSkin.Model.byName(n), s.secure());
    }

    public static Object capeOfSkin(Object skin) {
        return skin(skin) == null ? null : skin(skin).capeTexture();
    }

    public static Object skinWithCape(Object cape, Object original) {
        return cape instanceof net.minecraft.resources.ResourceLocation c ? withTextures(original, c, null, true, false) : null;
    }

    public static Object elytraOfSkin(Object skin) {
        return skin(skin) == null ? null : skin(skin).elytraTexture();
    }

    public static Object skinWithElytra(Object elytra, Object original) {
        return elytra instanceof net.minecraft.resources.ResourceLocation c ? withTextures(original, null, c, false, true) : null;
    }

    public static Object capeLoadedOfSkin(Object skin) {
        return skin(skin) == null ? null : (Object) (skin(skin).capeTexture() != null);
    }

    /** {@code isCapeLoaded()} answered false: the skin loses its cape; true leaves it as it is. */
    public static Object skinWithCapeLoaded(Object loaded, Object original) {
        return Boolean.FALSE.equals(loaded) ? withTextures(original, null, null, true, false) : null;
    }

    /** {@code Camera.getMaxZoom(double)} (1.20.1) became {@code getMaxZoom(float)}: the argument as the old double. */
    public static double floatToDouble(float value) {
        return value;
    }

    /** {@code Operation} of a call {@code Camera.setRotation(yaw, pitch)} over NeoForge's with the roll, which stays what the game passed. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> turnKeepingRoll(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, float roll) {
        return a -> original.call(a[0], a[1], a[2], roll);
    }

    /** How far {@code Camera.move} goes to the right (1.21.1), as 1.20.1's way to the left. */
    public static double rightToLeft(float right) {
        return turned(right);
    }

    private static float turned(float sideways) {
        return 0.0F - sideways; // 0 stays 0, not -0
    }

    /** A camera distance answered as 1.20.1's double, for {@code Camera.getMaxZoom(float)}. */
    public static float zoomValue(double distance) {
        return (float) distance;
    }

    /** {@code Camera.getMaxZoom(float)} as the old call with doubles. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Double> zoomByFloat(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> original) {
        return a -> ((Number) original.call(a[0], ((Number) a[1]).floatValue())).doubleValue();
    }

    /** The sound of a breaking item: the one a mod's hook chose, or the stack's own when the hook answered 1.20.1's plain sound. */
    public static net.minecraft.sounds.SoundEvent breakingSound(net.minecraft.sounds.SoundEvent chosen, net.minecraft.world.item.ItemStack stack) {
        return chosen == net.minecraft.sounds.SoundEvents.ITEM_BREAK ? stack.getBreakingSound() : chosen;
    }

    /** {@code SpectatorGui.onMouseScrolled(double)} (up to 1.20.1) takes the whole steps as an {@code int}: the argument as the old double. */
    public static double intToDouble(int value) {
        return value;
    }

    /** The ticks {@code Entity.igniteForTicks} gets after a hook of {@code setSecondsOnFire(seconds)} replaced the seconds it read; unchanged ones keep them. */
    public static int withSecondsOnFire(int ticks, int seconds) {
        return OverrideBridges1201.secondsOfTicks(ticks) == seconds ? ticks : seconds * 20;
    }

    /**
     * The float parameter holding the double a {@code @ModifyVariable} of the old double parameter answered ({@code rewrap} row of
     * {@code Camera.getMaxZoom}); unchanged while the answer is the value it was read as.
     */
    public static float withDouble(float current, double replaced) {
        return replaced == (double) current ? current : (float) replaced;
    }

    /** The old handler's double result as the new float result. */
    public static Object doubleToFloat(Object value, Object original) {
        return value instanceof Number n ? (Object) n.floatValue() : null;
    }

    /** The new float value as the old double (null stays null). */
    public static Object floatToDoubleBox(Object value) {
        return value instanceof Number n ? (Object) n.doubleValue() : null;
    }

    /**
     * {@code ModelBakery.bakeModels(BiFunction<ResourceLocation, Material, TextureAtlasSprite>)} (1.20.1) takes a {@code TextureGetter} in 1.21.1, which is
     * keyed by a {@code ModelResourceLocation}: the old function over it (a mod's model location as a standalone model location; the vanilla getter uses it
     * only to name the model in its missing-texture warning). Balm resolves the models its mods asked it to bake at the end of {@code bakeModels}.
     */
    public static java.util.function.BiFunction<net.minecraft.resources.ResourceLocation, net.minecraft.client.resources.model.Material,
            net.minecraft.client.renderer.texture.TextureAtlasSprite> spriteFunction(net.minecraft.client.resources.model.ModelBakery.TextureGetter getter) {
        return getter == null ? null : (location, material) -> getter.get(
                net.minecraft.client.resources.model.ModelResourceLocation.standalone(location), material);
    }

    /** 1.20.1's {@code handleDisguisedChat} local: the packet's chat type resolved ({@code Optional}); 1.21.1's packet carries it resolved already. */
    public static java.util.Optional<net.minecraft.network.chat.ChatType.Bound> disguisedChatType(
            net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket packet) {
        return java.util.Optional.ofNullable(packet.chatType());
    }

    /** 1.16's reach attribute, as a redirect of its value in {@code ServerPlayerGameMode.handleBlockBreakAction} sees it. */
    public static net.minecraft.world.entity.ai.attributes.AttributeInstance blockReach(net.minecraft.server.level.ServerPlayer player) {
        return player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
    }

    /** {@code Player.canInteractWithBlock(pos, slack)} with the reach a handler answered. */
    public static boolean withinReach(double reach, net.minecraft.server.level.ServerPlayer player, net.minecraft.core.BlockPos pos, double slack) {
        double d = reach + slack;
        return new net.minecraft.world.phys.AABB(pos).distanceToSqr(player.getEyePosition()) < d * d;
    }

    /** The copy a handler made in place of {@code copyWithCount(count)}. */
    public static net.minecraft.world.item.ItemStack withCount(net.minecraft.world.item.ItemStack copy, net.minecraft.world.item.ItemStack of, int count) {
        if (copy != null && !copy.isEmpty() && copy != of) copy.setCount(count);
        return copy;
    }

    /** Whether two stacks hold one item: {@code tagMatches} said nothing about the items. */
    public static boolean sameItem(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        return a.is(b.getItem());
    }

    /** Local of {@code Entity.updateInWaterStateAndDoFluidPushing} up to 1.18.2: how strongly lava pushes in the entity's dimension. */
    public static double lavaPush(Object entity) {
        return ((net.minecraft.world.entity.Entity) entity).level().dimensionType().ultraWarm() ? 0.007 : 0.0023333333333333335;
    }

    /** Its second local: whether lava touches the entity. */
    public static boolean touchesLava(Object entity) {
        return ((net.minecraft.world.entity.Entity) entity).getFluidHeight(net.minecraft.tags.FluidTags.LAVA) > 0;
    }

    /** A retyped local (mixin-targets.tsv {@code V}): the recipe of a 1.21.1 recipe holder, for a handler of the 1.20.1 recipe local. */
    public static Object localRecipe(Object holder) {
        return holder instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h ? h.value() : holder;
    }

    /** The handler's recipe back as the holder 1.21.1 keeps: the original holder when it is that recipe, else the recipe's holder (its id from the manager). */
    public static Object localHolder(Object result, Object original) {
        if (result == null) return null;
        if (original instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h && h.value() == result) return original;
        return result instanceof net.minecraft.world.item.crafting.Recipe<?> r ? AbstractGaps1201.recipeHolder(r) : result;
    }

    /** A retyped local ({@code V}): the potion of the {@code Holder} 1.21.1 keeps, for a handler of the 1.20.1 {@code Potion} local (none yet stays null). */
    public static Object localPotion(Object holder) {
        return holder instanceof net.minecraft.core.Holder<?> h ? h.value() : holder;
    }

    /** The handler's potion back as a holder: the original one when the handler left it alone. */
    public static Object localPotionHolder(Object result, Object original) {
        if (result == null) return null;
        if (original instanceof net.minecraft.core.Holder<?> h && h.value() == result) return original;
        return result instanceof net.minecraft.world.item.alchemy.Potion p ? net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder(p) : result;
    }

    /** A retyped list local: 1.21.1's list of recipe holders as the list of recipes 1.20.1 kept (other elements stay as they are). */
    public static Object localRecipes(Object holders) {
        if (!(holders instanceof java.util.List<?> list)) return holders;
        java.util.List<Object> out = new java.util.ArrayList<>(list.size());
        for (Object o : list) out.add(localRecipe(o));
        return out;
    }

    /** The handler's list of recipes back as holders: each recipe's holder from the original list, else its holder from the manager. */
    public static Object localHolders(Object result, Object original) {
        if (!(result instanceof java.util.List<?> list)) return result;
        java.util.List<?> before = original instanceof java.util.List<?> l ? l : java.util.List.of();
        java.util.Map<Object, Object> byRecipe = new java.util.IdentityHashMap<>();
        for (Object o : before) if (o instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h) byRecipe.put(h.value(), h);
        java.util.List<Object> out = new java.util.ArrayList<>(list.size());
        boolean same = before.size() == list.size();
        for (int i = 0; i < list.size(); i++) {
            Object o = list.get(i);
            Object h = byRecipe.get(o);
            if (h == null) h = localHolder(o, null);
            out.add(h);
            if (same) same = h == before.get(i);
        }
        return same ? original : out;
    }
    /**
     * 1.20.1 {@code Minecraft}'s first resource reload ended in a lambda of the constructor that captured the realms client, the reload and the game
     * config ({@code lambda$new$5}); 1.21.1's ({@code lambda$new$8}) captures them in a {@code GameLoadCookie}. A hook at its start gets these as null
     * (what it is there for is the end of the reload and its error). {@link #INITIAL_RELOAD_HOOKS} counts the hooks run this way (a check that the
     * remapped lambda selector is really reached).
     */
    public static com.mojang.realmsclient.client.RealmsClient noRealmsClient() {
        INITIAL_RELOAD_HOOKS.incrementAndGet();
        return null;
    }

    /** How many hooks into the end of the first resource reload ran through {@link #noRealmsClient} (read by tests and probes). */
    public static final java.util.concurrent.atomic.AtomicInteger INITIAL_RELOAD_HOOKS = new java.util.concurrent.atomic.AtomicInteger();

    /** See {@link #noRealmsClient}. */
    public static net.minecraft.server.packs.resources.ReloadInstance noReloadInstance() {
        return null;
    }

    /** See {@link #noRealmsClient}. */
    public static net.minecraft.client.main.GameConfig noGameConfig() {
        return null;
    }

    /** 1.20.1's lambda of {@code BlockStateBase.getOffset} took the offset function, 1.21.1's {@code getOffset} reads it itself: a hook of the offset gets none. */
    public static net.minecraft.world.level.block.state.BlockBehaviour.OffsetFunction noOffsetFunction() {
        return null;
    }

    /** A parameter 1.21.1 dropped that the mod's code does not need to be real: no location (1.19.2 {@code BlockModel.bakeFace}, {@code MultiVariant.bake}). */
    public static net.minecraft.resources.ResourceLocation nullLocation() {
        return null;
    }

    /** 1.21.1 {@code SpriteContents} takes the sprite's whole metadata; the animation section 1.20.1 passed is read from it as the constructor does. */
    public static net.minecraft.client.resources.metadata.animation.AnimationMetadataSection animationOf(net.minecraft.server.packs.resources.ResourceMetadata metadata) {
        return metadata.getSection(net.minecraft.client.resources.metadata.animation.AnimationMetadataSection.SERIALIZER)
                .orElse(net.minecraft.client.resources.metadata.animation.AnimationMetadataSection.EMPTY);
    }

    /**
     * 1.20.1 {@code Mob.canBeLeashed(Player)} was asked with the player using a lead; 1.21.1 {@code canBeLeashed()} takes none. Its one 1.21.1 caller is
     * {@code Entity.interact} (through {@code canHaveALeashAttachedToIt}), where {@code EntityLeashingPlayer1201Mixin} holds the player while it asks;
     * elsewhere there is none, and handlers that need it do not run ({@link #hasLeashingPlayer}, the row's onlyIf= test).
     */
    public static net.minecraft.world.entity.player.Player leashingPlayer() {
        return LEASHING.get();
    }

    public static boolean hasLeashingPlayer() {
        return LEASHING.get() != null;
    }

    /** The player using a lead, while {@code Entity.interact} asks whether the entity can be leashed (set by {@code EntityLeashingPlayer1201Mixin}). */
    public static final ThreadLocal<net.minecraft.world.entity.player.Player> LEASHING = new ThreadLocal<>();

    /** 1.20.1 {@code setLootTable(ResourceLocation, long)} took the table's location; 1.21.1 {@code setLootTable(ResourceKey)} its key (null kept). */
    public static net.minecraft.resources.ResourceLocation lootTableLocation(net.minecraft.resources.ResourceKey<?> key) {
        return key == null ? null : key.location();
    }

    /**
     * The seed of 1.20.1's {@code setLootTable(ResourceLocation, long)}: 1.21.1 sets it after {@code setLootTable(ResourceKey)}
     * ({@code RandomizableContainer.setLootTable(key, seed)}), so this is the block entity's seed as it stands at that point.
     */
    public static long lootTableSeedOf(Object blockEntity) {
        return ((net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) blockEntity).getLootTableSeed();
    }

    /** 1.21.1 {@code ArrowItem.isInfinite} takes any shooter; 1.20.1 took a player (onlyIf= test, then the cast). */
    public static boolean isPlayer(net.minecraft.world.entity.LivingEntity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player;
    }

    public static net.minecraft.world.entity.player.Player playerOf(net.minecraft.world.entity.LivingEntity entity) {
        return (net.minecraft.world.entity.player.Player) entity;
    }

    /*
     * 1.20.1 ran EnchantmentHelper.doPostHurtEffects(victim, attacker) and doPostDamageEffects(attacker, target) after a hit by a living attacker (melee:
     * Player.attack, Mob.doHurtTarget; arrows: their owner), the first one only for a living victim. 1.21.1 runs both kinds of effect in one
     * doPostAttackEffectsWithItemSource(level, target, source, item), for any source: the old handlers run where the old calls ran.
     */

    /** The attacker of a hit (the source's entity), when it is living; else null. */
    public static net.minecraft.world.entity.LivingEntity livingAttackerOf(net.minecraft.world.damagesource.DamageSource source) {
        return source.getEntity() instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    public static boolean hasLivingAttacker(net.minecraft.world.damagesource.DamageSource source) {
        return source.getEntity() instanceof net.minecraft.world.entity.LivingEntity;
    }

    /** Whether the hit asks the attacker's enchantments: the game's own, and a mod's call of doPostDamageEffects, not one of doPostHurtEffects. */
    public static boolean asksAttacker(net.minecraft.world.damagesource.DamageSource source) {
        return hasLivingAttacker(source) && org.kylebeep.legacyconnector.core.HitSide.ATTACKER.asked(source);
    }

    /** Whether the hit asks the hurt entity's enchantments: the game's own, and a mod's call of doPostHurtEffects. */
    public static boolean asksHurt(net.minecraft.world.damagesource.DamageSource source) {
        return hasLivingAttacker(source) && org.kylebeep.legacyconnector.core.HitSide.VICTIM.asked(source);
    }

    public static net.minecraft.world.entity.Entity attackerOf(net.minecraft.world.damagesource.DamageSource source) {
        return source.getEntity();
    }

    public static boolean isLiving(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.LivingEntity;
    }

    public static net.minecraft.world.entity.LivingEntity livingOf(net.minecraft.world.entity.Entity entity) {
        return (net.minecraft.world.entity.LivingEntity) entity;
    }

    /**
     * A melee hit: the living attacker struck directly. 1.20.1 asked EnchantmentHelper.getKnockbackBonus(attacker) for those only (Player.attack,
     * Mob.doHurtTarget); 1.21.1's modifyKnockback also runs for arrows, whose Punch 1.20.1 read elsewhere.
     */
    public static boolean isMeleeSource(net.minecraft.world.damagesource.DamageSource source) {
        return source.getEntity() instanceof net.minecraft.world.entity.LivingEntity && source.getDirectEntity() == source.getEntity();
    }

    /**
     * {@code retOld} of 1.20.1 getKnockbackBonus (the knockback enchantment level, an int) on 1.21.1 modifyKnockback (the knockback strength, a float:
     * the attack knockback attribute plus one per enchantment level): the whole part. {@link #knockbackWithLevel} adds what a handler changed to the
     * float, so the fraction the attribute gave stays.
     */
    public static Object knockbackLevel(Object knockback) {
        return (int) Math.floor(((Number) knockback).floatValue());
    }

    public static Object knockbackWithLevel(Object level, Object original) {
        float now = ((Number) original).floatValue();
        return now + (((Number) level).intValue() - (int) Math.floor(now));
    }

    /**
     * 1.19.2's {@code WorldGenSettings} constructor took the level stems; their mixins moved to {@code WorldOptions}, which has none (the stems are the
     * level stem registry, built separately): the handler gets null there.
     */
    public static net.minecraft.core.Registry<?> noDimensions() {
        return null;
    }

    /**
     * {@code voidCancel=} of 1.20.1's {@code MobEffect.applyEffectTick} (void; 1.21.1 answers whether the effect stays): a handler that cancelled skipped the
     * effect's action for this tick and kept the effect, so the answer is {@code true}. In the copies the loader makes for the effects 1.21.1 ticks in their
     * own overrides (loader {@code EffectTickOverrides}), the early answer skips that override's action as well.
     */
    public static void keepEffect(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (!cir.isCancelled()) return;
        cir.setReturnValue(true);
    }

    /** {@code cancel=} of {@code Block.playerWillDestroy}: it returned nothing and now answers the state to break, which a handler that cancelled left as it was. */
    public static void stateUnchanged(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci, net.minecraft.world.level.block.state.BlockState state) {
        if (ci.isCancelled() && ci instanceof org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<?> cir) {
            @SuppressWarnings("unchecked")
            var answer = (org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object>) cir;
            if (answer.getReturnValue() == null) answer.setReturnValue(state);
        }
    }

    /** A size 1.21.1 passes as a vector, as the block position 1.16.5 took. */
    public static net.minecraft.core.BlockPos blockPosOf(net.minecraft.core.Vec3i size) {
        return new net.minecraft.core.BlockPos(size);
    }

    /** {@code retOld=}: the items a test of the stack takes, as the ingredient 1.20.1's {@code getTemptations} answered. */
    public static Object temptingIngredient(Object test) {
        if (test == null || test instanceof net.minecraft.world.item.crafting.Ingredient) return test;
        @SuppressWarnings("unchecked")
        var takes = (java.util.function.Predicate<net.minecraft.world.item.ItemStack>) test;
        return net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                .map(net.minecraft.world.item.ItemStack::new).filter(s -> !s.isEmpty() && takes.test(s)));
    }

    /** {@code retOld=}: the value as it is (the old return type was a wider one). */
    public static Object same(Object value) {
        return value;
    }

    /** {@code retNew=}: what the handler answered (the new return type is a wider one). */
    public static Object replaced(Object value, Object original) {
        return value;
    }

    /** {@code retOld=} of {@code BlockEntity.getUpdatePacket}: a packet of another kind is none the old method could answer. */
    public static Object blockEntityPacket(Object packet) {
        return packet instanceof net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket ? packet : null;
    }

    /** {@code retNew=} of {@code getControllingPassenger}: 1.21.1 lets only a living entity control a vehicle; a handler's other answer keeps the original. */
    public static Object livingController(Object value, Object original) {
        return value == null || value instanceof net.minecraft.world.entity.LivingEntity ? value : original;
    }

    /** The default texture Forge's armour texture hook was given, as text: the one of the armour layer. */
    public static String layerTexture(net.minecraft.world.item.ArmorMaterial.Layer layer, boolean inner) {
        return layer.texture(inner).toString();
    }

    /** The texture type of Forge's armour texture hook: null for the material's first layer, "overlay" for the others. */
    public static String layerType(net.minecraft.world.item.ItemStack armor, net.minecraft.world.item.ArmorMaterial.Layer layer) {
        return armor.getItem() instanceof net.minecraft.world.item.ArmorItem a && a.getMaterial().value().layers().indexOf(layer) > 0 ? "overlay" : null;
    }

    /** {@code retOld=}: a texture location as the text 1.20.1 answered. */
    public static Object locationText(Object location) {
        return location == null ? null : location.toString();
    }

    /** {@code retNew=}: the location a handler's text names; the original one when it is none. */
    public static Object textLocation(Object text, Object original) {
        net.minecraft.resources.ResourceLocation id = text == null ? null : net.minecraft.resources.ResourceLocation.tryParse(text.toString());
        return id == null ? original : id;
    }

    /** {@code voidCancel=} of 1.20.1's {@code PlayerInfo.registerTextures}: a handler that cancelled kept the textures from loading, the player had a default skin. */
    public static void defaultSkin(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.client.resources.PlayerSkin> cir) {
        if (cir.isCancelled()) cir.setReturnValue(net.minecraft.client.resources.DefaultPlayerSkin.get(net.minecraft.Util.NIL_UUID));
    }

    /** {@code voidCancel=} of a method that returned nothing and now answers whether it changed something: a handler that cancelled kept it from doing so. */
    public static void unchanged(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (cir.isCancelled()) cir.setReturnValue(false);
    }

    /** 1.20.1 {@code EnchantmentHelper.getDamageProtection(armor, source)}'s armor: the entity's armor slots (1.21.1 passes the entity). */
    public static Iterable<net.minecraft.world.item.ItemStack> armorOf(net.minecraft.world.entity.LivingEntity entity) {
        return entity == null ? java.util.List.of() : entity.getArmorSlots();
    }

    /** 1.21.1's float protection as 1.20.1's whole number (a handler's {@code CallbackInfoReturnable<Integer>}). */
    public static Object wholeProtection(Object protection) {
        return protection instanceof Number n ? (int) n.floatValue() : 0;
    }

    /** A handler's whole-number protection back as 1.21.1's float: what it added or took away, on top of the fraction the original had. */
    public static Object protectionWithFraction(Object whole, Object original) {
        float was = original instanceof Number n ? n.floatValue() : 0.0F;
        int now = whole instanceof Number n ? n.intValue() : (int) was;
        return was + (now - (int) was);
    }

    /** The {@code hasNectar} flag 1.20.1's {@code BeehiveBlockEntity.addOccupant(bee, hasNectar)} was given: the bee's own (1.21.1 asks the bee). */
    public static boolean beeHasNectar(net.minecraft.world.entity.Entity bee) {
        return bee instanceof net.minecraft.world.entity.animal.Bee b && b.hasNectar();
    }

    /** 0 not asked yet, 1 no translated mixin hooks the put-back {@code Sheep.onSheared} (1.21.1's path), 2 one does (1.20.1's path); decided once. */
    private static byte sheepSheared;

    public static boolean sheepShearedHooked() {
        byte b = sheepSheared;
        if (b == 0) sheepSheared = b = org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets.hooked("net/minecraft/world/entity/animal/Sheep", "onSheared", "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;I)Ljava/util/List;") ? (byte) 2 : (byte) 1;
        return b == 2;
    }

    /** The fortune level 1.20.1 Forge's shears passed to {@code onSheared(player, stack, level, pos, fortune)}: the stack's Fortune enchantment. */
    public static int shearFortune(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level level) {
        if (stack == null || stack.isEmpty() || level == null) return 0;
        return level.registryAccess().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .flatMap(r -> r.get(net.minecraft.world.item.enchantment.Enchantments.FORTUNE))
                .map(stack::getEnchantmentLevel).orElse(0);
    }

    /**
     * 1.20.1's {@code DiggerItem.isCorrectToolForDrops} with another tier than the item's own (a mod changed what {@code getTier()} answered there): the
     * blocks that tier cannot drop say no, otherwise the tool's rules that make blocks drop decide.
     */
    public static boolean correctForTier(net.minecraft.world.item.Tier tier, net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        if (tier == null || state.is(tier.getIncorrectBlocksForDrops())) return false;
        net.minecraft.world.item.component.Tool tool = stack.get(net.minecraft.core.component.DataComponents.TOOL);
        if (tool == null) return false;
        for (net.minecraft.world.item.component.Tool.Rule rule : tool.rules()) {
            if (rule.correctForDrops().orElse(false) && state.is(rule.blocks())) return true;
        }
        return false;
    }

    /** The {@code int} slot 1.20.1's single-item container methods ({@code setItem(slot, stack)}, {@code removeItem(slot, count)}) took: always 0. */
    public static int slotZero() {
        return 0;
    }

    /** 1.21.1's gravity ({@code getDefaultGravity()}, a {@code double}) as 1.20.1's {@code getGravity()} {@code float}. Null stays null. */
    public static Object gravityToFloat(Object gravity) {
        return gravity instanceof Number n ? (Object) n.floatValue() : null;
    }

    /** The reverse of {@link #gravityToFloat}: the handler's {@code float} as 1.21.1's {@code double}. */
    public static Object gravityToDouble(Object gravity, Object original) {
        return gravity instanceof Number n ? (Object) n.doubleValue() : null;
    }

    /**
     * 1.20.1's {@code BlockStateBase.use(level, player, hand, hit)} answered an {@code InteractionResult}; 1.21.1 split it, and {@code useItemOn(stack, ..)}
     * is the call made at the same point of the same click (useWithoutItem follows only when it passes to the block's default). A hook's old result from
     * the new one: {@link net.minecraft.world.ItemInteractionResult#result()} (both passes read as PASS).
     */
    public static Object itemResultToResult(Object result) {
        return result instanceof net.minecraft.world.ItemInteractionResult r ? r.result() : null;
    }

    /**
     * The reverse of {@link #itemResultToResult}: a hook's {@code InteractionResult} as the new call's answer. PASS (1.20.1: the block did nothing, the
     * held item acts next) is {@code SKIP_DEFAULT_BLOCK_INTERACTION}, which skips the block's own action and goes on to the item, as 1.20.1 did.
     */
    public static Object resultToItemResult(Object result, Object original) {
        if (!(result instanceof net.minecraft.world.InteractionResult r)) return null;
        return switch (r) {
            case SUCCESS, SUCCESS_NO_ITEM_USED -> net.minecraft.world.ItemInteractionResult.SUCCESS;
            case CONSUME -> net.minecraft.world.ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> net.minecraft.world.ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> net.minecraft.world.ItemInteractionResult.FAIL;
            case PASS -> net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        };
    }

    /** The block at an exact place (1.16 {@code ClientLevel.getSkyColor} took the camera's block, 1.17 its exact position). */
    public static net.minecraft.core.BlockPos blockAt(net.minecraft.world.phys.Vec3 at) {
        return net.minecraft.core.BlockPos.containing(at);
    }

    /** The data packs of a world configuration (1.16-1.19.2 passed them alone, 1.19.3 with the enabled features). */
    public static net.minecraft.world.level.DataPackConfig dataPacksOf(net.minecraft.world.level.WorldDataConfiguration configuration) {
        return configuration.dataPacks();
    }

    /** {@link #dataPacksOf} of a returned value; null stays null (nothing returned yet at the head). */
    public static Object dataPacksOfResult(Object result) {
        return result instanceof net.minecraft.world.level.WorldDataConfiguration c ? c.dataPacks() : result;
    }

    /** The data packs a handler answered, with the features the game had returned (the default ones when it had returned nothing yet). */
    public static Object dataPacksResult(Object packs, Object original) {
        if (!(packs instanceof net.minecraft.world.level.DataPackConfig d)) return packs;
        return new net.minecraft.world.level.WorldDataConfiguration(d, original instanceof net.minecraft.world.level.WorldDataConfiguration c ? c.enabledFeatures()
                : net.minecraft.world.level.WorldDataConfiguration.DEFAULT.enabledFeatures());
    }

    /** The player of a connection (1.20.2 sends chunks per connection, 1.16 per player). */
    public static net.minecraft.server.level.ServerPlayer connectionPlayer(net.minecraft.server.network.ServerGamePacketListenerImpl connection) {
        return connection.player;
    }

    /** 1.16 {@code ChunkMap.playerLoadedChunk} filled the two packets of a chunk into an array shared by its players; 1.21.1 makes one packet per player. */
    public static net.minecraft.network.protocol.Packet<?>[] noChunkPackets() {
        return new net.minecraft.network.protocol.Packet<?>[2];
    }

    /** The sound of 1.21.1's holder (1.19.2's {@code ServerLevel.playSeededSound} took the sound itself). */
    public static net.minecraft.sounds.SoundEvent soundOf(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound) {
        return sound.value();
    }

    /**
     * Whether 1.20.1's {@code Entity.handleNetherPortal} would be at work for this entity: 1.21.1's {@code handlePortal} also carries it through end portals and
     * gateways, which 1.20.1 did in their blocks. True without a portal, since the old method ran every tick.
     */
    public static boolean notInEndPortal(Object entity) {
        net.minecraft.world.entity.PortalProcessor p = ((net.minecraft.world.entity.Entity) entity).portalProcess;
        return p == null || !p.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_PORTAL)
                && !p.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_GATEWAY);
    }

    /** A handler's {@code Operation} of a call that took a {@code MobEffect}: the 1.21.1 call takes its holder. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Object> effectCall(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Object> original) {
        return args -> original.call(args[0], args[1] == null ? null
                : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder((net.minecraft.world.effect.MobEffect) args[1]));
    }

    /** The effect 1.19.2's {@code calculateFallDamage} asked for. */
    public static net.minecraft.world.effect.MobEffect jumpEffect() {
        return net.minecraft.world.effect.MobEffects.JUMP.value();
    }

    /** The safe fall distance with the levels of the effect a hook answered in place of the entity's own jump boost, which the attribute holds. */
    public static double safeFallFor(net.minecraft.world.effect.MobEffectInstance answered, net.minecraft.world.entity.LivingEntity entity,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
        return safeFall(entity.getAttributeValue(attribute), levels(answered), levels(entity.getEffect(net.minecraft.world.effect.MobEffects.JUMP)));
    }

    static double safeFall(double attribute, int answered, int own) {
        return attribute + answered - own;
    }

    private static int levels(net.minecraft.world.effect.MobEffectInstance effect) {
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    /** An {@code IntList} of 1.21.1 as the {@code int[]} of 1.20.1. */
    public static int[] ints(it.unimi.dsi.fastutil.ints.IntList list) {
        return list == null ? null : list.toIntArray();
    }

    /** 1.21.1's found item (an optional {@code EnchantedItemInUse}) as 1.20.1's entry of slot and stack; null when none, as the old getter answered. */
    public static Object enchantedEntry(Object optional) {
        if (!(optional instanceof java.util.Optional<?> o) || !(o.orElse(null) instanceof net.minecraft.world.item.enchantment.EnchantedItemInUse in)) return null;
        return new java.util.AbstractMap.SimpleImmutableEntry<>(in.inSlot(), in.itemStack());
    }

    /** Who the orb is looking for an item of: the owner of an entry a handler offers where the game found none. */
    private static final ThreadLocal<java.lang.ref.WeakReference<net.minecraft.world.entity.LivingEntity>> MENDING = new ThreadLocal<>();

    public static void orbMends(net.minecraft.world.entity.LivingEntity entity) {
        MENDING.set(new java.lang.ref.WeakReference<>(entity));
    }

    /**
     * The entry a handler answered: the found item itself when it is the same one. Where the game found none the handler may offer one of its own (an item
     * worn in a mod's slot).
     */
    @SuppressWarnings("unchecked")
    public static Object enchantedItem(Object result, Object original) {
        if (!(result instanceof java.util.Map.Entry<?, ?> e)) return java.util.Optional.empty();
        var in = (net.minecraft.world.item.enchantment.EnchantedItemInUse) ((java.util.Optional<Object>) original).orElse(null);
        if (in != null && in.inSlot() == e.getKey() && in.itemStack() == e.getValue()) return original;
        var mending = MENDING.get();
        var owner = in != null ? in.owner() : mending == null ? null : mending.get();
        if (owner == null || !(e.getValue() instanceof net.minecraft.world.item.ItemStack stack) || stack.isEmpty()) return original;
        return java.util.Optional.of(new net.minecraft.world.item.enchantment.EnchantedItemInUse(stack, (net.minecraft.world.entity.EquipmentSlot) e.getKey(), owner));
    }

    /** The block 1.20.1's {@code CropBlock.getGrowthSpeed} took, from the state 1.21.1 passes. */
    public static net.minecraft.world.level.block.Block blockOfState(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock();
    }

    /** {@code Operation} of an old call that only has another name now. */
    public static <T> com.llamalad7.mixinextras.injector.wrapoperation.Operation<T> same(com.llamalad7.mixinextras.injector.wrapoperation.Operation<T> original) {
        return original;
    }

    /** {@code Operation} of 1.20.1's {@code gui.renderHeart(graphics, type, x, y, row, blinking, half)}: the row (45 lower for hardcore) is a flag now. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> heartDraw(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        return args -> original.call(args[0], args[1], args[2], args[3], args[4], (Integer) args[5] >= 45, args[6], args[7]);
    }

    /** A colour channel of a draw that passes no colour any more: white. */
    public static float fullColor() {
        return 1.0F;
    }

    /**
     * {@code Operation} of 1.20.1's {@code model.renderToBuffer(pose, buffer, light, overlay, 1, 1, 1, 1)} over the wrapped call without a colour. A handler
     * that passes another colour back draws the model in it.
     */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> plainModelDraw(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        return args -> {
            int argb = withAlpha(withBlue(withGreen(withRed(-1, (Float) args[5]), (Float) args[6]), (Float) args[7]), (Float) args[8]);
            if (argb == -1) return original.call(args[0], args[1], args[2], args[3], args[4]);
            ((net.minecraft.client.model.Model) args[0]).renderToBuffer((com.mojang.blaze3d.vertex.PoseStack) args[1], (com.mojang.blaze3d.vertex.VertexConsumer) args[2],
                    (Integer) args[3], (Integer) args[4], argb);
            return null;
        };
    }
}
