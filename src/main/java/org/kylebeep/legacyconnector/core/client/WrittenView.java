package org.kylebeep.legacyconnector.core.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.client.WrittenOption;

/**
 * The mouse sensitivity and the field of view an old mod wrote into the options' fields. Until 1.18.2 they were plain numbers the game used as they were: a
 * sensitivity of -1/3 makes the factor of a mouse movement zero (a player held still), a field of view of 17.5 is a scope. Today's options answer such a
 * value with their default, which lost the player's setting as well. The option keeps the player's value and the view uses the written one.
 */
public final class WrittenView {
    private static final WrittenOption<Double> SENSITIVITY = new WrittenOption<>(), FOV = new WrittenOption<>();
    private static boolean listening;

    private WrittenView() {}

    /** The sensitivity of this turn or tick while the option is {@code option}. */
    public static double sensitivity(double option) {
        return SENSITIVITY.read(option);
    }

    public static double fov(int option) {
        return FOV.read((double) option);
    }

    /** True: the option itself takes the value. Otherwise it is kept here while the option stays {@code option}. */
    static boolean sensitivity(double value, double option) {
        return keep(SENSITIVITY, value, option, value >= 0.0D && value <= 1.0D);
    }

    static boolean fov(double value, int option) {
        return keep(FOV, value, option, value >= 30.0D && value <= 110.0D && value == Math.rint(value));
    }

    private static boolean keep(WrittenOption<Double> written, double value, double option, boolean fits) {
        if (!fits && !Double.isFinite(value)) return false;
        written.write(fits ? option : value, option);
        if (fits) return true;
        if (!listening) {
            listening = true;
            // before the other listeners, which change what the game starts with
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WrittenView::onTurn);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WrittenView::onFov);
        }
        return false;
    }

    static void onTurn(CalculatePlayerTurnEvent event) {
        event.setMouseSensitivity(sensitivity(event.getMouseSensitivity()));
    }

    /** The old option was the first factor of the angle, before sprinting, dying and water: what the event has is that many times too wide or narrow. */
    private static void onFov(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov()) event.setFOV(angle(event.getFOV(), net.minecraft.client.Minecraft.getInstance().options.fov().get()));
    }

    static double angle(double angle, int option) {
        double written = fov(option);
        return written == option ? angle : angle * written / option;
    }
}
