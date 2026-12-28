package legacyconnector.v1_20_1.net.minecraftforge.client.event;

import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.ForgeGui;
import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** Forge 1.20.1's overlay registration event (mod bus); posted to each legacy mod from NeoForge's {@code RegisterGuiLayersEvent}, which it forwards to. */
public class RegisterGuiOverlaysEvent extends Event implements IModBusEvent {
    private final RegisterGuiLayersEvent delegate;
    private final String namespace;

    public RegisterGuiOverlaysEvent(RegisterGuiLayersEvent delegate, String namespace) {
        this.delegate = delegate;
        this.namespace = namespace;
    }

    private Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(namespace != null ? namespace : legacyconnector.v1_20_1.ForgeApiTail1201.activeNamespace(net.neoforged.fml.ModLoadingContext.get()), name);
    }

    private static final java.util.Set<Identifier> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Forge 1.20.1's ForgeGui rendered each overlay in a try/catch ("Error rendering overlay"): one that throws loses that frame, the game goes on. */
    static LayeredDraw.Layer layer(Identifier id, IGuiOverlay overlay) {
        return (graphics, delta) -> {
            if (!org.kylebeep.legacyconnector.core.client.HudShown.now()) return;
            Minecraft mc = Minecraft.getInstance();
            try {
                overlay.render(ForgeGui.mcc$instance(), graphics, delta.getGameTimeDeltaPartialTick(false), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            } catch (Exception e) {
                if (FAILED.add(id)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Overlay").error("Error rendering overlay '{}' (logged once; Forge 1.20.1 skipped a failing overlay the same way)", id, e);
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR, id.getNamespace(), "overlay " + id, e.toString());
            } finally {
                ForgeGui.mcc$flush();
            }
        };
    }

    /** The id of a new overlay, recorded for {@code GuiOverlayManager.findOverlay}. */
    private Identifier named(String name, IGuiOverlay overlay) {
        Identifier id = id(name);
        legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.GuiOverlayManager.mcc$registered(id, overlay);
        return id;
    }

    /** The layer to order against: a vanilla overlay's id is Forge's, its layer has NeoForge's; every other id is a layer already. */
    static Identifier layerOf(Identifier other) {
        var vanilla = legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.mcc$byId(other);
        return vanilla != null ? vanilla.mcc$layer() : other;
    }

    public void registerBelowAll(String name, IGuiOverlay overlay) {
        Identifier id = named(name, overlay);
        delegate.registerBelowAll(id, layer(id, overlay));
    }

    public void registerBelow(Identifier other, String name, IGuiOverlay overlay) {
        Identifier id = named(name, overlay);
        delegate.registerBelow(layerOf(other), id, layer(id, overlay));
    }

    public void registerAbove(Identifier other, String name, IGuiOverlay overlay) {
        Identifier id = named(name, overlay);
        delegate.registerAbove(layerOf(other), id, layer(id, overlay));
    }

    public void registerAboveAll(String name, IGuiOverlay overlay) {
        Identifier id = named(name, overlay);
        delegate.registerAboveAll(id, layer(id, overlay));
    }
}
