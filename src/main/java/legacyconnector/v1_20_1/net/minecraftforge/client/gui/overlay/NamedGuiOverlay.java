package legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay;

import net.minecraft.resources.Identifier;

/** An overlay with its id: Forge's for a vanilla overlay ({@code VanillaGuiOverlay.id()}), the NeoForge layer it is registered under for a mod's. */
public record NamedGuiOverlay(Identifier id, IGuiOverlay overlay) {
}
