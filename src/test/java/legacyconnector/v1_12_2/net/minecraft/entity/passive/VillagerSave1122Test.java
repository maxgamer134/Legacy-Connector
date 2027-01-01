package legacyconnector.v1_12_2.net.minecraft.entity.passive;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that writes one of the game's villagers into a tag of its own (a cage, a net) finds 1.12.2's keys there, and may change them. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class VillagerSave1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        VillagerRegistry.mcc$registerVanilla();
    }

    private static <T extends net.minecraft.world.entity.Entity> T make(EntityType<T> type) throws ReflectiveOperationException {
        return type.create(BlocksLevel.of(Map.of()).withWorldData().withServer());
    }

    private static Entity seen(Class<? extends Entity> type, net.minecraft.world.entity.Entity modern) throws ReflectiveOperationException {
        for (var made : type.getDeclaredConstructors()) {
            var takes = made.getParameterTypes();
            if (takes.length == 1 && net.minecraft.world.entity.Entity.class.isAssignableFrom(takes[0]) && takes[0].isInstance(modern)) {
                made.setAccessible(true);
                return (Entity) made.newInstance(modern);
            }
        }
        throw new NoSuchMethodException(type + " over a modern entity");
    }

    private static net.minecraft.world.entity.npc.Villager cleric() throws ReflectiveOperationException {
        var modern = make(EntityType.VILLAGER);
        modern.setVillagerData(modern.getVillagerData().setProfession(VillagerProfession.CLERIC).setLevel(2));
        return modern;
    }

    @Test
    void aVillagersTag() throws ReflectiveOperationException {
        var modern = cleric();
        var tag = seen(EntityVillager.class, modern).writeToNBT(new NBTTagCompound());
        assertEquals(2, tag.getInteger("Profession"));
        assertEquals("minecraft:priest", tag.getString("ProfessionName"));
        for (String key : new String[] {"Riches", "Career", "CareerLevel", "Willing", "Inventory", "Pos", "UUIDMost", "UUIDLeast", "Dimension", "Attributes"}) assertTrue(tag.hasKey(key), key + " in " + tag);
        // what the game loads the villager from is still there
        assertTrue(tag.hasKey("VillagerData", 10));
    }

    @Test
    void itComesBackFromItsTag() throws ReflectiveOperationException {
        var tag = seen(EntityVillager.class, cleric()).writeToNBT(new NBTTagCompound());
        var other = make(EntityType.VILLAGER);
        seen(EntityVillager.class, other).readFromNBT(tag);
        assertSame(VillagerProfession.CLERIC, other.getVillagerData().getProfession());
        assertEquals(2, other.getVillagerData().getLevel());
    }

    @Test
    void aProfessionTheModWroteCounts() throws ReflectiveOperationException {
        var tag = seen(EntityVillager.class, cleric()).writeToNBT(new NBTTagCompound());
        tag.setInteger("Profession", 4);
        tag.setString("ProfessionName", "minecraft:butcher");
        var other = make(EntityType.VILLAGER);
        var view = (EntityVillager) seen(EntityVillager.class, other);
        view.readFromNBT(tag);
        assertEquals(4, view.getProfession());
        assertSame(VillagerProfession.BUTCHER, other.getVillagerData().getProfession());
    }

    @Test
    void aZombieVillagersTag() throws ReflectiveOperationException {
        var modern = make(EntityType.ZOMBIE_VILLAGER);
        modern.setVillagerData(modern.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        var tag = seen(EntityZombieVillager.class, modern).writeToNBT(new NBTTagCompound());
        assertEquals(1, tag.getInteger("Profession"));
        assertEquals("minecraft:librarian", tag.getString("ProfessionName"));
        assertTrue(tag.hasKey("ConversionTime"));
        tag.setString("ProfessionName", "minecraft:butcher");
        tag.setInteger("Profession", 4);
        var other = make(EntityType.ZOMBIE_VILLAGER);
        seen(EntityZombieVillager.class, other).readFromNBT(tag);
        assertSame(VillagerProfession.BUTCHER, other.getVillagerData().getProfession());
    }

    /** 1.12.2's own list stands beside the present one: it counts only where the mod changed it. */
    @Test
    void theAttributesOfAMob() throws ReflectiveOperationException {
        var cow = make(EntityType.COW);
        var step = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("savetest", "step");
        cow.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(2);
        cow.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                step, 0.5, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        var tag = seen(EntityCow.class, cow).writeToNBT(new NBTTagCompound());
        for (boolean changed : new boolean[] {false, true}) {
            var list = tag.getTagList("Attributes", 10);
            if (changed) for (int i = 0; i < list.tagCount(); i++) {
                if (list.getCompoundTagAt(i).getString("Name").equals("generic.maxHealth")) list.getCompoundTagAt(i).setDouble("Base", 40);
            }
            var other = make(EntityType.COW);
            seen(EntityCow.class, other).readFromNBT(tag);
            assertEquals(changed ? 40 : 10, other.getMaxHealth());
            assertEquals(2, other.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT));
            assertTrue(other.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).hasModifier(step));
            // the same for the game's own loading of that tag
            if (!changed) assertSame(tag.mcc$modern(), org.kylebeep.legacyconnector.v1_20_1.migrate.OldEntityTags.present(tag.mcc$modern()));
        }
    }

    /** A net that takes the UUID out of the tag, or puts another one in, so that the copy is an entity of its own. */
    @Test
    void theUuidOfACopy() throws ReflectiveOperationException {
        var cow = make(EntityType.COW);
        var tag = seen(EntityCow.class, cow).writeToNBT(new NBTTagCompound());
        assertEquals(cow.getUUID(), tag.getUniqueId("UUID"));
        var same = make(EntityType.COW);
        seen(EntityCow.class, same).readFromNBT(tag);
        assertEquals(cow.getUUID(), same.getUUID());
        var id = new java.util.UUID(5, 6);
        tag.setUniqueId("UUID", id);
        var named = make(EntityType.COW);
        seen(EntityCow.class, named).readFromNBT(tag);
        assertEquals(id, named.getUUID());
        tag.removeTag("UUIDMost");
        tag.removeTag("UUIDLeast");
        var fresh = make(EntityType.COW);
        var own = fresh.getUUID();
        seen(EntityCow.class, fresh).readFromNBT(tag);
        assertEquals(own, fresh.getUUID());
    }

    /** Written twice into one tag: nothing of the first entity stays. */
    @Test
    void writtenTwice() throws ReflectiveOperationException {
        var tag = seen(EntityVillager.class, cleric()).writeToNBT(new NBTTagCompound());
        seen(EntityCow.class, make(EntityType.COW)).writeToNBT(tag);
        assertFalse(tag.hasKey("ProfessionName"));
    }

    /** The added keys change nothing for the entities whose tag a mod writes and reads back. */
    @Test
    void otherEntitiesComeBackTheSame() throws ReflectiveOperationException {
        var cow = make(EntityType.COW);
        cow.setHealth(4);
        cow.setAge(-300);
        cow.setCustomName(net.minecraft.network.chat.Component.literal("Berta"));
        var tag = seen(EntityCow.class, cow).writeToNBT(new NBTTagCompound());
        var other = make(EntityType.COW);
        seen(EntityCow.class, other).readFromNBT(tag);
        assertEquals(4, other.getHealth());
        assertEquals(-300, other.getAge());
        assertEquals("Berta", other.getCustomName().getString());
        assertEquals(cow.getMaxHealth(), other.getMaxHealth());
    }
}
