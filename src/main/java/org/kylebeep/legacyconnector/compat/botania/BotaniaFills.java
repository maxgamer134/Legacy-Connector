package org.kylebeep.legacyconnector.compat.botania;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import legacyconnector.v1_12_2.compat.botania.PacketBotaniaEffect;
import legacyconnector.v1_12_2.compat.botania.PacketJump;
import legacyconnector.v1_12_2.compat.botania.TileSimpleInventory;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3i;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandlerModifiable;
import org.kylebeep.legacyconnector.core.crossversion.CrossReflect;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * What 1.12.2 Botania has and the hosted 1.7.10 Botania lacks, for 1.12.2 add-ons: the members {@code cross-fills.tsv} lists, each a static
 * method of the member's name (the object it is called on first, a constructor is {@code create}). Botania's own classes are reached by
 * reflection ({@link CrossReflect}); everything the add-ons share with 1.7.10 Botania goes there directly.
 */
public final class BotaniaFills {
    private static final String API = "vazkii.botania.api.BotaniaAPI";
    private static SimpleNetworkWrapper network;

    private BotaniaFills() {}

    /** Called once before 1.12.2 mods are set up, when the hosted version serves them. */
    public static void install() {
        // 1.12.2 Botania's red strings face where 1.7.10's metadata points (EnumFacing index = ForgeDirection ordinal): Incorporeal's liar and
        // any other add-on string draw with their own blockstate files
        org.kylebeep.legacyconnector.v1_12_2.bridge.HybridStates1122.registerParent("vazkii.botania.common.block.string.BlockRedString",
                org.kylebeep.legacyconnector.v1_12_2.bridge.HybridStates1122.byIndex(legacyconnector.v1_12_2.compat.botania.BotaniaStateProps.FACING));
        network = new SimpleNetworkWrapper("botania_addons");
        network.registerMessage(PacketJump.class, PacketJump.class, 0, Side.SERVER);
        network.registerMessage(PacketBotaniaEffect.class, PacketBotaniaEffect.class, 1, Side.CLIENT);
        FlowerTextures.install();
        legacyconnector.v1_12_2.compat.botania.InvWithLocation.install(); // converts back to the 1.7.10 inventory it wraps
    }

    // ---- BotaniaAPI and recipes ----

    public static Object registerKnowledgeType(String id, TextFormatting color, boolean autoUnlock) {
        return CrossReflect.callStatic(API, "registerKnowledgeType", id, legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.valueOf(color.name()), autoUnlock);
    }

    /** The guardian of 1.7.10 has no list of blocks it spares. */
    public static void blacklistBlockFromGaiaGuardian(Block block) {
    }

    /** {@code new RecipeElvenTrade(outputs, inputs)}: 1.7.10's trade has one output. */
    public static Object create(ItemStack[] outputs, Object[] inputs) {
        return CrossReflect.create("vazkii.botania.api.recipe.RecipeElvenTrade", outputs[0], CrossVersion.adapt(inputs, "1.7.10"));
    }

    /** {@code new TinyPotatoRenderEvent(tile, name, x, y, z, partialTicks, destroyStage)}: 1.7.10's event has no destroy stage. */
    public static Object create(Object tile, String name, double x, double y, double z, float partialTicks, int destroyStage) {
        return CrossReflect.create("vazkii.botania.api.item.TinyPotatoRenderEvent", tile, name, x, y, z, partialTicks);
    }

    /** {@code super(spark)} of a corporea inventory wrapper: 1.7.10's base takes no spark and leaves its field to the subclass. */
    /** 1.12.2's {@code ICorporeaSpark.getSparkInventory()}: the 1.7.10 spark's inventory ({@code getInventory()}) with its world and position. */
    public static legacyconnector.v1_12_2.compat.botania.InvWithLocation getSparkInventory(Object spark) {
        try {
            return legacyconnector.v1_12_2.compat.botania.InvWithLocation.of(Declared.publicMethod(spark.getClass(), "getInventory").invoke(spark));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    public static void superInit(Object wrapper, Object spark) {
        CrossReflect.set(wrapper, "spark", spark);
    }

    public static Object registerElvenTradeRecipe(ItemStack[] outputs, Object[] inputs) {
        return CrossReflect.callStatic(API, "registerElvenTradeRecipe", outputs[0], CrossVersion.adapt(inputs, "1.7.10"));
    }

    public static IBlockState getOutputState(Object daisyRecipe) {
        Object block = CrossReflect.call(daisyRecipe, "getOutput");
        var modern = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern((legacyconnector.v1_7_10.net.minecraft.block.Block) block,
                (Integer) CrossReflect.call(daisyRecipe, "getOutputMeta"));
        return (IBlockState) CrossVersion.convert(modern, IBlockState.class);
    }

    private static final Map<Object, IBlockState> CATALYSTS = Collections.synchronizedMap(new WeakHashMap<>());

    private static IBlockState catalystBlock(String field) {
        return ((Block) CrossVersion.convert(CrossReflect.getStatic("vazkii.botania.common.block.ModBlocks", field), Block.class)).getDefaultState();
    }

    public static void setCatalyst(Object recipe, IBlockState catalyst) {
        CATALYSTS.remove(recipe);
        Block block = catalyst == null ? null : catalyst.getBlock();
        boolean alchemy = block != null && block == catalystBlock("alchemyCatalyst").getBlock(), conjuration = block != null && block == catalystBlock("conjurationCatalyst").getBlock();
        CrossReflect.call(recipe, "setAlchemy", alchemy);
        CrossReflect.call(recipe, "setConjuration", conjuration);
        if (block != null && !alchemy && !conjuration) CATALYSTS.put(recipe, catalyst);
    }

    public static IBlockState getCatalyst(Object recipe) {
        IBlockState own = CATALYSTS.get(recipe);
        if (own != null) return own;
        if ((Boolean) CrossReflect.call(recipe, "isAlchemy")) return catalystBlock("alchemyCatalyst");
        return (Boolean) CrossReflect.call(recipe, "isConjuration") ? catalystBlock("conjurationCatalyst") : null;
    }

    /** The mana pool's question to a recipe ({@code transform/compat/PoolCatalystFix}): it matches the item, and an add-on's catalyst is below the pool. */
    public static boolean poolMatches(Object recipe, Object stack, Object pool) {
        if (!(Boolean) CrossReflect.call(recipe, "matches", stack)) return false;
        IBlockState wanted = CATALYSTS.isEmpty() ? null : CATALYSTS.get(recipe);
        if (wanted == null) return true;
        var host = (net.minecraft.world.level.block.entity.BlockEntity) CrossVersion.modern(pool);
        if (host == null || host.getLevel() == null) return false;
        return wanted.equals(CrossVersion.convert(host.getLevel().getBlockState(host.getBlockPos().below()), IBlockState.class));
    }

    public static Object getMatchingRecipe(ItemStack stack, IBlockState below) {
        Object plain = null;
        for (Object recipe : (List<?>) CrossReflect.getStatic(API, "manaInfusionRecipes")) {
            if (!(Boolean) CrossReflect.call(recipe, "matches", stack)) continue;
            IBlockState catalyst = getCatalyst(recipe);
            if (catalyst == null) {
                if (plain == null) plain = recipe;
            } else if (below != null && catalyst.equals(below)) return recipe;
        }
        return plain;
    }

    private static legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic inventory(IItemHandler items) {
        var out = new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic("", false, items.getSlots());
        for (int i = 0; i < items.getSlots(); i++) {
            out.setInventorySlotContents(i, (legacyconnector.v1_7_10.net.minecraft.item.ItemStack) CrossVersion.convert(items.getStackInSlot(i),
                    legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class));
        }
        return out;
    }

    /** {@code RecipeRuneAltar.matches(IItemHandler)}. */
    public static boolean matches(Object recipe, IItemHandler items) {
        return (Boolean) CrossReflect.call(recipe, "matches", inventory(items));
    }

    public static void tryToSetLastRecipe(EntityPlayer player, IItemHandlerModifiable items, List<?> last) {
        var inventory = inventory(items);
        CrossReflect.callStatic("vazkii.botania.common.block.tile.TileAltar", "tryToSetLastRecipe", player, inventory, CrossVersion.adapt(last, "1.7.10"));
        for (int i = 0; i < items.getSlots(); i++) items.setStackInSlot(i, (ItemStack) CrossVersion.convert(inventory.getStackInSlot(i), ItemStack.class));
    }

    // ---- lexicon ----

    /**
     * {@code new RelicLexiconEntry(name, category, advancement)}: 1.7.10's relic entry, {@code RLexiconEntry}, listed once the player has an
     * achievement; the advancement stands in as one (listed once the player has the advancement, as 1.12.2 lists it).
     */
    public static Object create(String name, Object category, ResourceLocation advancement) {
        return CrossReflect.create("vazkii.botania.common.lexicon.RLexiconEntry", name, category,
                CrossVersion.convert(advancement, legacyconnector.v1_7_10.net.minecraft.stats.Achievement.class));
    }

    /** {@code new PageCraftingRecipe(name, recipe id)}. */
    public static Object create(String name, ResourceLocation recipe) {
        return CrossReflect.create("vazkii.botania.common.lexicon.page.PageCraftingRecipe", name, new PageRecipes(List.of(recipe.mcc$modern())));
    }

    public static Object create(String name, List<?> recipes) {
        // the call site hands the list over adapted to 1.7.10 (Object and collection arguments are), so its ids may be either version's
        if (recipes.isEmpty() || !(recipes.getFirst() instanceof ResourceLocation || recipes.getFirst() instanceof legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation))
            return CrossReflect.create("vazkii.botania.common.lexicon.page.PageCraftingRecipe", name, recipes);
        return CrossReflect.create("vazkii.botania.common.lexicon.page.PageCraftingRecipe", name,
                new PageRecipes(recipes.stream().map(r -> ((ResourceLocation) CrossVersion.convert(r, ResourceLocation.class)).mcc$modern()).toList()));
    }

    public static Object craftingRecipePage(Object handler, String name, ResourceLocation recipe) {
        return create(name, recipe);
    }

    // ---- VanillaPacketDispatcher ----

    /**
     * {@code VanillaPacketDispatcher.dispatchTEToNearbyPlayers(TileEntity)} as 1.12.2 Botania has it, for a 1.12.2 add-on's tile: its update
     * packet to the players watching its chunk (the block update sends the block entity's update packet, the tile's own). 1.7.10 Botania's takes
     * only 1.7.10 tiles; a hybrid tile (an add-on tile on a 1.7.10 Botania tile) goes there.
     */
    public static void dispatchTEToNearbyPlayers(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity tile) {
        if (tile == null) return;
        if (tile instanceof org.kylebeep.legacyconnector.core.crossversion.Hybrid.View view) {
            CrossReflect.callStatic("vazkii.botania.api.internal.VanillaPacketDispatcher", "dispatchTEToNearbyPlayers", view.mcc$hybrid());
            return;
        }
        World world = tile.getWorld();
        if (world == null || world.isRemote) return;
        BlockPos pos = tile.getPos();
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
    }

    public static void dispatchTEToNearbyPlayers(World world, BlockPos pos) {
        if (world == null || pos == null) return;
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity tile = world.getTileEntity(pos);
        if (tile != null) dispatchTEToNearbyPlayers(tile);
    }

    // ---- handlers and helpers ----

    public static IItemHandlerModifiable getBaublesInventoryWrapped(Object handler, EntityPlayer player) {
        return legacyconnector.v1_12_2.baubles.api.BaublesApi.getBaublesHandler(player);
    }

    public static BlockPos getBurstSourceBlockPos(Object burst) {
        return (BlockPos) CrossVersion.convert(CrossReflect.call(burst, "getBurstSourceChunkCoordinates"), BlockPos.class);
    }

    public static int getManaToTransfer(Object lens, Object burst, Object entity, ItemStack stack, Object receiver) {
        return (Integer) CrossReflect.call(burst, "getMana");
    }

    public static boolean receiveClientEvent(Object flower, int event, int param) {
        return false;
    }

    /** {@code TileSpecialFlower.getUpdateTag()}. */
    public static NBTTagCompound func_189517_E_(Object tile) {
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        CrossReflect.call(tile, "writeCustomNBT", tag);
        return (NBTTagCompound) CrossVersion.convert(tag, NBTTagCompound.class);
    }

    private static NBTTagCompound tag(ItemStack stack) {
        if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
        return stack.getTagCompound();
    }

    public static int[] getIntArray(ItemStack stack, String key) {
        return stack.hasTagCompound() && stack.getTagCompound().hasKey(key) ? stack.getTagCompound().getIntArray(key) : new int[0];
    }

    public static void setIntArray(ItemStack stack, String key, int[] values) {
        tag(stack).setIntArray(key, values);
    }

    public static void removeEntry(ItemStack stack, String key) {
        if (stack.hasTagCompound()) stack.getTagCompound().removeTag(key);
    }

    public static Object ZERO() {
        return CrossReflect.create("vazkii.botania.common.core.helper.Vector3", 0.0, 0.0, 0.0);
    }

    public static Object fromBlockPos(BlockPos pos) {
        return CrossReflect.create("vazkii.botania.common.core.helper.Vector3", (double) pos.getX(), (double) pos.getY(), (double) pos.getZ());
    }

    public static ResourceLocation DOPPLEGANGER_REGISTRY() {
        return new ResourceLocation("botania", "doppleganger");
    }

    public static void copyTCData(ItemStack from, ItemStack to) {
        if (from.hasTagCompound() && from.getTagCompound().hasKey("AspectList") && !to.isEmpty()) tag(to).setTag("AspectList", from.getTagCompound().getTag("AspectList"));
    }

    public static void dropInventory(TileSimpleInventory tile, World world, IBlockState state, BlockPos pos) {
        if (tile == null) return;
        var items = tile.getItemHandler();
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack s = items.getStackInSlot(i);
            if (s.isEmpty()) continue;
            items.setStackInSlot(i, ItemStack.EMPTY);
            world.spawnEntity(new EntityItem(world, pos.getX() + 0.1 + Math.random() * 0.8, pos.getY() + 0.1 + Math.random() * 0.8, pos.getZ() + 0.1 + Math.random() * 0.8, s));
        }
    }

    public static void withdrawFromInventory(TileSimpleInventory tile, EntityPlayer player) {
        var items = tile.getItemHandler();
        for (int i = items.getSlots() - 1; i >= 0; i--) {
            ItemStack s = items.getStackInSlot(i);
            if (s.isEmpty()) continue;
            ItemStack copy = s.copy();
            items.setStackInSlot(i, ItemStack.EMPTY);
            if (!EntityPlayer.mcc$get$inventory(player).addItemStackToInventory(copy)) player.dropItem(copy, false);
            return;
        }
    }

    /** {@code ToolCommons.removeBlocksInIteration}: breaks the blocks of a box around {@code center} that the filter takes, the tool wearing with each. */
    public static void removeBlocksInIteration(EntityPlayer player, ItemStack tool, World world, BlockPos center, Vec3i start, Vec3i end, Predicate<IBlockState> filter, boolean dispose) {
        for (BlockPos pos : BlockPos.getAllInBox(center.add(start), center.add(end))) {
            if (pos.equals(center) || !world.isBlockLoaded(pos)) continue;
            IBlockState state = world.getBlockState(pos);
            Block block = state.getBlock();
            if (world.isAirBlock(pos) || !filter.test(state) || block.getPlayerRelativeBlockHardness(state, player, world, pos) <= 0 || !block.canHarvestBlock(world, pos, player)) continue;
            if (mcc$remote(world)) continue;
            if (player.isCreative()) {
                world.setBlockToAir(pos);
                continue;
            }
            var tile = world.getTileEntity(pos);
            if (block.removedByPlayer(state, world, pos, player, true)) {
                block.onPlayerDestroy(world, pos, state);
                block.harvestBlock(world, player, pos, state, tile, tool);
            }
            tool.damageItem(1, player);
            world.playEvent(2001, pos, Block.getStateId(state));
        }
    }

    private static boolean mcc$remote(World world) {
        return world.mcc$levelObject() instanceof net.minecraft.world.level.Level l && l.isClientSide();
    }

    // ---- messages ----

    public static void sendTo(EntityPlayerMP player, IMessage message) {
        if (network != null) network.sendTo(message, player);
    }

    public static void sendToServer(IMessage message) {
        if (network != null) network.sendToServer(message);
    }

    /** Runs on the client's thread; nothing on a dedicated server. */
    public static void onClient(Runnable action) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Client.run(action);
    }

    // ---- the proxy: 1.12.2 dropped the world from its effects, they are always the client's ----

    private static Object proxy() {
        return CrossReflect.getStatic("vazkii.botania.common.Botania", "proxy");
    }

    private static Object clientWorld() {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? Client.world() : null;
    }

    public static void wisp(double x, double y, double z, float r, float g, float b, float size, float mx, float my, float mz, float maxAge) {
        Object world = clientWorld();
        if (world != null) CrossReflect.call(proxy(), "wispFX", world, x, y, z, r, g, b, size, mx, my, mz, maxAge);
    }

    public static void wispFX(Object proxy, double x, double y, double z, float r, float g, float b, float size) {
        wisp(x, y, z, r, g, b, size, 0F, 0F, 0F, 1F);
    }

    public static void wispFX(Object proxy, double x, double y, double z, float r, float g, float b, float size, float gravity) {
        wisp(x, y, z, r, g, b, size, 0F, -gravity, 0F, 1F);
    }

    public static void wispFX(Object proxy, double x, double y, double z, float r, float g, float b, float size, float mx, float my, float mz) {
        wisp(x, y, z, r, g, b, size, mx, my, mz, 1F);
    }

    public static void wispFX(Object proxy, double x, double y, double z, float r, float g, float b, float size, float mx, float my, float mz, float maxAge) {
        wisp(x, y, z, r, g, b, size, mx, my, mz, maxAge);
    }

    public static void wispFX(Object proxy, double x, double y, double z, float r, float g, float b, float size, float gravity, float maxAge) {
        wisp(x, y, z, r, g, b, size, 0F, -gravity, 0F, maxAge);
    }

    public static void sparkleFX(Object proxy, double x, double y, double z, float r, float g, float b, float size, int age) {
        sparkleFX(proxy, x, y, z, r, g, b, size, age, false);
    }

    public static void sparkleFX(Object proxy, double x, double y, double z, float r, float g, float b, float size, int age, boolean fake) {
        Object world = clientWorld();
        if (world != null) CrossReflect.call(proxy(), "sparkleFX", world, x, y, z, r, g, b, size, age, fake);
    }

    public static void lightningFX(Object proxy, Object from, Object to, float ticksPerMeter, int outer, int inner) {
        lightningFX(proxy, from, to, ticksPerMeter, System.nanoTime(), outer, inner);
    }

    public static void lightningFX(Object proxy, Object from, Object to, float ticksPerMeter, long seed, int outer, int inner) {
        Object world = clientWorld();
        if (world != null) CrossReflect.call(proxy(), "lightningFX", world, from, to, ticksPerMeter, seed, outer, inner);
    }

    public static EntityPlayer getClientPlayer(Object proxy) {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? Client.player() : null;
    }

    public static void addBoss(Object proxy, Object boss) {
        onClient(() -> CrossReflect.callStatic("vazkii.botania.client.core.handler.BossBarHandler", "setCurrentBoss", boss));
    }

    public static void removeBoss(Object proxy, Object boss) {
        onClient(() -> CrossReflect.callStatic("vazkii.botania.client.core.handler.BossBarHandler", "setCurrentBoss", (Object) null));
    }

    // ---- rendering ----

    public static void defaultTransforms() {
        GlStateManager.translate(0.0, 3.0, 1.0);
        GlStateManager.scale(0.55, 0.55, 0.55);
    }

    public static void translateToFace() {
        GlStateManager.rotate(90F, 0F, 1F, 0F);
        GlStateManager.rotate(180F, 1F, 0F, 0F);
        GlStateManager.translate(0F, -4.35F, -1.27F);
    }

    public static void translateToChest() {
        GlStateManager.rotate(180F, 1F, 0F, 0F);
        GlStateManager.translate(0F, -3.2F, -0.85F);
    }

    /** An add-on renders another bauble: 1.12.2 hands over the player and the partial tick, 1.7.10 the render event. */
    public static void onPlayerBaubleRender(Object bauble, ItemStack stack, EntityPlayer player, Object type, float partialTicks) {
        Client.renderBauble(bauble, stack, player, type, partialTicks);
    }

    /** 1.7.10 Botania renders an add-on's bauble. */
    public static void onPlayerBaubleRender(Object bauble, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, Object event, Object type) {
        Client.renderAddonBauble(bauble, stack, (legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent) event, type);
    }

    public static Object forName(Object map, String name, String folder) {
        return ((legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap) map).registerSprite(new ResourceLocation("botania", folder + "/" + name));
    }

    public static void renderIconIn3D(Object tessellator, float u1, float v1, float u2, float v2, int width, int height, float thickness) {
        legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer.renderItemIn2D(legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance(), u1, v1, u2, v2,
                width, height, thickness);
    }

    public static VertexFormat POSITION_TEX_LMAP() {
        return new VertexFormat().addElement(DefaultVertexFormats.POSITION_3F).addElement(DefaultVertexFormats.TEX_2F).addElement(DefaultVertexFormats.TEX_2S);
    }

    /** 1.12.2's {@code ClientProxy.POSITION_TEX_LMAP_NORMAL}: {@link #POSITION_TEX_LMAP} with a normal (Incorporeal's tinkerer spark renderer). */
    public static VertexFormat POSITION_TEX_LMAP_NORMAL() {
        return new VertexFormat(POSITION_TEX_LMAP()).addElement(DefaultVertexFormats.NORMAL_3B);
    }

    // ---- 1.7.10 Botania calls an add-on's implementation ----

    /** {@code IManaCollisionGhost.isGhost()} of a block that only knows 1.12.2's question about one place. */
    public static boolean isGhost(Object block) {
        try {
            return (Boolean) CrossReflect.call(block, "isGhost", ((Block) block).getDefaultState(), null, null);
        } catch (RuntimeException | NoClassDefFoundError e) {
            return true;
        }
    }

    /** {@code IFlowerComponent.canFit(stack, inventory)}: 1.12.2's has the altar and allows everything by default. */
    public static boolean canFit(Object component, Object stack, Object inventory) {
        return true;
    }

    private static final class Client {
        static void run(Runnable action) {
            net.minecraft.client.Minecraft.getInstance().execute(action);
        }

        static Object world() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }

        static EntityPlayer player() {
            return (EntityPlayer) CrossVersion.convert(net.minecraft.client.Minecraft.getInstance().player, EntityPlayer.class);
        }

        private static legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent current;

        static void renderBauble(Object bauble, ItemStack stack, EntityPlayer player, Object type, float partialTicks) {
            if (current != null) CrossReflect.call(bauble, "onPlayerBaubleRender", stack, current, type);
        }

        static void renderAddonBauble(Object bauble, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack,
                legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent event, Object type) {
            var before = current;
            current = event;
            try {
                CrossReflect.call(bauble, "onPlayerBaubleRender", stack, event.entityPlayer, type, event.partialRenderTick);
            } finally {
                current = before;
            }
        }
    }
}
