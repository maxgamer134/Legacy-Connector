package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** What the game's renderer is told when a mod has an old entity drawn: turned and placed as the game's, not in 1.7.10's numbers. */
class DrawnByTheGame1710Test {
    private static BlocksLevel level;
    private static World world;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.entities();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        world = World.mcc$wrap(level);
    }

    /** Yaw and height the game draws with, for an entity drawn at y 5 turned by 30. */
    private static String drawn(Entity entity) {
        return drawn(RenderModernEntity.INSTANCE, entity);
    }

    private static String drawn(Render by, Entity entity) {
        var out = new String[1];
        var before = RenderModernEntity.games;
        RenderModernEntity.games = new RenderModernEntity.Games() {
            @Override
            public void draw(net.minecraft.world.entity.Entity modern, double x, double y, double z, float yaw, float partialTicks, com.mojang.blaze3d.vertex.PoseStack pose) {
                out[0] = yaw + " " + Math.round(y * 1000.0D);
            }

            @Override
            public net.minecraft.world.entity.Entity standIn(Entity legacy) { // the entity itself is not asked here
                return org.kylebeep.legacyconnector.v1_7_10.client.DrawOnly1710.typeOf(legacy) == null ? null : new net.minecraft.world.entity.item.ItemEntity(EntityType.ITEM, level);
            }
        };
        RenderContext.beginWorld(new com.mojang.blaze3d.vertex.PoseStack(), type -> null, 0, 0);
        try {
            by.doRender(entity, 1.0D, 5.0D, 2.0D, 30.0F, 1.0F);
        } finally {
            RenderContext.end();
            RenderModernEntity.games = before;
        }
        return out[0];
    }

    /** The bow: a quarter turn. */
    @Test
    void aBoatIsTurned() {
        assertEquals("120.0", drawn(new EntityBoat(world)).split(" ")[0]);
        assertEquals("30.0", drawn(new EntityTNTPrimed(world)).split(" ")[0]);
    }

    /** 1.7.10 drew boat and TNT around their middle, the game draws from the bottom; a mob is drawn from its feet in both. */
    @Test
    void theyAreDrawnFromTheBottom() {
        assertEquals("4625", drawn(new EntityBoat(world)).split(" ")[1]);
        assertEquals("4500", drawn(new EntityTNTPrimed(world)).split(" ")[1]);
    }

    /** Through its own renderer too, which mods extend: half a block once, not twice. */
    @Test
    void aFallingBlockIsLoweredOnce() {
        var games = new net.minecraft.world.entity.item.FallingBlockEntity(EntityType.FALLING_BLOCK, level);
        for (var sand : new EntityFallingBlock[] {new EntityFallingBlock(games), new EntityFallingBlock(world), new EntityFallingBlock((World) null)}) {
            assertEquals("4500", drawn(sand).split(" ")[1]);
            assertEquals("4500", drawn(new RenderFallingBlock(), sand).split(" ")[1]);
        }
    }

    /** Both games begin to draw a crystal at the height asked for; in the world its old position is a block above today's. */
    @Test
    void aCrystalIsDrawnWhereItIsAskedFor() {
        assertEquals("5000", drawn(new EntityEnderCrystal((World) null)).split(" ")[1]);
        var made = new EntityEnderCrystal(world);
        assertEquals("5000", drawn(made).split(" ")[1]);
        made.mcc$entity.onAddedToLevel();
        assertEquals("4000", drawn(made).split(" ")[1]);
    }

    /** Every class the game draws for us, made without a world: where 1.7.10's renderer and today's put it when asked for the same height. */
    @Test
    void everyClassIsDrawnAtItsHeight() throws ReflectiveOperationException {
        var types = org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities.class.getDeclaredField("TYPES");
        types.setAccessible(true);
        var wrong = new java.util.TreeMap<String, String>();
        for (Object key : ((Map<?, ?>) types.get(null)).keySet()) {
            String name = (String) key;
            if (name.equals("item.EntityItemFrame")) continue; // moved to its block as well (DrawOnly1710.offset)
            if (name.equals("passive.EntityHorse")) continue; // cannot be made without a world, in 1.7.10 neither
            String wanted = name.contains("Minecart") ? "4625" : switch (name) {
                case "item.EntityBoat" -> "4625";
                case "item.EntityTNTPrimed", "item.EntityFallingBlock" -> "4500";
                case "item.EntityXPOrb" -> "4900";
                case "EntityLeashKnot" -> "4875";
                default -> "5000";
            };
            var made = (Entity) Class.forName("legacyconnector.v1_7_10.net.minecraft.entity." + name).getConstructor(World.class).newInstance((Object) null);
            String got = drawn(made).split(" ")[1];
            if (!got.equals(wanted)) wrong.put(name, got + " instead of " + wanted);
        }
        assertEquals(Map.of(), wrong);
    }
}
