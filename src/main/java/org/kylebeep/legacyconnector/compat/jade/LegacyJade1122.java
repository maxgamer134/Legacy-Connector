package org.kylebeep.legacyconnector.compat.jade;

import legacyconnector.v1_12_2.mcp.mobius.waila.api.event.WailaTooltipEvent;
import java.util.List;
import legacyconnector.v1_12_2.mcp.mobius.waila.addons.core.HUDHandlerBlocks;
import legacyconnector.v1_12_2.mcp.mobius.waila.addons.core.HUDHandlerEntities;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataAccessor;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaEntityAccessor;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.event.WailaRenderEvent;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ConfigHandler;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.TipList;
import legacyconnector.v1_12_2.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.waila.ProviderCalls;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.api.ui.TooltipRect;

/**
 * Waila (HWYLA) -> Jade bridge for 1.12.2 mods, Jade half (see {@link LegacyConnectorJadeClient}): the providers the mods' {@code @WailaPlugin}
 * classes registered in {@link ModuleRegistrar} add their lines to Jade's tooltip, and their NBT providers sync server data to the client.
 */
final class LegacyJade1122 {
    private static final ResourceLocation BLOCKS = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_blocks_1122");
    private static final ResourceLocation ENTITIES = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_entities_1122");
    private static final ResourceLocation BLOCK_DATA = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_block_data_1122");
    private static final ResourceLocation ENTITY_DATA = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_entity_data_1122");
    /** Key of the synced legacy NBT in Jade's server data. */
    private static final String DATA_KEY = "mcc_waila_1122";

    private LegacyJade1122() {}

    static void registerClient(IWailaClientRegistration registration) {
        for (Part part : Part.values()) {
            registration.registerBlockComponent(new Blocks(part), net.minecraft.world.level.block.Block.class);
            registration.registerEntityComponent(new Entities(part), net.minecraft.world.entity.Entity.class);
        }
        registration.registerBlockIcon(new Blocks(Part.HEAD), net.minecraft.world.level.block.Block.class);
        // Waila's override providers: a mod names another entity than the one the crosshair hits, or none
        registration.addRayTraceCallback((hit, accessor, original) -> {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            if (reg.entityOverride.isEmpty() || !(accessor instanceof EntityAccessor ea) || ea.getEntity() == null) return accessor;
            try {
                Entity seen = EntityBridge1122.wrap(ea.getEntity());
                if (seen == null) return accessor;
                Entity shown = reg.mcc$shownFor(seen, new EntityAccessorView(ea, seen));
                return shown == seen ? accessor : shown == null ? null : LegacyConnectorJadeClient.looksAt(registration, ea, shown.mcc$entity, hit);
            } catch (RuntimeException | LinkageError e) {
                return accessor; // a broken legacy provider must not break Jade
            }
        });
        LegacyJadeTop1122.registerClient(registration);
        ModuleRegistrar.instance().mcc$whenDecorated(() -> legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(
                new LegacyDecorators1122(hit -> LegacyConnectorJadeClient.blockAt(registration, hit,
                        ModuleRegistrar.instance().mcc$looking() instanceof Accessor last && last.jade().getPosition().equals(hit.getBlockPos()) ? last.jade().getServerData() : null))));
        // the last thing looked at holds its level
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            ModuleRegistrar.instance().mcc$looking(null);
            look = null;
        });
        registration.addBeforeRenderCallback((box, rect, graphics, accessor) -> before(rect, accessor));
        registration.addAfterRenderCallback((box, rect, graphics, accessor) -> post(new WailaRenderEvent.Post(rect.rect.getX(), rect.rect.getY(),
                rect.rect.getWidth(), rect.rect.getHeight())));
    }

    /** Has the looked-at block's decorators draw, with the stack Waila took the block for (none for a block it could not name). */
    static void decorate(BlockAccessor accessor) {
        ModuleRegistrar reg = ModuleRegistrar.instance();
        try {
            Block block = StatesBridge1122.legacyBlock(accessor.getBlockState());
            var decorators = reg.mcc$decorators(block);
            if (decorators.isEmpty()) return;
            Accessor legacy = new Accessor(accessor, block, tile(accessor));
            ItemStack stack = identify(legacy);
            if (stack.isEmpty()) return;
            reg.mcc$looking(legacy);
            legacyconnector.v1_7_10.mcp.mobius.waila.overlay.DecoratorState.draw(decorators, d -> d.decorateBlock(stack, legacy, reg), (d, e) -> {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("a Waila decorator " + d.getClass().getName(), e);
            });
        } catch (RuntimeException | LinkageError e) {
            // a broken legacy provider must not break the frame
        }
    }

    static void registerCommon(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(new BlockData(), net.minecraft.world.level.block.entity.BlockEntity.class);
        registration.registerEntityDataProvider(new EntityData(), net.minecraft.world.entity.Entity.class);
        LegacyJadeTop1122.registerCommon(registration);
    }

    /** Waila's setting and event before its box is drawn; true keeps Jade from drawing. A listener may move and resize the box. */
    private static boolean before(TooltipRect at, snownee.jade.api.Accessor<?> jade) {
        if (!ConfigHandler.instance().showTooltip()) return true;
        IWailaCommonAccessor legacy = common(jade);
        if (legacy == null) return false;
        var rect = at.rect;
        var event = new WailaRenderEvent.Pre(legacy, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight());
        if (post(event)) return true;
        rect.setX(event.getX());
        rect.setY(event.getY());
        rect.setWidth(event.getWidth());
        rect.setHeight(event.getHeight());
        return false;
    }

    private static boolean post(WailaRenderEvent event) {
        try {
            return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            return false; // a broken listener must not break Jade
        }
    }

    /** Waila's accessor for whatever Jade looks at (blocks and entities of any mod, as Waila's were), or null for other targets. */
    private static IWailaCommonAccessor common(snownee.jade.api.Accessor<?> jade) {
        try {
            if (jade instanceof BlockAccessor b) {
                if (ModuleRegistrar.instance().mcc$looking() instanceof Accessor last && last.jade() == b) return last;
                return new Accessor(b, StatesBridge1122.legacyBlock(b.getBlockState()), tile(b));
            }
            if (jade instanceof EntityAccessor e) return new EntityAccessorView(e, EntityBridge1122.wrap(e.getEntity()));
        } catch (RuntimeException | LinkageError e) {
            // no legacy view of it
        }
        return null;
    }

    /**
     * One line of the tooltip. A line that names a mod's own renderer ({@code SpecialChars.getRenderString}) is parted at Waila's splitters and the
     * renderer draws its part; the rest is text.
     */
    private static void addLine(ITooltip tooltip, String line) {
        if (!line.contains(SpecialChars.RENDER)) {
            LegacyConnectorJadeClient.addLine(tooltip, line);
            return;
        }
        boolean first = true;
        for (String part : line.split(SpecialChars.WailaSplitter)) {
            var render = SpecialChars.patternRender.matcher(part);
            IElement element;
            if (render.find()) {
                IWailaTooltipRenderer renderer = ModuleRegistrar.instance().getTooltipRenderer(render.group("name"));
                if (renderer == null) continue; // Waila drew nothing for a name nobody registered
                String[] params = render.group("args").split("\\+,");
                var looking = ModuleRegistrar.instance().mcc$looking();
                element = new LegacyElement1122(() -> renderer.getSize(params, looking), () -> renderer.draw(params, looking));
            } else {
                String text = DisplayUtil.stripWailaSymbols(part);
                if (text.isEmpty()) continue;
                element = IElementHelper.get().text(Component.literal(text));
            }
            if (first) tooltip.add(element);
            else tooltip.append(element);
            first = false;
        }
    }

    /**
     * The tile entity a 1.12.2 world names at the block: a mod's own, or the 1.12 view of one of the game's ({@code TileEntityFurnace}), for which mods
     * register providers as well.
     */
    static TileEntity tile(BlockAccessor accessor) {
        if (accessor.getBlockEntity() instanceof Legacy1122BlockEntity be) return be.legacy();
        try {
            var p = accessor.getPosition();
            World world = WorldBridge1122.wrap(accessor.getLevel());
            return world == null ? null : world.getTileEntity(new BlockPos(p.getX(), p.getY(), p.getZ()));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static boolean matches(Class<?> target, Object block, Object te) {
        return target != null && (target.isInstance(block) || target.isInstance(te));
    }

    /**
     * The stack Waila (HWYLA 1.8.26, {@code RayTracing.getIdentifierStack}) took for the block looked at, which gives the tooltip its name: what the
     * mods' stack providers say (those for the block before those for its tile entity, the highest damage first), else the picked stack, else what
     * shears take, else the block's plain item with its metadata. Empty when there is none.
     */
    private static ItemStack identify(Accessor legacy) {
        ModuleRegistrar reg = ModuleRegistrar.instance();
        Block block = legacy.block();
        List<ItemStack> found = new java.util.ArrayList<>();
        for (Object target : new Object[] {block, legacy.te()}) {
            for (var r : reg.stack) {
                if (r.target() == null || !r.target().isInstance(target)) continue;
                ItemStack own = ProviderCalls.ask(r.provider(), null, () -> r.provider().getWailaStack(legacy, reg));
                if (own != null && !own.isEmpty()) found.add(own);
            }
        }
        if (found.isEmpty()) {
            ItemStack picked = legacy.getStack();
            if (picked != null && !picked.isEmpty()) return picked;
            if (block instanceof legacyconnector.v1_12_2.net.minecraftforge.common.IShearable shearable) {
                ItemStack shears = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SHEARS);
                if (shearable.isShearable(shears, legacy.getWorld(), legacy.getPosition()))
                    found.addAll(shearable.onSheared(shears, legacy.getWorld(), legacy.getPosition(), 0));
            }
        }
        if (!found.isEmpty()) {
            found.sort((a, b) -> b.getItemDamage() - a.getItemDamage());
            return found.get(0);
        }
        var item = block == null ? null : legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(block);
        if (item == null || item == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR) return ItemStack.EMPTY;
        return item.getHasSubtypes() ? new ItemStack(block, 1, legacy.getMetadata()) : new ItemStack(block);
    }

    /** The name Waila gave a block of a 1.12.2 mod, or null for Jade's own (no such block, a fluid, a block nothing names). */
    static Component blockName(BlockAccessor accessor) {
        if (!(accessor.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return null;
        try {
            Block block = StatesBridge1122.legacyBlock(accessor.getBlockState());
            if (block == null) return null;
            Accessor legacy = new Accessor(accessor, block, tile(accessor));
            if (legacy.getBlockState().getMaterial().isLiquid()) return null;
            ItemStack stack = identify(legacy);
            String name = stack.isEmpty() ? null : stack.getDisplayName();
            return name == null || name.isBlank() || name.endsWith("Unnamed") ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText.literal(name);
        } catch (RuntimeException | LinkageError e) {
            return null; // a broken legacy provider must not break Jade
        }
    }

    /** Waila asked for the lines in three parts; the head stands at Jade's name and the tail at its mod name, the only two lines both have. */
    private enum Part { HEAD, BODY, TAIL }

    /** The block Jade looks at as Waila had it, made once for the three parts. */
    private record Look(BlockAccessor of, Accessor legacy, ItemStack stack, boolean given) {}

    private static Look look;

    private static Look look(BlockAccessor accessor) {
        Look last = look;
        if (last != null && last.of() == accessor) return last;
        Block block = StatesBridge1122.legacyBlock(accessor.getBlockState());
        TileEntity te = tile(accessor);
        Accessor legacy = block == null && te == null ? null : new Accessor(accessor, block, te);
        if (legacy != null) ModuleRegistrar.instance().mcc$looking(legacy);
        ItemStack stack = legacy == null ? ItemStack.EMPTY : identify(legacy), picked = legacy == null ? null : legacy.getStack();
        // a mod's provider took the block for another thing than Jade shows
        boolean given = !stack.isEmpty() && providesStack(legacy) && !(picked != null && stack.isItemEqual(picked) && ItemStack.areItemStackTagsEqual(stack, picked));
        return look = new Look(accessor, legacy, stack, given);
    }

    private static boolean providesStack(Accessor legacy) {
        for (var r : ModuleRegistrar.instance().stack) if (matches(r.target(), legacy.block(), legacy.te())) return true;
        return false;
    }

    /** Waila's own provider, whose lines the mods' providers find in the list. */
    private static final HUDHandlerBlocks OWN_BLOCKS = new HUDHandlerBlocks();
    private static final HUDHandlerEntities OWN_ENTITIES = new HUDHandlerEntities();

    private static List<String> ownLines(java.util.function.UnaryOperator<List<String>> of, Object provider) {
        return ProviderCalls.ask(provider, new java.util.ArrayList<String>(), () -> of.apply(new java.util.ArrayList<>()));
    }

    private static final class Blocks implements IBlockComponentProvider {
        private final Part part;

        Blocks(Part part) {
            this.part = part;
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            var providers = part == Part.HEAD ? reg.head : part == Part.BODY ? reg.body : reg.tail;
            if (reg.isEmpty() || part != Part.BODY && !config.get(BLOCKS)) return;
            try {
                Look at = look(accessor);
                Accessor legacy = at.legacy();
                if (legacy == null) return;
                List<String> own = null, lines = null;
                java.util.function.Supplier<List<String>> wailas = () -> part == Part.BODY ? List.of() : ownLines(tip -> part == Part.HEAD
                        ? OWN_BLOCKS.getWailaHead(at.stack(), tip, legacy, reg) : OWN_BLOCKS.getWailaTail(at.stack(), tip, legacy, reg), OWN_BLOCKS);
                if (part != Part.BODY && at.given()) {
                    own = wailas.get();
                    lines = new TipList<>();
                    lines.addAll(own);
                }
                for (var r : providers) {
                    if (!matches(r.target(), legacy.block(), legacy.te())) continue;
                    if (lines == null) {
                        own = wailas.get();
                        lines = new TipList<>();
                        lines.addAll(own);
                    }
                    lines = ProviderCalls.ask(lines, r.provider(), tip -> switch (part) {
                        case HEAD -> r.provider().getWailaHead(at.stack(), tip, legacy, reg);
                        case BODY -> r.provider().getWailaBody(at.stack(), tip, legacy, reg);
                        case TAIL -> r.provider().getWailaTail(at.stack(), tip, legacy, reg);
                    });
                }
                if (lines != null) show(tooltip, part, lines, own, at.given());
            } catch (RuntimeException | LinkageError e) {
                // what is looked at has no legacy form: Jade's own lines stay
            }
        }

        @Override
        public IElement getIcon(BlockAccessor accessor, IPluginConfig config, IElement current) {
            if (ModuleRegistrar.instance().stack.isEmpty() || !config.get(BLOCKS)) return null;
            try {
                Look at = look(accessor);
                return at.given() ? IElementHelper.get().item(at.stack().mcc$backing()) : null;
            } catch (RuntimeException | LinkageError e) {
                return null; // what is looked at has no legacy form
            }
        }

        @Override
        public ResourceLocation getUid() {
            return uid(BLOCKS, part);
        }

        @Override
        public boolean isRequired() {
            return part != Part.BODY; // one switch for the three
        }

        @Override
        public int getDefaultPriority() {
            return priority(part);
        }
    }

    private static ResourceLocation uid(ResourceLocation body, Part part) {
        return part == Part.BODY ? body : body.withSuffix(part == Part.HEAD ? "_head" : "_tail");
    }

    private static int priority(Part part) {
        return part == Part.HEAD ? WailaLines.HEAD : part == Part.TAIL ? WailaLines.TAIL : 0;
    }

    /** {@code other}: Jade's own line speaks of another thing than Waila's, which then takes its place. */
    private static void show(ITooltip tooltip, Part part, List<String> lines, List<String> own, boolean other) {
        WailaLines.put(tooltip, part == Part.HEAD ? snownee.jade.api.JadeIds.CORE_OBJECT_NAME : snownee.jade.api.JadeIds.CORE_MOD_NAME, part == Part.HEAD,
                WailaLines.plan(lines, own, other), LegacyJade1122::addLine);
    }

    private static final class Entities implements IEntityComponentProvider {
        private final Part part;

        Entities(Part part) {
            this.part = part;
        }

        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            var providers = part == Part.HEAD ? reg.entityHead : part == Part.BODY ? reg.entityBody : reg.entityTail;
            if (providers.isEmpty() || part != Part.BODY && !config.get(ENTITIES)) return;
            try {
                Entity entity = EntityBridge1122.wrap(accessor.getEntity());
                if (entity == null) return;
                EntityAccessorView legacy = new EntityAccessorView(accessor, entity);
                reg.mcc$looking(legacy);
                List<String> own = null, lines = null;
                for (var r : providers) {
                    if (r.target() == null || !r.target().isInstance(entity)) continue;
                    if (lines == null) {
                        own = part == Part.BODY ? List.of() : ownLines(tip -> part == Part.HEAD ? OWN_ENTITIES.getWailaHead(entity, tip, legacy, reg)
                                : OWN_ENTITIES.getWailaTail(entity, tip, legacy, reg), OWN_ENTITIES);
                        lines = new TipList<>();
                        lines.addAll(own);
                    }
                    lines = ProviderCalls.ask(lines, r.provider(), tip -> switch (part) {
                        case HEAD -> r.provider().getWailaHead(entity, tip, legacy, reg);
                        case BODY -> r.provider().getWailaBody(entity, tip, legacy, reg);
                        case TAIL -> r.provider().getWailaTail(entity, tip, legacy, reg);
                    });
                }
                if (lines != null) show(tooltip, part, lines, own, false);
            } catch (RuntimeException | LinkageError e) {
                // what is looked at has no legacy form: Jade's own lines stay
            }
        }

        @Override
        public ResourceLocation getUid() {
            return uid(ENTITIES, part);
        }

        @Override
        public boolean isRequired() {
            return part != Part.BODY;
        }

        @Override
        public int getDefaultPriority() {
            return priority(part);
        }
    }

    /** Server side: the legacy NBT providers add what the client cannot see (machine progress, owner, ...) to the data Jade sends. */
    private static final class BlockData implements IServerDataProvider<BlockAccessor> {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            TileEntity te = tile(accessor);
            if (te == null) return;
            Block block = StatesBridge1122.legacyBlock(accessor.getBlockState());
            try {
                NBTTagCompound tag = new NBTTagCompound();
                te.writeToNBT(tag);
                World world = WorldBridge1122.wrap(accessor.getLevel());
                EntityPlayerMP player = EntityBridge1122.wrap(accessor.getPlayer()) instanceof EntityPlayerMP p ? p : null;
                BlockPos pos = new BlockPos(accessor.getPosition().getX(), accessor.getPosition().getY(), accessor.getPosition().getZ());
                for (var r : reg.nbt) {
                    if (!matches(r.target(), block, te)) continue;
                    NBTTagCompound before = tag, out = ProviderCalls.ask(r.provider(), null, () -> r.provider().getNBTData(player, te, before, world, pos));
                    if (out != null) tag = out;
                }
                data.put(DATA_KEY, tag.mcc$modern());
            } catch (RuntimeException | LinkageError e) {
                // a broken legacy provider sends nothing
            }
        }

        @Override
        public boolean shouldRequestData(BlockAccessor accessor) {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            if (reg.nbt.isEmpty()) return false;
            TileEntity te = tile(accessor);
            if (te == null) return false;
            Block block = StatesBridge1122.legacyBlock(accessor.getBlockState());
            for (var r : reg.nbt) if (matches(r.target(), block, te)) return true;
            return false;
        }

        @Override
        public ResourceLocation getUid() {
            return BLOCK_DATA;
        }
    }

    private static final class EntityData implements IServerDataProvider<EntityAccessor> {
        @Override
        public void appendServerData(CompoundTag data, EntityAccessor accessor) {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            Entity entity = EntityBridge1122.wrap(accessor.getEntity());
            if (entity == null) return;
            try {
                NBTTagCompound tag = new NBTTagCompound();
                entity.writeToNBT(tag);
                World world = WorldBridge1122.wrap(accessor.getLevel());
                EntityPlayerMP player = EntityBridge1122.wrap(accessor.getPlayer()) instanceof EntityPlayerMP p ? p : null;
                for (var r : reg.entityNbt) {
                    if (!r.target().isInstance(entity)) continue;
                    NBTTagCompound before = tag, out = ProviderCalls.ask(r.provider(), null, () -> r.provider().getNBTData(player, entity, before, world));
                    if (out != null) tag = out;
                }
                data.put(DATA_KEY, tag.mcc$modern());
            } catch (RuntimeException | LinkageError e) {
                // a broken legacy provider sends nothing
            }
        }

        @Override
        public boolean shouldRequestData(EntityAccessor accessor) {
            ModuleRegistrar reg = ModuleRegistrar.instance();
            if (reg.entityNbt.isEmpty()) return false;
            Entity entity = EntityBridge1122.wrap(accessor.getEntity());
            for (var r : reg.entityNbt) if (r.target().isInstance(entity)) return true;
            return false;
        }

        @Override
        public ResourceLocation getUid() {
            return ENTITY_DATA;
        }
    }

    /** The synced tag when a legacy NBT provider produced one, else what the client-side object can write itself. */
    private static NBTTagCompound synced(CompoundTag serverData) {
        return serverData != null && serverData.contains(DATA_KEY) ? new NBTTagCompound(serverData.getCompound(DATA_KEY)) : null;
    }

    /** Legacy view of a Jade block accessor. Waila had one class for all three accessor interfaces, so mods may cast between them. */
    private record Accessor(BlockAccessor jade, Block block, TileEntity te) implements IWailaCommonAccessor, IWailaDataAccessor, IWailaEntityAccessor {
        @Override
        public int getBlockID() {
            return block == null ? 0 : Block.getIdFromBlock(block);
        }

        @Override
        public String getBlockQualifiedName() {
            return block == null ? "" : String.valueOf(block.getRegistryName());
        }

        @Override
        public Entity getEntity() {
            return null;
        }

        @Override
        public World getWorld() {
            return WorldBridge1122.wrap(jade.getLevel());
        }

        @Override
        public EntityPlayer getPlayer() {
            return EntityBridge1122.wrap(jade.getPlayer()) instanceof EntityPlayer p ? p : null;
        }

        @Override
        public Block getBlock() {
            return block;
        }

        @Override
        public int getMetadata() {
            IBlockState state = getBlockState();
            return block == null || state == null ? 0 : block.getMetaFromState(state);
        }

        @Override
        public IBlockState getBlockState() {
            return StatesBridge1122.toLegacy(jade.getBlockState());
        }

        @Override
        public TileEntity getTileEntity() {
            return te;
        }

        @Override
        public RayTraceResult getMOP() {
            return RayTraceResult.mcc$of(jade.getHitResult());
        }

        @Override
        public BlockPos getPosition() {
            var p = jade.getPosition();
            return new BlockPos(p.getX(), p.getY(), p.getZ());
        }

        @Override
        public Vec3d getRenderingPosition() {
            // from where 1.12 drew the world: the view entity's feet, not the camera
            var c = org.kylebeep.legacyconnector.v1_12_2.client.WorldFrame1122.origin((float) getPartialFrame());
            var p = jade.getPosition();
            return new Vec3d(p.getX() - c.x, p.getY() - c.y, p.getZ() - c.z);
        }

        @Override
        public NBTTagCompound getNBTData() {
            NBTTagCompound tag = synced(jade.getServerData());
            if (tag != null) return tag;
            tag = new NBTTagCompound();
            if (te != null) te.writeToNBT(tag);
            return tag;
        }

        @Override
        public int getNBTInteger(NBTTagCompound tag, String key) {
            return tag == null ? 0 : tag.getInteger(key);
        }

        @Override
        public double getPartialFrame() {
            return net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        }

        @Override
        public EnumFacing getSide() {
            return EnumFacing.byIndex(jade.getSide().get3DDataValue());
        }

        @Override
        public ItemStack getStack() {
            return Stacks1122.fromModern(jade.getPickedResult());
        }
    }

    /** Legacy view of a Jade entity accessor; the block is air then, as in Waila. */
    private record EntityAccessorView(EntityAccessor jade, Entity entity) implements IWailaCommonAccessor, IWailaDataAccessor, IWailaEntityAccessor {
        @Override
        public Block getBlock() {
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR;
        }

        @Override
        public int getBlockID() {
            return -1;
        }

        @Override
        public String getBlockQualifiedName() {
            return "";
        }

        @Override
        public int getMetadata() {
            return -1;
        }

        @Override
        public IBlockState getBlockState() {
            return getBlock().getDefaultState();
        }

        @Override
        public TileEntity getTileEntity() {
            return null;
        }

        @Override
        public BlockPos getPosition() {
            var p = jade.getEntity().blockPosition();
            return new BlockPos(p.getX(), p.getY(), p.getZ());
        }

        @Override
        public EnumFacing getSide() {
            return null;
        }

        @Override
        public ItemStack getStack() {
            return ItemStack.EMPTY;
        }

        @Override
        public World getWorld() {
            return WorldBridge1122.wrap(jade.getLevel());
        }

        @Override
        public EntityPlayer getPlayer() {
            return EntityBridge1122.wrap(jade.getPlayer()) instanceof EntityPlayer p ? p : null;
        }

        @Override
        public Entity getEntity() {
            return entity;
        }

        @Override
        public RayTraceResult getMOP() {
            return RayTraceResult.mcc$of(jade.getHitResult());
        }

        @Override
        public Vec3d getRenderingPosition() {
            var c = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            var e = jade.getEntity();
            return new Vec3d(e.getX() - c.x, e.getY() - c.y, e.getZ() - c.z);
        }

        @Override
        public NBTTagCompound getNBTData() {
            NBTTagCompound tag = synced(jade.getServerData());
            if (tag != null) return tag;
            tag = new NBTTagCompound();
            entity.writeToNBT(tag);
            return tag;
        }

        @Override
        public int getNBTInteger(NBTTagCompound tag, String key) {
            return tag == null ? 0 : tag.getInteger(key);
        }

        @Override
        public double getPartialFrame() {
            return net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        }
    }

    /** The providers' lines as one list, as the listeners of Waila's tooltip event leave it. */
    static List<String> told(List<String> head, List<String> body, List<String> tail, IWailaCommonAccessor accessor) {
        List<String> all = head instanceof TipList ? head : new TipList<>();
        if (all != head) all.addAll(head);
        all.addAll(body);
        all.addAll(tail);
        var event = new WailaTooltipEvent(all, accessor);
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            // a broken listener: the lines stay as it left them
        }
        return event.getCurrentTip();
    }
}
