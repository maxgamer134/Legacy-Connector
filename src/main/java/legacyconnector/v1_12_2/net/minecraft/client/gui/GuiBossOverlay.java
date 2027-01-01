package legacyconnector.v1_12_2.net.minecraft.client.gui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** The boss bars on the HUD ({@code ingameGUI.getBossOverlay()}): a view of the game's boss overlay. */
public class GuiBossOverlay extends Gui {
    public static final GuiBossOverlay mcc$INSTANCE = new GuiBossOverlay(null);

    /** Phantom: the shown boss bars by id. */
    @Deprecated
    public Map<UUID, BossInfoClient> mapBossInfos;

    public GuiBossOverlay(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc) {
    }

    private static net.minecraft.client.gui.components.BossHealthOverlay modern() {
        return net.minecraft.client.Minecraft.getInstance().gui.getBossOverlay();
    }

    /** A live view of the game's bars: what a mod takes out is not drawn until it puts it back. */
    public static Map<UUID, BossInfoClient> mcc$get$mapBossInfos(GuiBossOverlay o) {
        return mcc$barsOver(GuiBossOverlay::mcc$events);
    }

    /** The view over the game's own table of bars. */
    static Map<UUID, BossInfoClient> mcc$barsOver(java.util.function.Supplier<Map<UUID, net.minecraft.client.gui.components.LerpingBossEvent>> events) {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> {
            Map<UUID, BossInfoClient> out = new LinkedHashMap<>();
            events.get().forEach((id, e) -> out.put(id, BossInfoClient.mcc$of(e)));
            return out;
        }, (id, bar) -> {
            if (bar != null && bar.mcc$modern() instanceof net.minecraft.client.gui.components.LerpingBossEvent shown) events.get().put(id, shown);
        }, id -> events.get().remove(id));
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, net.minecraft.client.gui.components.LerpingBossEvent> mcc$events() {
        try {
            var f = net.minecraft.client.gui.components.BossHealthOverlay.class.getDeclaredField("events");
            f.setAccessible(true);
            return (Map<UUID, net.minecraft.client.gui.components.LerpingBossEvent>) f.get(modern());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return new LinkedHashMap<>(); // no client
        }
    }

    /** Draws the bars at the top of the screen, as the game's HUD does. */
    public void renderBossHealth() {
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui != null) modern().render(gui);
    }

    public boolean shouldPlayEndBossMusic() {
        return modern().shouldPlayMusic();
    }

    public boolean shouldDarkenSky() {
        return modern().shouldDarkenScreen();
    }

    public boolean shouldCreateFog() {
        return modern().shouldCreateWorldFog();
    }

    public void clearBossInfos() {
        modern().reset();
    }
}
