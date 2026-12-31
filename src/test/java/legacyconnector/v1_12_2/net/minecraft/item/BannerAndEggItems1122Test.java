package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** Banner tooltip, the leaves item and the spawn egg of 1.12.2. */
class BannerAndEggItems1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static NBTTagCompound pattern(String hash, int color) {
        var entry = new NBTTagCompound();
        entry.setString("Pattern", hash);
        entry.setInteger("Color", color);
        return entry;
    }

    /** One line "item.banner.<pattern>.<colour>" for each of the first six entries; an unknown pattern gives none but counts. */
    @Test
    void theBannerTooltipNamesSixPatterns() {
        var patterns = new NBTTagList();
        patterns.appendTag(pattern("bs", 0));
        patterns.appendTag(pattern("nothing", 1));
        patterns.appendTag(pattern("mc", 1));
        patterns.appendTag(pattern("bs", 7));
        patterns.appendTag(pattern("mc", 0));
        patterns.appendTag(pattern("bs", 1));
        patterns.appendTag(pattern("mc", 7));
        var tag = new NBTTagCompound();
        var entity = new NBTTagCompound();
        entity.setTag("Patterns", patterns);
        tag.setTag("BlockEntityTag", entity);
        var banner = new ItemStack(Items.BANNER);
        banner.setTagCompound(tag);

        var lines = new ArrayList<String>();
        ItemBanner.appendHoverTextFromTileEntityTag(banner, lines);

        var expected = new ArrayList<String>();
        for (var key : List.of("stripe_bottom.black", "circle.red", "stripe_bottom.silver", "circle.black", "stripe_bottom.red")) {
            expected.add(I18n.translateToLocal("item.banner." + key));
        }
        assertEquals(expected, lines);

        var plain = new ArrayList<String>();
        ItemBanner.appendHoverTextFromTileEntityTag(new ItemStack(Items.BANNER), plain);
        assertTrue(plain.isEmpty());
    }

    /** The leaves item is the block's, with subtypes and without durability. */
    @Test
    void theLeavesItemHasSubtypes() {
        var item = new ItemLeaves(Blocks.LEAVES);
        assertSame(Blocks.LEAVES, item.getBlock());
        assertTrue(item.getHasSubtypes());
        assertEquals(0, item.getMaxDamage());
    }

    @Test
    void theSpawnEggIsInTheMiscTab() {
        assertSame(CreativeTabs.MISC, new ItemMonsterPlacer().getCreativeTab());
    }

    private static final class Told extends Entity {
        NBTTagCompound read;
        UUID id;

        private Told() {
            super((World) null);
        }

        @Override
        public boolean ignoreItemEntityData() {
            return false;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            tag.setInteger("Air", 300);
            tag.setInteger("Size", 1);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            read = tag;
        }

        @Override
        public UUID getUniqueID() {
            return id;
        }

        @Override
        public void setUniqueId(UUID value) {
            id = value;
        }
    }

    private static final class Served extends WorldServer {
        MinecraftServer server;

        private Served() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public MinecraftServer getMinecraftServer() {
            return server;
        }
    }

    /** The entity writes itself, the stack's EntityTag is merged over that, the id is kept and the entity reads the result. */
    @Test
    void theEntityTagIsMergedIntoTheEntity() throws Exception {
        var world = Allocated.of(Served.class);
        var target = Allocated.of(Told.class);
        var id = new UUID(5, 6);
        target.id = id;
        var named = new NBTTagCompound();
        named.setInteger("Size", 4);
        var tag = new NBTTagCompound();
        tag.setTag("EntityTag", named);
        var egg = new ItemStack(Items.SPAWN_EGG);
        egg.setTagCompound(tag);

        ItemMonsterPlacer.applyItemEntityDataToEntity(world, null, egg, target);
        assertNull(target.read, "no server, nothing happens");

        world.server = new MinecraftServer();
        ItemMonsterPlacer.applyItemEntityDataToEntity(world, null, egg, target);
        assertEquals(4, target.read.getInteger("Size"));
        assertEquals(300, target.read.getInteger("Air"));
        assertEquals(id, target.id);

        target.read = null;
        ItemMonsterPlacer.applyItemEntityDataToEntity(world, null, new ItemStack(Items.SPAWN_EGG), target);
        assertNull(target.read);
    }

    /** An entity with an egg that is not a living mob is only made: it is returned and not put into the world. */
    @Test
    void anEntityThatIsNoMobIsOnlyMade() throws Exception {
        var level = BlocksLevel.of(java.util.Map.of()).withWorldData();
        var id = new ResourceLocation("minecraft", "boat");
        var before = EntityList.ENTITY_EGGS.put(id, new EntityList.EntityEggInfo(id, 0, 0));
        try {
            var made = ItemMonsterPlacer.spawnCreature(WorldBridge1122.wrap(level), id, 1, 64, 1);
            assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.class, made);
            assertTrue(level.added.isEmpty());
        } finally {
            if (before == null) EntityList.ENTITY_EGGS.remove(id);
            else EntityList.ENTITY_EGGS.put(id, before);
        }
    }
}
