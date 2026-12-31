package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IBlockDisplayOverride;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IElementFactory;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IEntityDisplayOverride;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IOverlayRenderer;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IOverlayStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfig;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfigProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoEntityProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ITheOneProbe;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.OverlayStyle;

/**
 * The probe the mods talk to. It only collects what they register (providers, display overrides, config providers, element factories); the Jade
 * bridge ({@code compat.top.TopBridge1122}) runs them on the server when the player looks at a legacy block or entity.
 */
public class TheOneProbeImp implements ITheOneProbe {
    /** What a mod registered and who registered it (the mod id of the active IMC message or legacy mod; {@code ?} when unknown). */
    public record Entry<T>(T value, String owner) {}

    private static final ThreadLocal<String> OWNER = ThreadLocal.withInitial(() -> "?");

    private final List<Entry<IProbeInfoProvider>> providers = new CopyOnWriteArrayList<>();
    private final List<Entry<IProbeInfoEntityProvider>> entityProviders = new CopyOnWriteArrayList<>();
    private final List<Entry<IProbeConfigProvider>> configProviders = new CopyOnWriteArrayList<>();
    private final List<Entry<IBlockDisplayOverride>> blockOverrides = new CopyOnWriteArrayList<>();
    private final List<Entry<IEntityDisplayOverride>> entityOverrides = new CopyOnWriteArrayList<>();
    private final List<IElementFactory> factories = new ArrayList<>();

    private static String owner() {
        String o = OWNER.get();
        if ("?".equals(o)) {
            var active = org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122.active();
            if (active != null) return active.getModId();
        }
        return o;
    }

    /** Names the mod the registrations that follow belong to (the sender of the IMC message being processed). */
    public static void mcc$owner(String owner) {
        OWNER.set(owner == null ? "?" : owner);
    }

    /** Runs a function the mods named in {@code sendFunctionMessage("theoneprobe", "getTheOneProbe", ...)} with this probe. */
    public void mcc$apply(Function<ITheOneProbe, Void> function, String owner) {
        mcc$owner(owner);
        try {
            function.apply(this);
        } finally {
            mcc$owner(null);
        }
    }

    /** A provider takes the place of the one that has its id. */
    private static <T> void add(List<Entry<T>> list, T provider, Function<T, String> id) {
        String own = id.apply(provider);
        Entry<T> entry = new Entry<>(provider, owner());
        for (int i = 0; own != null && i < list.size(); i++) {
            if (!own.equals(id.apply(list.get(i).value()))) continue;
            list.set(i, entry);
            return;
        }
        list.add(entry);
    }

    @Override
    public void registerProvider(IProbeInfoProvider provider) {
        if (provider != null) add(providers, provider, IProbeInfoProvider::getID);
    }

    @Override
    public void registerEntityProvider(IProbeInfoEntityProvider provider) {
        if (provider != null) add(entityProviders, provider, IProbeInfoEntityProvider::getID);
    }

    @Override
    public synchronized int registerElementFactory(IElementFactory factory) {
        factories.add(factory);
        return factories.size() - 1 + 100; // TOP's own element ids are below 100
    }

    @Override
    public synchronized IElementFactory getElementFactory(int id) {
        int i = id - 100;
        return i >= 0 && i < factories.size() ? factories.get(i) : null;
    }

    @Override
    public IOverlayRenderer getOverlayRenderer() {
        return new IOverlayRenderer() {
            @Override
            public IOverlayStyle createDefaultStyle() {
                return new OverlayStyle();
            }

            @Override
            public IProbeInfo createProbeInfo() {
                return new ProbeInfo();
            }

            @Override
            public void render(IOverlayStyle style, IProbeInfo probeInfo) {
                // the overlay is Jade's tooltip
            }
        };
    }

    @Override
    public IProbeConfig createProbeConfig() {
        return legacyconnector.v1_12_2.mcjty.theoneprobe.config.Config.getDefaultConfig().copy();
    }

    @Override
    public void registerProbeConfigProvider(IProbeConfigProvider provider) {
        if (provider != null) configProviders.add(new Entry<>(provider, owner()));
    }

    @Override
    public void registerBlockDisplayOverride(IBlockDisplayOverride override) {
        if (override != null) blockOverrides.add(new Entry<>(override, owner()));
    }

    @Override
    public void registerEntityDisplayOverride(IEntityDisplayOverride override) {
        if (override != null) entityOverrides.add(new Entry<>(override, owner()));
    }

    public List<Entry<IProbeInfoProvider>> mcc$providers() {
        return providers;
    }

    public List<Entry<IProbeInfoEntityProvider>> mcc$entityProviders() {
        return entityProviders;
    }

    public List<Entry<IProbeConfigProvider>> mcc$configProviders() {
        return configProviders;
    }

    public List<Entry<IBlockDisplayOverride>> mcc$blockOverrides() {
        return blockOverrides;
    }

    public List<Entry<IEntityDisplayOverride>> mcc$entityOverrides() {
        return entityOverrides;
    }

    public boolean mcc$isEmpty() {
        return providers.isEmpty() && entityProviders.isEmpty() && blockOverrides.isEmpty() && entityOverrides.isEmpty();
    }
}
