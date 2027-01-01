package legacyconnector.v1_12_2.net.minecraftforge.common.property;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that sorts its block's properties by their interface (a cable: which sides are connected) finds the adapter among the unlisted ones. */
class UnlistedAdapter1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void anAdapterIsAnUnlistedPropertyOnly() {
        IUnlistedProperty<Boolean> connected = Properties.toUnlisted(PropertyBool.create("connect-north"));
        List<IProperty<?>> listed = new ArrayList<>();
        List<IUnlistedProperty<?>> unlisted = new ArrayList<>();
        for (Object property : new Object[] {connected, PropertyBool.create("lit")}) {
            if (property instanceof IProperty<?> p) listed.add(p);
            else unlisted.add((IUnlistedProperty<?>) property);
        }
        var container = new ExtendedBlockState(new Block(Material.GLASS), listed.toArray(new IProperty<?>[0]), unlisted.toArray(new IUnlistedProperty<?>[0]));
        assertEquals(2, container.getValidStates().size());
        var state = (IExtendedBlockState) container.getBaseState();
        assertTrue(state.getUnlistedProperties().containsKey(connected));
        assertTrue(state.withProperty(connected, true).getValue(connected));
        assertFalse(connected.isValid(null));
        assertEquals("true", connected.valueToString(true));
    }
}
