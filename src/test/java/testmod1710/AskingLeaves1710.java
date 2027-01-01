package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** A mod's leaves without a graphics flag of their own: whether they are opaque, and so their icon, is what the game's leaves answer. */
public class AskingLeaves1710 extends BlockLeaves {
    private final IIcon holes = icon("holes"), solid = icon("solid");

    @Override
    public boolean isOpaqueCube() {
        return Blocks.leaves.isOpaqueCube();
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return isOpaqueCube() ? solid : holes;
    }

    private static IIcon icon(String name) {
        return (IIcon) java.lang.reflect.Proxy.newProxyInstance(IIcon.class.getClassLoader(), new Class<?>[] {IIcon.class}, (self, method, args) ->
                method.getName().equals("equals") ? (Object) (self == args[0]) : method.getName().equals("hashCode") ? (Object) 1
                        : method.getReturnType() == String.class ? name : null);
    }
}
