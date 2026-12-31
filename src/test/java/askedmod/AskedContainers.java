package askedmod;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerWorkbench;

/** A mod's workbench containers: one that keeps the game's {@code canInteractWith}, one with its own. Only their classes are looked at. */
public final class AskedContainers {
    private AskedContainers() {}

    public static class Kept extends ContainerWorkbench {
        public Kept() {
            super((EntityPlayer) null, null, null);
        }
    }

    public static class Own extends Kept {
        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    public static class AboveOwn extends Own {}
}
