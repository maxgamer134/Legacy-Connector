package org.kylebeep.legacyconnector.compat.forestry.housing;

import com.mojang.authlib.GameProfile;
import forestry.api.core.HumidityType;
import forestry.api.core.IErrorLogic;
import forestry.api.core.TemperatureType;
import forestry.api.core.genetics.IGenome;
import forestry.api.core.genetics.IMutation;
import forestry.api.apiculture.genetics.IBeeSpecies;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousingInventory;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeListener;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeModifier;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeekeepingLogic;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeHousingBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeHousingInventoryBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeListenerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeModifierBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeekeepingLogicBase;
import org.kylebeep.legacyconnector.compat.forestry.genetics.ModernGenomes;
import org.kylebeep.legacyconnector.compat.forestry.genetics.OwnPollen;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes;

/**
 * Bee housings across the two APIs. A legacy mod's housing (Gendustry's industrial apiary) gets a modern view so modern Forestry's beekeeping
 * logic runs it; a modern housing gets a legacy view when modern logic calls a legacy mod's effect, jubilance, modifier or listener.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class Housings {
    private Housings() {}

    /** The views in use. A view knows its housing, so it is held weakly as well: else neither would ever go. */
    private static final Map<Object, WeakReference<forestry.api.apiculture.IBeeHousing>> MODERN = new WeakHashMap<>();
    private static final Map<Object, WeakReference<IBeeHousing>> LEGACY = new WeakHashMap<>();

    private static <V> V view(Map<Object, WeakReference<V>> views, Object of, Supplier<V> make) {
        synchronized (views) {
            WeakReference<V> known = views.get(of);
            V view = known == null ? null : known.get();
            if (view == null) views.put(of, new WeakReference<>(view = make.get()));
            return view;
        }
    }

    public static forestry.api.apiculture.IBeeHousing modern(IBeeHousing legacy) {
        if (legacy == null) return null;
        if (legacy instanceof LegacyView v) return v.modern;
        if (legacy instanceof HousingTile tile) return tile.modern();
        return view(MODERN, legacy, () -> new ModernView(legacy));
    }

    public static IBeeHousing legacy(forestry.api.apiculture.IBeeHousing modern) {
        if (modern == null) return null;
        if (modern instanceof ModernView v) return v.legacy;
        return view(LEGACY, modern, () -> new LegacyView(modern));
    }

    /** What houses bees at a place, a legacy mod's own housing included (an alveary's place is that of one of its blocks, which answer for all); else null. */
    public static forestry.api.apiculture.IBeeHousing at(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof forestry.api.apiculture.IBeeHousing housing) return housing;
        World world = World.mcc$wrap(level);
        return world != null && world.getTileEntity(pos.getX(), pos.getY(), pos.getZ()) instanceof IBeeHousing own ? modern(own) : null;
    }

    /** A modern climate at a place for legacy code. */
    public static legacyconnector.v1_7_10.forestry.api.core.IClimateProvider legacy(forestry.api.core.climate.IClimateProvider modern, World world, BlockPos pos) {
        return new org.kylebeep.legacyconnector.compat.forestry.PlaceClimate(world.getBiomeGenForCoords(pos.getX(), pos.getZ()),
                EnumTemperature.valueOf(modern.temperature().name()), EnumHumidity.valueOf(modern.humidity().name()));
    }

    static HolderLookup.Provider registries() {
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        return s != null ? s.registryAccess() : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    static TemperatureType modern(EnumTemperature t) {
        return t == null || t == EnumTemperature.NONE ? TemperatureType.NORMAL : TemperatureType.valueOf(t.name());
    }

    static HumidityType modern(EnumHumidity h) {
        return h == null ? HumidityType.NORMAL : HumidityType.valueOf(h.name());
    }

    static net.minecraft.world.item.ItemStack modern(ItemStack s) {
        net.minecraft.world.item.ItemStack m = s == null ? null : s.mcc$modern();
        return m == null ? net.minecraft.world.item.ItemStack.EMPTY : m;
    }

    static ItemStack legacy(net.minecraft.world.item.ItemStack s) {
        return s == null || s.isEmpty() ? null : ItemStack.mcc$wrap(s);
    }

    // ---- legacy housing, modern view ----

    static final class ModernView implements forestry.api.apiculture.IBeeHousing {
        final IBeeHousing legacy;
        private final forestry.api.apiculture.IBeeHousingInventory inventory;

        ModernView(IBeeHousing legacy) {
            this.legacy = legacy;
            this.inventory = new forestry.api.apiculture.IBeeHousingInventory() {
                @Override public net.minecraft.world.item.ItemStack getQueen() { IBeeHousingInventory i = legacy.getBeeInventory(); return i == null ? net.minecraft.world.item.ItemStack.EMPTY : modern(i.getQueen()); }
                @Override public net.minecraft.world.item.ItemStack getDrone() { IBeeHousingInventory i = legacy.getBeeInventory(); return i == null ? net.minecraft.world.item.ItemStack.EMPTY : modern(i.getDrone()); }
                @Override public void setQueen(net.minecraft.world.item.ItemStack s) { IBeeHousingInventory i = legacy.getBeeInventory(); if (i != null) i.setQueen(legacy(s)); }
                @Override public void setDrone(net.minecraft.world.item.ItemStack s) { IBeeHousingInventory i = legacy.getBeeInventory(); if (i != null) i.setDrone(legacy(s)); }

                @Override
                public boolean addProduct(net.minecraft.world.item.ItemStack product, boolean all) {
                    IBeeHousingInventory i = legacy.getBeeInventory();
                    ItemStack l = legacy(product.copy());
                    if (i == null || l == null) return false;
                    boolean done = i.addProduct(l, all);
                    // a legacy inventory takes what fits out of the stack it was given (stackSize--): carry that back
                    product.setCount(done ? 0 : Math.max(0, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(l)));
                    return done;
                }
            };
        }

        @Override
        public Iterable<forestry.api.apiculture.IBeeModifier> getBeeModifiers() {
            List<forestry.api.apiculture.IBeeModifier> out = new ArrayList<>();
            Iterable it = legacy.getBeeModifiers();
            if (it != null) for (Object m : it) if (m instanceof IBeeModifier lm) out.add(modernModifier(lm));
            return out;
        }

        @Override
        public Iterable<forestry.api.apiculture.IBeeListener> getBeeListeners() {
            List<forestry.api.apiculture.IBeeListener> out = new ArrayList<>();
            Iterable it = legacy.getBeeListeners();
            if (it != null) for (Object l : it) if (l instanceof IBeeListener ll) out.add(modernListener(ll));
            return out;
        }

        @Override public forestry.api.apiculture.IBeeHousingInventory getBeeInventory() { return inventory; }

        @Override
        public forestry.api.apiculture.IBeekeepingLogic getBeekeepingLogic() {
            IBeekeepingLogic l = legacy.getBeekeepingLogic();
            return l instanceof LegacyLogic ll ? ll.modern : null;
        }

        @Override public int getBlockLightValue() { return legacy.getBlockLightValue(); }
        @Override public boolean canBlockSeeTheSky() { return legacy.canBlockSeeTheSky(); }

        @Override
        public boolean isRaining() {
            World w = legacy.getWorld();
            ChunkCoordinates c = legacy.getCoordinates();
            Level level = w == null ? null : w.mcc$levelObject();
            return level != null && level.isRainingAt(new BlockPos(c.posX, c.posY + 1, c.posZ));
        }

        @Override public GameProfile getOwner() { return legacy.getOwner(); }

        @Override
        public net.minecraft.world.phys.Vec3 getBeeFXCoordinates() {
            Vec3 v = legacy.getBeeFXCoordinates();
            if (v != null) return new net.minecraft.world.phys.Vec3(v.xCoord, v.yCoord, v.zCoord);
            ChunkCoordinates c = legacy.getCoordinates();
            return new net.minecraft.world.phys.Vec3(c.posX + 0.5, c.posY + 0.5, c.posZ + 0.5);
        }

        @Override public IErrorLogic getErrorLogic() { return Errors.modern(legacy.getErrorLogic()); }
        @Override public TemperatureType temperature() { return modern(legacy.getTemperature()); }
        @Override public HumidityType humidity() { return modern(legacy.getHumidity()); }

        @Override
        public Holder<Biome> getBiome() {
            Level level = getLevel();
            BiomeGenBase b = legacy.getBiome();
            if (level != null && b != null) {
                var holder = level.registryAccess().registryOrThrow(Registries.BIOME).getHolder(ResourceKey.create(Registries.BIOME, b.mcc$modernId()));
                if (holder.isPresent()) return holder.get();
            }
            return level == null ? null : level.getBiome(getBlockPos());
        }

        @Override
        public BlockPos getBlockPos() {
            ChunkCoordinates c = legacy.getCoordinates();
            return new BlockPos(c.posX, c.posY, c.posZ);
        }

        @Override
        public Level getLevel() {
            World w = legacy.getWorld();
            return w == null ? null : w.mcc$levelObject();
        }
    }

    // ---- modern housing, legacy view ----

    static final class LegacyView extends IBeeHousingBase {
        final forestry.api.apiculture.IBeeHousing modern;

        LegacyView(forestry.api.apiculture.IBeeHousing modern) {
            this.modern = modern;
        }

        @Override
        public Iterable getBeeModifiers() {
            List out = new ArrayList();
            for (forestry.api.apiculture.IBeeModifier m : modern.getBeeModifiers()) out.add(legacyModifier(m));
            return out;
        }

        @Override
        public Iterable getBeeListeners() {
            List out = new ArrayList();
            for (forestry.api.apiculture.IBeeListener l : modern.getBeeListeners()) out.add(legacyListener(l));
            return out;
        }

        @Override
        public IBeeHousingInventory getBeeInventory() {
            forestry.api.apiculture.IBeeHousingInventory inv = modern.getBeeInventory();
            return new IBeeHousingInventoryBase() {
                @Override public ItemStack getQueen() { return legacy(inv.getQueen()); }
                @Override public ItemStack getDrone() { return legacy(inv.getDrone()); }
                @Override public void setQueen(ItemStack s) { inv.setQueen(modern(s)); }
                @Override public void setDrone(ItemStack s) { inv.setDrone(modern(s)); }
                @Override public boolean addProduct(ItemStack s, boolean all) { return s != null && inv.addProduct(modern(s), all); }
            };
        }

        @Override
        public IBeekeepingLogic getBeekeepingLogic() {
            forestry.api.apiculture.IBeekeepingLogic l = modern.getBeekeepingLogic();
            return l == null ? null : new LegacyLogic(l);
        }

        @Override public int getBlockLightValue() { return modern.getBlockLightValue(); }
        @Override public boolean canBlockSeeTheSky() { return modern.canBlockSeeTheSky(); }
        @Override public World getWorld() { return modern.getLevel() == null ? null : World.mcc$wrap(modern.getLevel()); }
        @Override public GameProfile getOwner() { return modern.getOwner(); }

        @Override
        public Vec3 getBeeFXCoordinates() {
            net.minecraft.world.phys.Vec3 v = modern.getBeeFXCoordinates();
            return Vec3.createVectorHelper(v.x, v.y, v.z);
        }

        @Override
        public ChunkCoordinates getCoordinates() {
            BlockPos p = modern.getBlockPos();
            return new ChunkCoordinates(p.getX(), p.getY(), p.getZ());
        }

        @Override
        public BiomeGenBase getBiome() {
            Holder<Biome> h = modern.getBiome();
            return h == null ? null : h.unwrapKey().map(k -> LegacyBiomes.byModernId(k.location())).orElse(null);
        }

        @Override public EnumTemperature getTemperature() { return EnumTemperature.valueOf(modern.temperature().name()); }
        @Override public EnumHumidity getHumidity() { return EnumHumidity.valueOf(modern.humidity().name()); }
        @Override public legacyconnector.v1_7_10.forestry.api.core.IErrorLogic getErrorLogic() { return Errors.legacy(modern.getErrorLogic()); }
    }

    // ---- modifiers: factors in both, 1 for "no change"; lifespan against aging is BeeLife's (Forestry 4's BeeHousingModifier multiplies them all, production too) ----

    private static final Vec3i PROBE = new Vec3i(1000, 1000, 1000);

    public static forestry.api.apiculture.IBeeModifier modernModifier(IBeeModifier legacy) {
        if (legacy instanceof LegacyModifier l) return l.modern;
        return new forestry.api.apiculture.IBeeModifier() {
            @Override
            public Vec3i modifyTerritory(IGenome genome, Vec3i current) {
                float f = legacy.getTerritoryModifier(lg(genome), 1.0f);
                if (f == 1) return current;
                if (f <= 0) return Vec3i.ZERO;
                return ModernGenomes.territory(Math.max(1, Math.round(current.getX() * f)), Math.max(1, Math.round(current.getY() * f)), Math.max(1, Math.round(current.getZ() * f)));
            }

            @Override
            public float modifyMutationChance(IGenome genome, IGenome mate, IMutation<IBeeSpecies> mutation, float current) {
                return current * legacy.getMutationModifier(lg(genome), lg(mate), 1.0f);
            }

            @Override public float modifyAging(IGenome genome, IGenome mate, float current) { return BeeLife.aging(current, legacy.getLifespanModifier(lg(genome), lg(mate), 1.0f)); }
            @Override public float modifyProductionSpeed(IGenome genome, float current) { return current * legacy.getProductionModifier(lg(genome), 1.0f); }
            @Override public float modifyPollination(IGenome genome, float current) { return current * legacy.getFloweringModifier(lg(genome), 1.0f); }
            @Override public float modifyGeneticDecay(IGenome genome, float current) { return current * legacy.getGeneticDecay(lg(genome), 1.0f); }
            @Override public boolean isSealed() { return legacy.isSealed(); }
            @Override public boolean isAlwaysActive(IGenome genome) { return legacy.isSelfLighted(); }
            @Override public boolean isSunlightSimulated() { return legacy.isSunlightSimulated(); }
            @Override public boolean isHellish() { return legacy.isHellish(); }
        };
    }

    static IBeeGenome lg(IGenome g) {
        return g == null ? null : ModernGenomes.toLegacyGenome(g);
    }

    static IGenome mg(IBeeGenome g) {
        return g == null ? null : ModernGenomes.toModernGenome(g);
    }

    static final class LegacyModifier extends IBeeModifierBase {
        final forestry.api.apiculture.IBeeModifier modern;

        LegacyModifier(forestry.api.apiculture.IBeeModifier modern) {
            this.modern = modern;
        }

        @Override public float getTerritoryModifier(IBeeGenome g, float cur) { return cur * modern.modifyTerritory(mg(g), PROBE).getX() / 1000f; }
        @Override public float getMutationModifier(IBeeGenome g, IBeeGenome mate, float cur) { return cur * modern.modifyMutationChance(mg(g), mg(mate), null, 1.0f); }
        @Override public float getLifespanModifier(IBeeGenome g, IBeeGenome mate, float cur) { return BeeLife.lifespan(cur, modern.modifyAging(mg(g), mg(mate), 1.0f)); }
        @Override public float getProductionModifier(IBeeGenome g, float cur) { return cur * modern.modifyProductionSpeed(mg(g), 1.0f); }
        @Override public float getFloweringModifier(IBeeGenome g, float cur) { return cur * modern.modifyPollination(mg(g), 1.0f); }
        @Override public float getGeneticDecay(IBeeGenome g, float cur) { return cur * modern.modifyGeneticDecay(mg(g), 1.0f); }
        @Override public boolean isSealed() { return modern.isSealed(); }
        @Override public boolean isSelfLighted() { return false; }
        @Override public boolean isSelfUnlighted() { return false; }
        @Override public boolean isSunlightSimulated() { return modern.isSunlightSimulated(); }
        @Override public boolean isHellish() { return modern.isHellish(); }
    }

    public static IBeeModifier legacyModifier(forestry.api.apiculture.IBeeModifier modern) {
        return modern == null ? null : new LegacyModifier(modern);
    }

    // ---- listeners ----

    public static forestry.api.apiculture.IBeeListener modernListener(IBeeListener legacy) {
        if (legacy instanceof LegacyListener l) return l.modern;
        return new forestry.api.apiculture.IBeeListener() {
            @Override public void wearOutEquipment(int amount) { legacy.wearOutEquipment(amount); }
            @Override public void onQueenDeath() { legacy.onQueenDeath(); }

            @Override
            public boolean onPollenRetrieved(forestry.api.core.genetics.pollen.IPollen<?> pollen) {
                IIndividual known = OwnPollen.legacy(pollen);
                return known != null && legacy.onPollenRetrieved(known);
            }
        };
    }

    static final class LegacyListener extends IBeeListenerBase {
        final forestry.api.apiculture.IBeeListener modern;

        LegacyListener(forestry.api.apiculture.IBeeListener modern) {
            this.modern = modern;
        }

        @Override public void wearOutEquipment(int amount) { modern.wearOutEquipment(amount); }
        @Override public void onQueenDeath() { modern.onQueenDeath(); }
        @Override public boolean onPollenRetrieved(IIndividual pollen) { return pollen != null && modern.onPollenRetrieved(new OwnPollen(pollen)); }
    }

    public static IBeeListener legacyListener(forestry.api.apiculture.IBeeListener modern) {
        return modern == null ? null : new LegacyListener(modern);
    }

    // ---- beekeeping logic: modern Forestry's, behind the legacy interface ----

    public static final class LegacyLogic extends IBeekeepingLogicBase {
        final forestry.api.apiculture.IBeekeepingLogic modern;

        public LegacyLogic(forestry.api.apiculture.IBeekeepingLogic modern) {
            this.modern = modern;
        }

        public forestry.api.apiculture.IBeekeepingLogic modern() {
            return modern;
        }

        @Override public boolean canWork() { return modern.canWork(); }
        @Override public void doWork() { modern.doWork(); }
        @Override public void syncToClient() { modern.syncToClient(); }

        @Override
        public void syncToClient(EntityPlayerMP player) {
            ServerPlayer p = player == null ? null : player.mcc$serverPlayer();
            if (p != null) modern.syncToClient(p);
        }

        @Override public int getBeeProgressPercent() { return modern.getBeeProgressPercent(); }
        @Override public boolean canDoBeeFX() { return modern.canDoBeeFX(); }
        @Override public void doBeeFX() { modern.doBeeFX(); }

        @Override
        public void writeToNBT(NBTTagCompound nbt) {
            CompoundTag tag = nbt.mcc$modern();
            modern.write(tag, registries());
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            modern.read(nbt.mcc$modern(), registries());
        }
    }
}
