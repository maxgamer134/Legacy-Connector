package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTankInfo;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidContainerItem;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.7.10 fluids -> NeoForge fluids. Each legacy fluid gets a modern fluid and fluid type (not placeable: the
 * legacy fluid block stays a legacy block), tanks of legacy tiles and fluid container items become
 * {@code Capabilities.FluidHandler}, so modern pipes, tanks and Jade/JEI see them.
 */
public final class FluidBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Fluids");
    private static final Map<String, Fluid> MODERN = new HashMap<>() {
        @Override
        public Fluid put(String name, Fluid fluid) {
            NAMES.putIfAbsent(fluid, name);
            return super.put(name, fluid);
        }

        @Override
        public Fluid remove(Object name) {
            Fluid gone = super.remove(name);
            if (gone != null) NAMES.remove(gone, name);
            return gone;
        }
    };
    /** The legacy name of each modern fluid in {@link #MODERN} (the first one registered under it). */
    private static final Map<Fluid, String> NAMES = new java.util.IdentityHashMap<>();

    // the game's own two are known from the start: a mod that asks for water while it loads, before register(), would otherwise get a second fluid for it
    static {
        MODERN.put("water", net.minecraft.world.level.material.Fluids.WATER);
        MODERN.put("lava", net.minecraft.world.level.material.Fluids.LAVA);
    }

    private FluidBridge() {}

    /** The modern fluid of every registered legacy fluid, by legacy name (a copy). */
    public static synchronized Map<String, Fluid> modernFluids() {
        return new java.util.LinkedHashMap<>(MODERN);
    }

    /** Registers a modern fluid for every legacy fluid (call while registries are open). */
    public static synchronized void register() {
        for (var e : FluidRegistry.getRegisteredFluids().entrySet()) {
            String name = e.getKey();
            if (MODERN.containsKey(name)) continue;
            try {
                var legacy = e.getValue();
                String namespace = ownerNamespace(legacy);
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, Ids.normalizePath(name).replace('/', '_'));
                if (BuiltInRegistries.FLUID.containsKey(id)) id = ResourceLocation.fromNamespaceAndPath("legacyconnector", id.getNamespace() + "_" + id.getPath());
                LegacyFluidType type = new LegacyFluidType(name, legacy);
                LegacyRegistrar.register(net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES, id, type);
                formerId(net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES, id);
                Fluid modern = new LegacyModernFluid(type);
                LegacyRegistrar.register(BuiltInRegistries.FLUID, id, modern);
                formerId(BuiltInRegistries.FLUID, id);
                MODERN.put(name, modern);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("Could not register the modern fluid of {}", name, ex);
            }
        }
        LOG.info("Registered {} legacy fluid(s) as modern fluids", MODERN.size());
    }

    private static String ownerNamespace(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid) {
        var block = fluid.getBlock();
        if (block != null && !fluid.mcc$blockFromConstructor) {
            if (block.mcc$modern != null) return BuiltInRegistries.BLOCK.getKey(block.mcc$modern).getNamespace();
        }
        return fluid.mcc$owner != null ? fluid.mcc$owner : "legacyconnector";
    }

    /**
     * A fluid without a block of its mod had the layer's own namespace ({@code legacyconnector:pyrotheum}) before it was listed under its mod: tanks
     * saved then, and scripts written then, still find it by that id.
     */
    public static void formerId(net.minecraft.core.Registry<?> registry, ResourceLocation now) {
        ResourceLocation former = ResourceLocation.fromNamespaceAndPath("legacyconnector", now.getPath());
        if (former.equals(now) || registry.containsKey(former)) return;
        try {
            registry.addAlias(former, now);
        } catch (RuntimeException e) {
            LOG.debug("Could not keep the former id {} of {}: {}", former, now, e.toString());
        }
    }

    public static synchronized FluidStack toModern(legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack stack) {
        if (stack == null || stack.amount <= 0 || stack.getFluid() == null) return FluidStack.EMPTY;
        Fluid fluid = MODERN.get(stack.getFluid().getName());
        return fluid == null ? FluidStack.EMPTY : new FluidStack(fluid, stack.amount);
    }

    /**
     * A modern stack as a legacy one. A modern fluid no legacy mod registered (another mod's oil, a modded bucket's content) gets a legacy
     * fluid on first use ({@link #legacyFor}), so legacy tanks, pipes and containers accept it like Forge 1.7.10 mods' own fluids.
     */
    public static legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack fromModern(FluidStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        var legacy = legacyFor(stack.getFluid());
        return legacy == null ? null : new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(legacy, stack.getAmount());
    }

    /**
     * The legacy fluid of a modern one: the legacy mod's own, or a mirror created now for a fluid that only exists in modern form (named
     * like its registry path, or {@code namespace_path} when a legacy fluid already has that name). Flowing variants map to their source.
     */
    public static synchronized legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid legacyFor(Fluid modern) {
        if (modern == null || modern == net.minecraft.world.level.material.Fluids.EMPTY) return null;
        var known = legacyOf(modern);
        if (known != null) return known;
        if (modern instanceof net.minecraft.world.level.material.FlowingFluid flowing && flowing.getSource() != modern) return legacyFor(flowing.getSource());
        if (modern instanceof LegacyModernFluid) return null;
        var key = BuiltInRegistries.FLUID.getKey(modern);
        if (key == null) return null;
        String name = key.getPath().replace('/', '_');
        if (FluidRegistry.isFluidRegistered(name) || MODERN.containsKey(name)) name = key.getNamespace() + "_" + name;
        if (FluidRegistry.isFluidRegistered(name) || MODERN.containsKey(name)) return null;
        try {
            var type = modern.getFluidType();
            var legacy = new ModernMirrorFluid(name, modern);
            legacy.setLuminosity(type.getLightLevel()).setDensity(type.getDensity()).setTemperature(type.getTemperature()).setViscosity(type.getViscosity());
            MODERN.put(name, modern);
            FluidRegistry.registerFluid(legacy);
            return FluidRegistry.getFluid(name);
        } catch (RuntimeException | LinkageError e) {
            MODERN.remove(name);
            LOG.warn("Could not mirror the modern fluid {} as a legacy fluid", key, e);
            return null;
        }
    }

    /** The modern source fluids by the name {@link #legacyFor} would give their mirror (path, namespace_path, registry id); rebuilt when the registry grows. */
    private static volatile Map<String, Fluid> mirrorIndex = Map.of();
    private static volatile int mirrorIndexSize = -1;

    /**
     * The legacy mirror of the modern fluid a legacy name stands for (null when none): a tanker saved with {@code FluidName=bio_diesel} must
     * find the fluid after a restart, when nothing has asked for the mirror yet ({@code FluidStack.loadFluidStackFromNBT} dropped the contents).
     */
    public static legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid mirrorNamed(String name) {
        try {
            Fluid modern = modernNamed(name);
            return modern == null ? null : legacyFor(modern);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Names a mod gave its fluids before its modern version renamed them, to the modern registry id; they go before a guess by path. */
    public static final Map<String, String> RENAMED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The modern source fluid an old fluid name stands for; null when none. */
    static Fluid modernNamed(String name) {
        if (name == null || name.isEmpty()) return null;
        int size = BuiltInRegistries.FLUID.size();
        if (size != mirrorIndexSize) {
            Map<String, Fluid> idx = new HashMap<>();
            for (var e : BuiltInRegistries.FLUID.entrySet()) {
                Fluid f = e.getValue();
                if (f == net.minecraft.world.level.material.Fluids.EMPTY || f instanceof LegacyModernFluid) continue;
                if (f instanceof net.minecraft.world.level.material.FlowingFluid flowing && flowing.getSource() != f) continue;
                var key = e.getKey().location();
                idx.putIfAbsent(key.getPath().replace('/', '_'), f);
                // legacy names had no separators: Forestry's "seedoil" is forestry:seed_oil
                idx.putIfAbsent(key.getPath().replace("/", "").replace("_", ""), f);
                idx.put(key.getNamespace() + "_" + key.getPath().replace('/', '_'), f);
                idx.put(key.toString(), f);
            }
            mirrorIndex = idx;
            mirrorIndexSize = size;
        }
        String renamed = RENAMED.get(name);
        Fluid modern = renamed == null ? null : mirrorIndex.get(renamed);
        return modern != null ? modern : mirrorIndex.get(name);
    }

    /**
     * A legacy fluid standing for a fluid of a modern mod: the name the translation has for it, the texture from its client extension (the
     * tanker draws {@code getStillIcon} from the block atlas) and its tint, instead of a name with no translation and no icon.
     */
    public static final class ModernMirrorFluid extends legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid {
        private final Fluid modern;
        private legacyconnector.v1_7_10.net.minecraft.util.IIcon still;
        private legacyconnector.v1_7_10.net.minecraft.util.IIcon flowing;

        /** The modern fluid this one stands for. */
        public Fluid modern() {
            return modern;
        }

        ModernMirrorFluid(String name, Fluid modern) {
            super(name);
            this.modern = modern;
            this.unlocalizedName = modern.getFluidType().getDescriptionId();
        }

        @Override
        public String getUnlocalizedName() {
            return unlocalizedName;
        }

        @Override
        public String getLocalizedName() {
            return net.minecraft.network.chat.Component.translatable(unlocalizedName).getString();
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.IIcon getStillIcon() {
            if (still == null) still = icon(true);
            return still;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.IIcon getFlowingIcon() {
            if (flowing == null) flowing = icon(false);
            return flowing;
        }

        private legacyconnector.v1_7_10.net.minecraft.util.IIcon icon(boolean still) {
            if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
            try {
                var ext = net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(modern);
                ResourceLocation tex = still ? ext.getStillTexture() : ext.getFlowingTexture();
                return tex == null ? null : legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite.makeAtlasSprite(tex.toString());
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }

        @Override
        public int getColor() {
            if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return 0xFFFFFF;
            try {
                return net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(modern).getTintColor() & 0xFFFFFF;
            } catch (RuntimeException | LinkageError e) {
                return 0xFFFFFF;
            }
        }
    }

    /** Whether the fluid type is the one this bridge made for a legacy fluid. */
    public static boolean isHostedType(net.neoforged.neoforge.fluids.FluidType type) {
        return type instanceof LegacyFluidType;
    }

    /** The modern fluid of a legacy one, or null. */
    public static synchronized Fluid modernOf(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid legacy) {
        return legacy == null ? null : MODERN.get(legacy.getName());
    }

    /** The legacy fluid of a modern one, or null. */
    public static synchronized legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid legacyOf(Fluid modern) {
        String name = NAMES.get(modern);
        return name == null ? null : FluidRegistry.getFluid(name);
    }

    // ------------------------------------------------------------------ modern fluid containers

    /**
     * Forge's {@code FluidContainerRegistry} only knew the containers mods registered. Buckets and other containers of modern fluids (any
     * item with a NeoForge fluid handler) answer through their capability instead, so a legacy tank (Traincraft's tankers, BuildCraft's
     * tanks) fills from and into them as it does from a bucket a legacy mod registered. Legacy fluid-container items are left to the registry.
     */
    private static net.neoforged.neoforge.fluids.capability.IFluidHandlerItem containerHandler(legacyconnector.v1_7_10.net.minecraft.item.ItemStack container) {
        if (container == null || container.getItem() == null || container.getItem() instanceof IFluidContainerItem) return null;
        var modern = container.mcc$modern();
        if (modern == null || modern.isEmpty()) return null;
        return modern.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
    }

    /** The fluid a modern filled container holds (one tank), as a legacy stack, or null. */
    public static legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack containerFluid(legacyconnector.v1_7_10.net.minecraft.item.ItemStack container) {
        var handler = containerHandler(container);
        if (handler == null || handler.getTanks() < 1) return null;
        return fromModern(handler.getFluidInTank(0));
    }

    /** The empty stack of a modern empty container (a handler whose tank holds nothing). */
    public static boolean isModernEmptyContainer(legacyconnector.v1_7_10.net.minecraft.item.ItemStack container) {
        var handler = containerHandler(container);
        return handler != null && handler.getTanks() >= 1 && handler.getFluidInTank(0).isEmpty() && handler.getTankCapacity(0) > 0;
    }

    /** What a modern container holds when full (the capacity of its first tank), or 0. */
    public static int containerCapacity(legacyconnector.v1_7_10.net.minecraft.item.ItemStack container) {
        var handler = containerHandler(container);
        return handler == null || handler.getTanks() < 1 ? 0 : handler.getTankCapacity(0);
    }

    /** The container filled with {@code fluid} (a full container's worth, as the registry did), or null. */
    public static legacyconnector.v1_7_10.net.minecraft.item.ItemStack fillContainer(legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack fluid,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack container) {
        var handler = containerHandler(container);
        var modern = toModern(fluid);
        if (handler == null || modern.isEmpty() || handler.getTanks() < 1) return null;
        int capacity = handler.getTankCapacity(0);
        if (capacity <= 0 || modern.getAmount() < capacity) return null;
        if (handler.fill(modern.copyWithAmount(capacity), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) != capacity) return null;
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(handler.getContainer());
    }

    /** What is left of a filled modern container after emptying it (a bucket's empty bucket), or null when nothing is. */
    public static legacyconnector.v1_7_10.net.minecraft.item.ItemStack drainContainer(legacyconnector.v1_7_10.net.minecraft.item.ItemStack container) {
        var handler = containerHandler(container);
        if (handler == null || handler.getTanks() < 1) return null;
        var held = handler.getFluidInTank(0);
        if (held.isEmpty() || handler.drain(held, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty()) return null;
        var rest = handler.getContainer();
        return rest.isEmpty() ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(rest);
    }

    // ------------------------------------------------------------------ capabilities

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        var type = TileEntityBridge.type();
        if (type != null) {
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type, (be, side) -> forTile(be.legacy(), side));
        }
        for (legacyconnector.v1_7_10.net.minecraft.item.Item item : ItemBridge.modItems()) {
            if (!(item instanceof IFluidContainerItem container)) continue;
            event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new ItemHandler(container, stack),
                    item.mcc$variants.values().toArray(new net.minecraft.world.item.Item[0]));
        }
        // the filled buckets and cans mods registered with FluidContainerRegistry: modern tanks and pipes empty them as 1.7.10's did
        for (legacyconnector.v1_7_10.net.minecraft.item.Item item : legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry.mcc$filledItems()) {
            if (item instanceof IFluidContainerItem || item.mcc$variants.isEmpty()) continue;
            event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> FilledContainer.of(stack),
                    item.mcc$variants.values().toArray(new net.minecraft.world.item.Item[0]));
        }
    }

    /** A filled container of Forge's container registry: holds its one amount, which only leaves whole, and is then the registered empty container. */
    private static final class FilledContainer implements net.neoforged.neoforge.fluids.capability.IFluidHandlerItem {
        private net.minecraft.world.item.ItemStack container;
        private final net.minecraft.world.item.ItemStack empty;
        private FluidStack held;

        private FilledContainer(net.minecraft.world.item.ItemStack container, net.minecraft.world.item.ItemStack empty, FluidStack held) {
            this.container = container;
            this.empty = empty;
            this.held = held;
        }

        static FilledContainer of(net.minecraft.world.item.ItemStack stack) {
            var data = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry.mcc$registered(
                    legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack));
            var fluid = data == null ? FluidStack.EMPTY : toModern(data.fluid);
            if (fluid.isEmpty()) return null;
            var empty = data.emptyContainer == null ? null : data.emptyContainer.mcc$modern();
            return new FilledContainer(stack, empty == null ? net.minecraft.world.item.ItemStack.EMPTY : empty.copyWithCount(1), fluid);
        }

        @Override
        public net.minecraft.world.item.ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return held;
        }

        @Override
        public int getTankCapacity(int tank) {
            return held.getAmount();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack stack, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack stack, FluidAction action) {
            return FluidStack.isSameFluidSameComponents(stack, held) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int most, FluidAction action) {
            if (held.isEmpty() || most < held.getAmount() || container.getCount() != 1) return FluidStack.EMPTY;
            FluidStack out = held.copy();
            if (action.execute()) {
                held = FluidStack.EMPTY;
                container = empty;
            }
            return out;
        }
    }

    /** The NeoForge fluid handler of a legacy Forge {@code IFluidHandler} tile entity seen from {@code side} (public API adapter), or null. */
    public static net.neoforged.neoforge.fluids.capability.IFluidHandler forTile(Object legacy, Direction side) {
        var liquids = org.kylebeep.legacyconnector.v1_6_4.bridge.Liquids164.forTile(legacy, side);   // 1.5.2 / 1.6.4 ITankContainer
        if (liquids != null) return liquids;
        var early = org.kylebeep.legacyconnector.v1_6_4.bridge.Liquids125.forTile(legacy, side);   // 1.2.x ILiquidContainer
        if (early != null) return early;
        var tanks = org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.active() ? org.kylebeep.legacyconnector.v1_6_4.bridge.LiquidsBc32.forTile(legacy, side) : null;   // Forestry-era buildcraft.api.liquids.ITankContainer
        if (tanks != null) return tanks;
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidTank tank && !(legacy instanceof IFluidHandler)) return new TankHandler(tank);
        if (!(legacy instanceof IFluidHandler handler)) return null;
        ForgeDirection from = side == null ? ForgeDirection.UNKNOWN : ForgeDirection.getOrientation(side.get3DDataValue());
        return new TileHandler(handler, from);
    }

    /** A tile that is itself a Forge {@code IFluidTank} (and no IFluidHandler): one tank, every side. */
    private record TankHandler(legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidTank tank) implements net.neoforged.neoforge.fluids.capability.IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int i) {
            return toModern(tank.getFluid());
        }

        @Override
        public int getTankCapacity(int i) {
            return tank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int i, FluidStack stack) {
            var current = tank.getFluid();
            return legacyOf(stack.getFluid()) != null && (current == null || current.amount <= 0 || current.getFluid() == legacyOf(stack.getFluid()));
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            var legacy = fromModern(resource);
            return legacy == null ? 0 : org.kylebeep.legacyconnector.api.internal.BuiltinAdapters.clampTransfer(resource.getAmount(), tank.fill(legacy, action.execute()));
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            var current = tank.getFluid();
            if (current == null || current.amount <= 0 || toModern(current).getFluid() != resource.getFluid()) return FluidStack.EMPTY;
            return toModern(tank.drain(resource.getAmount(), action.execute()));
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return toModern(tank.drain(maxDrain, action.execute()));
        }
    }

    private record TileHandler(IFluidHandler tile, ForgeDirection from) implements net.neoforged.neoforge.fluids.capability.IFluidHandler {
        @Override
        public int getTanks() {
            FluidTankInfo[] info = Unsided1710.ask(from, tile::getTankInfo, found -> found != null && found.length > 0);
            return info == null ? 0 : info.length;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            FluidTankInfo[] info = Unsided1710.ask(from, tile::getTankInfo, found -> found != null && found.length > 0);
            return info == null || tank >= info.length ? FluidStack.EMPTY : toModern(info[tank].fluid);
        }

        @Override
        public int getTankCapacity(int tank) {
            FluidTankInfo[] info = Unsided1710.ask(from, tile::getTankInfo, found -> found != null && found.length > 0);
            return info == null || tank >= info.length ? 0 : info[tank].capacity;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            var legacy = legacyOf(stack.getFluid());
            return legacy != null && Unsided1710.may(from, d -> tile.canFill(d, legacy));
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            var legacy = fromModern(resource);
            if (legacy == null || !Unsided1710.may(from, d -> tile.canFill(d, legacy.getFluid()))) return 0;
            return org.kylebeep.legacyconnector.api.internal.BuiltinAdapters.clampTransfer(resource.getAmount(),
                    Unsided1710.amount(from, d -> tile.fill(d, legacy, action.execute())));
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            var legacy = fromModern(resource);
            if (legacy == null || !Unsided1710.may(from, d -> tile.canDrain(d, legacy.getFluid()))) return FluidStack.EMPTY;
            return toModern(Unsided1710.<legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack>ask(from, d -> tile.drain(d, legacy, action.execute()), out -> out != null && out.amount > 0));
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            FluidTankInfo[] info = Unsided1710.ask(from, tile::getTankInfo, found -> found != null && found.length > 0);
            if (info != null) {
                for (FluidTankInfo i : info) {
                    if (i.fluid != null && i.fluid.amount > 0 && Unsided1710.may(from, d -> tile.canDrain(d, i.fluid.getFluid()))) {
                        return toModern(Unsided1710.<legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack>ask(from, d -> tile.drain(d, maxDrain, action.execute()), out -> out != null && out.amount > 0));
                    }
                }
            }
            return FluidStack.EMPTY;
        }
    }

    private record ItemHandler(IFluidContainerItem item, ItemStack stack) implements IFluidHandlerItem {
        private legacyconnector.v1_7_10.net.minecraft.item.ItemStack legacy() {
            return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        }

        @Override
        public ItemStack getContainer() {
            return stack;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return toModern(item.getFluid(legacy()));
        }

        @Override
        public int getTankCapacity(int tank) {
            return item.getCapacity(legacy());
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack s) {
            return true;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            var legacy = fromModern(resource);
            if (legacy == null) return 0;
            var l = legacy();
            int filled = item.fill(l, legacy, action.execute());
            return org.kylebeep.legacyconnector.api.internal.BuiltinAdapters.clampTransfer(resource.getAmount(), filled);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidStack current = getFluidInTank(0);
            if (current.isEmpty() || !FluidStack.isSameFluidSameComponents(current, resource)) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            var l = legacy();
            var drained = item.drain(l, maxDrain, action.execute());
            return toModern(drained);
        }
    }

    // ------------------------------------------------------------------ the modern fluid objects

    private static final java.util.Set<String> REPORTED_TEXTURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The block atlas sprite for a legacy fluid's still or flowing icon. Mods set the icons in TextureStitchEvent.Post (Traincraft's diesel
     * and refined fuel read them off their fluid block), which may not have run (or may have named a sprite the atlas lacks): candidates are
     * tried in order, the fluid's own icon first, then the icons of its fluid block, and a sprite the atlas does not have is skipped
     * (JEI and Jade showed the missing texture).
     */
    private static ResourceLocation resolveTexture(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid legacy, boolean still) {
        java.util.List<legacyconnector.v1_7_10.net.minecraft.util.IIcon> icons = new java.util.ArrayList<>();
        try {
            icons.add(still ? legacy.getStillIcon() : legacy.getFlowingIcon());
            icons.add(legacy.getStillIcon());
            icons.add(legacy.getFlowingIcon());
            var block = legacy.getBlock();
            if (block != null) {
                icons.add(block.getIcon(still ? 1 : 2, 0));
                icons.add(block.getIcon(1, 0));
                icons.add(block.getIcon(2, 0));
            }
        } catch (RuntimeException | LinkageError e) {
            // a throwing icon lookup: the candidates found so far are used
        }
        ResourceLocation first = null;
        for (var icon : icons) {
            if (icon == null) continue;
            String modern = icon.mcc$modernName();
            if (modern == null || modern.equals("minecraft:missingno")) continue;
            // an atlas sprite's name already carries its folder (reactorcraft:blocks/fluid/sodium, legacyconnector:block/legacy_water_still,
            // an item's sprite for a liquid that is an item); only a bare legacy icon name gets the block folder (it was added twice:
            // reactorcraft:blocks/blocks/fluid/sodium)
            String path = modern.substring(modern.indexOf(':') + 1);
            ResourceLocation loc = path.startsWith("blocks/") || path.startsWith("block/") || path.startsWith("items/") && !modern.startsWith("minecraft:")
                    || path.startsWith("item/") ? ResourceLocation.parse(modern)
                    : ResourceLocation.parse(org.kylebeep.legacyconnector.v1_7_10.Assets1710.texture(modern, true));
            if (first == null) first = loc;
            if (inBlockAtlas(loc)) return loc;
        }
        if (REPORTED_TEXTURES.add(legacy.getName())) {
            LOG.warn("Legacy fluid {} has no usable {} sprite (icon {}); it shows the missing texture", legacy.getName(), still ? "still" : "flowing",
                    first == null ? "not set" : first);
        }
        return first != null ? first : ResourceLocation.parse("minecraft:missingno");
    }

    /** Whether the client's block atlas holds the sprite (true when the atlas cannot be asked yet). */
    private static boolean inBlockAtlas(ResourceLocation sprite) {
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.getModelManager() == null) return true;
            var atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
            if (atlas == null) return true;
            return atlas.getSprite(sprite) != atlas.getSprite(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation());
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    private static final class LegacyFluidType extends FluidType {
        private final String name;

        LegacyFluidType(String name, legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid legacy) {
            super(FluidType.Properties.create().descriptionId("fluid." + name.replace(':', '.'))
                    .density(legacy.getDensity()).temperature(legacy.getTemperature()).viscosity(legacy.getViscosity())
                    .lightLevel(Math.max(0, Math.min(15, legacy.getLuminosity()))).canSwim(false).canDrown(false).supportsBoating(false));
            this.name = name;
        }

        // what a legacy script set on the legacy fluid after it was built (core/scripts/ScriptLegacyProperties): every reading asks it
        @Override
        public int getTemperature() {
            var legacy = FluidRegistry.getFluid(name);
            return legacy == null ? super.getTemperature() : legacy.getTemperature();
        }

        @Override
        public int getDensity() {
            var legacy = FluidRegistry.getFluid(name);
            return legacy == null ? super.getDensity() : legacy.getDensity();
        }

        @Override
        public int getViscosity() {
            var legacy = FluidRegistry.getFluid(name);
            return legacy == null ? super.getViscosity() : Math.max(1, legacy.getViscosity());
        }

        @Override
        public net.minecraft.network.chat.Component getDescription(FluidStack stack) {
            var legacy = FluidRegistry.getFluid(name);
            String text = legacy == null ? name : legacy.getLocalizedName();
            return net.minecraft.network.chat.Component.literal(text);
        }

        @Override
        public net.minecraft.network.chat.Component getDescription() {
            return getDescription(FluidStack.EMPTY);
        }

        @Override
        public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            consumer.accept(new IClientFluidTypeExtensions() {
                private ResourceLocation texture(boolean still) {
                    var legacy = FluidRegistry.getFluid(name);
                    return legacy == null ? ResourceLocation.parse("minecraft:missingno") : resolveTexture(legacy, still);
                }

                @Override
                public ResourceLocation getStillTexture() {
                    return texture(true);
                }

                @Override
                public ResourceLocation getFlowingTexture() {
                    return texture(false);
                }
            });
        }
    }

    /** A source-only fluid that exists for stacks and tanks; the world holds the legacy fluid block instead. */
    private static final class LegacyModernFluid extends Fluid {
        private final FluidType type;

        LegacyModernFluid(FluidType type) {
            this.type = type;
        }

        @Override
        public FluidType getFluidType() {
            return type;
        }

        private net.minecraft.world.item.Item bucket;

        /** The bucket the mod registered for the fluid with Forge's container registry (buckets come after the fluids, so it is looked up when asked). */
        @Override
        public net.minecraft.world.item.Item getBucket() {
            var known = bucket;
            if (known != null) return known;
            try {
                var stack = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry.mcc$bucketOf(((LegacyFluidType) type).name);
                var modern = stack == null ? null : stack.mcc$modern();
                if (modern == null || modern.isEmpty()) return Items.AIR;
                return bucket = modern.getItem();
            } catch (RuntimeException | LinkageError e) {
                return Items.AIR;
            }
        }

        @Override
        protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid fluid, Direction direction) {
            return true;
        }

        @Override
        protected Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) {
            return Vec3.ZERO;
        }

        @Override
        public int getTickDelay(net.minecraft.world.level.LevelReader level) {
            return 0;
        }

        @Override
        protected float getExplosionResistance() {
            return 0;
        }

        @Override
        public float getHeight(FluidState state, BlockGetter level, BlockPos pos) {
            return 1;
        }

        @Override
        public float getOwnHeight(FluidState state) {
            return 1;
        }

        @Override
        protected BlockState createLegacyBlock(FluidState state) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public VoxelShape getShape(FluidState state, BlockGetter level, BlockPos pos) {
            return Shapes.empty();
        }
    }
}
