package legacyconnector.v1_12_2.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Every entity class writes and reads the keys 1.12.2's had: for a mod's own entity, and when a mod asks one of the game's with a tag of its own. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OwnKeys1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122R.registerVanillaPotionTypes();
    }

    private static final String OWNER = "OwnerUUIDMost:3L,OwnerUUIDLeast:4L";
    private static final String HORSE = "EatingHaystack:0b,Bred:1b,Temper:7,Tame:1b,OwnerUUID:\"00000000-0000-0003-0000-000000000004\",SaddleItem:{id:\"minecraft:saddle\",Count:1b,Damage:0s}";

    /** What of {@code want} is not in {@code have}. */
    private static void missing(String at, Tag want, Tag have, List<String> out) {
        if (want instanceof CompoundTag w && have instanceof CompoundTag h) {
            for (String key : w.getAllKeys()) missing(at + "/" + key, w.get(key), h.get(key), out);
        } else if (want instanceof ListTag w && have instanceof ListTag h && w.size() == h.size()) {
            for (int i = 0; i < w.size(); i++) missing(at + "/" + i, w.get(i), h.get(i), out);
        } else if (!want.equals(have)) {
            out.add(at + ": " + want + " came back as " + have);
        }
    }

    private static void back(String name, Entity entity, String keys, List<String> out) {
        try {
            CompoundTag want = TagParser.parseTag("{" + keys + "}");
            entity.readEntityFromNBT(new NBTTagCompound(want.copy()));
            var written = new NBTTagCompound();
            entity.writeEntityToNBT(written);
            missing(name, want, written.mcc$modern(), out);
        } catch (Exception | LinkageError e) {
            var at = java.util.Arrays.stream(e.getStackTrace()).filter(f -> f.getClassName().startsWith("legacyconnector") || f.getClassName().startsWith("org.kylebeep")).limit(3).toList();
            out.add(name + ": " + e + " " + at);
        }
    }

    private static void own(Function<World, Entity> made, String keys, List<String> out) {
        Entity entity;
        try {
            entity = made.apply(null);
        } catch (RuntimeException | LinkageError e) {
            out.add(e + " " + java.util.Arrays.stream(e.getStackTrace()).limit(5).toList());
            return;
        }
        back(entity.getClass().getSimpleName(), entity, keys, out);
    }

    @Test
    void aModsOwnKeepsThem() {
        List<String> out = new ArrayList<>();
        own(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVex::new, "BoundX:1,BoundY:-2,BoundZ:3,LifeTicks:40", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVindicator::new, "Johnny:1b", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartCommandBlock::new, "Command:\"say hi\",SuccessCount:0,TrackOutput:0b", out); // its tag's own count is lost: the command is set anew after reading
        own(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityShulker::new, "AttachFace:2b,Peek:30b,Color:5b,APX:1,APY:64,APZ:3", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySnowman::new, "Pumpkin:0b", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityBat::new, "BatFlags:1b", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityRabbit::new, "RabbitType:3,MoreCarrotTicks:11", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse::new, HORSE + ",Variant:258,ArmorItem:{id:\"minecraft:iron_horse_armor\",Count:1b}", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityDonkey::new, HORSE + ",ChestedHorse:1b,Items:[{Slot:2b,id:\"minecraft:diamond\",Count:5b},{Slot:16b,id:\"minecraft:dirt\",Count:9b}]", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama::new, "Strength:3,Variant:2,ChestedHorse:1b,Items:[{Slot:4b,id:\"minecraft:diamond\",Count:5b}]", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySkeletonHorse::new, "SkeletonTrap:1b,SkeletonTrapTime:17", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal::new, "BeamTarget:{X:1,Y:2,Z:3},ShowBottom:0b", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock::new, "Block:\"minecraft:anvil\",Data:4b,Time:9,DropItem:0b,HurtEntities:1b,FallHurtAmount:3.0f,FallHurtMax:12", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFireworkRocket::new, "Life:3,LifeTime:30,FireworksItem:{id:\"minecraft:fireworks\",Count:1b}", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartEmpty::new, "CustomDisplayTile:1b,DisplayTile:\"minecraft:stone\",DisplayData:3,DisplayOffset:7", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartFurnace::new, "PushX:0.5d,PushZ:-0.25d,Fuel:900s", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartTNT::new, "TNTFuse:33", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb::new, "Health:3s,Age:100s,Value:17s", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLargeFireball::new, "ExplosionPower:4", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion::new, "Potion:{id:\"minecraft:splash_potion\",Count:1b,tag:{Potion:\"minecraft:healing\"}}", out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityEvokerFangs::new, "Warmup:6," + OWNER, out);
        own(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow::new, "Potion:\"minecraft:poison\",Color:255,CustomPotionEffects:[{Id:1b,Amplifier:1b,Duration:50}]", out);
        own(EntityAreaEffectCloud::new, CLOUD + ",Particle:\"flame\",ParticleParam1:1,ParticleParam2:2," + OWNER, out);
        assertEquals("", String.join("\n", out));
    }

    private static final String CLOUD = "Age:5,Duration:100,WaitTime:7,ReapplicationDelay:8,DurationOnUse:-3,RadiusOnUse:-0.5f,RadiusPerTick:-0.01f,Radius:2.5f,Color:255,Potion:\"minecraft:poison\"";

    /** The game's entity seen as the old class. */
    private static Entity seen(net.minecraft.world.entity.Entity modern, Class<? extends Entity> type) throws ReflectiveOperationException {
        for (var made : type.getDeclaredConstructors()) {
            var takes = made.getParameterTypes();
            if (takes.length == 1 && net.minecraft.world.entity.Entity.class.isAssignableFrom(takes[0]) && takes[0].isInstance(modern)) {
                made.setAccessible(true);
                return (Entity) made.newInstance(modern);
            }
        }
        throw new NoSuchMethodException(type + " over a modern entity");
    }

    private static void game(Class<? extends Entity> type, EntityType<?> modern, String keys, List<String> out) {
        try {
            Level level = BlocksLevel.of(Map.of()).withWorldData();
            back(type.getSimpleName() + " of the game", seen(modern.create(level), type), keys, out);
        } catch (Exception | LinkageError e) {
            var cause = e.getCause() != null ? e.getCause() : e;
            out.add(type.getSimpleName() + " of the game: " + cause + " " + java.util.Arrays.stream(cause.getStackTrace()).limit(5).toList());
        }
    }

    @Test
    void oneOfTheGameGivesThemToAMod() {
        List<String> out = new ArrayList<>();
        game(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVex.class, EntityType.VEX, "BoundX:1,BoundY:-2,BoundZ:3,LifeTicks:40", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVindicator.class, EntityType.VINDICATOR, "Johnny:1b", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityShulker.class, EntityType.SHULKER, "AttachFace:2b,Peek:30b,Color:5b", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySnowman.class, EntityType.SNOW_GOLEM, "Pumpkin:0b", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityBat.class, EntityType.BAT, "BatFlags:1b", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse.class, EntityType.HORSE, HORSE + ",ArmorItem:{id:\"minecraft:iron_horse_armor\",Count:1b}", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityDonkey.class, EntityType.DONKEY, HORSE + ",ChestedHorse:1b,Items:[{Slot:2b,id:\"minecraft:diamond\",Count:5b},{Slot:16b,id:\"minecraft:dirt\",Count:9b}]", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySkeletonHorse.class, EntityType.SKELETON_HORSE, "SkeletonTrap:1b,SkeletonTrapTime:17", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal.class, EntityType.END_CRYSTAL, "BeamTarget:{X:1,Y:2,Z:3},ShowBottom:0b", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock.class, EntityType.FALLING_BLOCK, "Block:\"minecraft:anvil\",Data:4b,Time:9,DropItem:0b,HurtEntities:1b,FallHurtAmount:3.0f,FallHurtMax:12", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFireworkRocket.class, EntityType.FIREWORK_ROCKET, "Life:3,LifeTime:30,FireworksItem:{id:\"minecraft:fireworks\",Count:1b}", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartFurnace.class, EntityType.FURNACE_MINECART, "PushX:0.5d,PushZ:-0.25d,Fuel:900s,CustomDisplayTile:1b,DisplayTile:\"minecraft:stone\",DisplayData:3,DisplayOffset:7", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartTNT.class, EntityType.TNT_MINECART, "TNTFuse:33", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb.class, EntityType.EXPERIENCE_ORB, "Health:3s,Age:100s,Value:17s", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLargeFireball.class, EntityType.FIREBALL, "ExplosionPower:4", out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityEvokerFangs.class, EntityType.EVOKER_FANGS, "Warmup:6," + OWNER, out);
        game(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow.class, EntityType.ARROW, "life:4s,shake:2b,damage:3.5d,crit:1b,pickup:1b,Potion:\"minecraft:poison\",Color:255,CustomPotionEffects:[{Id:1b,Amplifier:1b,Duration:50}]", out);
        game(EntityAreaEffectCloud.class, EntityType.AREA_EFFECT_CLOUD, CLOUD + "," + OWNER, out);
        assertEquals("", String.join("\n", out));
    }

    /** What an old tag may say in another way. */
    @Test
    void theOlderSpellingsAreRead() throws Exception {
        var block = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock((World) null);
        ((Entity) block).readEntityFromNBT(new NBTTagCompound(TagParser.parseTag("{Block:\"minecraft:anvil\"}")));
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.ANVIL, block.getBlock().getBlock());
        assertTrue(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock.mcc$get$hurtEntities(block), "an anvil hurts when the tag does not say");
        ((Entity) block).readEntityFromNBT(new NBTTagCompound(TagParser.parseTag("{Block:\"gone:block\"}")));
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.SAND, block.getBlock().getBlock());
        var arrow = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow((World) null);
        ((Entity) arrow).readEntityFromNBT(new NBTTagCompound(TagParser.parseTag("{player:1b,inTile:1b}")));
        assertSame(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow.PickupStatus.ALLOWED,
                legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow.mcc$get$pickupStatus(arrow));
        var horse = new legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse((World) null);
        horse.readEntityFromNBT(new NBTTagCompound(TagParser.parseTag("{Saddle:1b}")));
        var saddled = new NBTTagCompound();
        horse.writeEntityToNBT(saddled); // without a world the horse does not look at its slots
        assertTrue(saddled.hasKey("SaddleItem", 10), "what the layer saved before");
        assertFalse(saddled.hasKey("Saddle"), "1.12.2 had no such key in a mod's tag");
        var own = new NBTTagCompound();
        // the layer's own save is of one the game has
        org.kylebeep.legacyconnector.Allocated.set(horse, Entity.class, "mcc$entity", new net.minecraft.world.entity.Marker(net.minecraft.world.entity.EntityType.MARKER,
                BlocksLevel.of(java.util.Map.of()).withWorldData().withServer()));
        horse.mcc$writeEntityToNBT(own);
        assertTrue(own.hasKey("SaddleItem", 10));
        assertTrue(own.getBoolean("Saddle"), "for a player who goes back to an older build");
    }

    @Test
    void anEmptyBottleIsGone() {
        var potion = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion((World) null);
        ((Entity) potion).readEntityFromNBT(new NBTTagCompound());
        assertTrue(Entity.mcc$get$isDead(potion), "a potion without its item does not fly on");
    }

    /** EntityPotion.getPotion of 1.12.2: only the game's own splash and lingering potion are potions. */
    @Test
    void whatIsNoThrownPotionIsAnEmptyOne() {
        var potion = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion((World) null);
        var splash = legacyconnector.v1_12_2.net.minecraft.init.Items.SPLASH_POTION;
        var lingering = legacyconnector.v1_12_2.net.minecraft.init.Items.LINGERING_POTION;
        potion.setItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK));
        assertSame(splash, potion.getPotion().getItem());
        potion.setItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(lingering));
        assertSame(lingering, potion.getPotion().getItem());
    }

    /** EntityPotion.writeEntityToNBT of 1.12.2 saves getPotion(), which a mod's class may answer itself. */
    @Test
    void whatIsSavedIsWhatGetPotionAnswers() {
        var tag = new NBTTagCompound();
        ((Entity) new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion((World) null)).writeEntityToNBT(tag);
        assertEquals("minecraft:splash_potion", tag.getCompoundTag("Potion").getString("id"), "a bottle without a potion comes back as an empty one");
        var own = new NBTTagCompound();
        ((Entity) new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion((World) null) {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getPotion() {
                return new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK);
            }
        }).writeEntityToNBT(own);
        assertEquals("minecraft:stick", own.getCompoundTag("Potion").getString("id"));
    }

    /** EntityPotion.makeAreaOfEffectCloud: the cloud has the potion (its effects last a quarter), the bottle's own effects and its colour. */
    @Test
    void aLingeringBottleLeavesACloudOfItsPotion() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        level.added = new ArrayList<>();
        var stack = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.LINGERING_POTION);
        stack.setTagCompound(new NBTTagCompound(TagParser.parseTag("{Potion:\"minecraft:poison\",CustomPotionColor:255,CustomPotionEffects:[{Id:1b,Amplifier:1b,Duration:50}]}")));
        var bottle = seen(EntityType.POTION.create(level), legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion.class);
        var potion = (legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion) bottle;
        potion.setItem(stack);
        var leave = legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion.class.getDeclaredMethod("mcc$leaveCloud",
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, legacyconnector.v1_12_2.net.minecraft.potion.PotionType.class);
        leave.setAccessible(true);
        leave.invoke(potion, stack, legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionFromItem(stack));
        assertEquals(1, level.added.size());
        var saved = new CompoundTag();
        level.added.get(0).saveWithoutId(saved);
        var contents = saved.getCompound("potion_contents");
        assertEquals("minecraft:poison", contents.getString("potion"));
        assertEquals(255, contents.getInt("custom_color"));
        var own = contents.getList("custom_effects", Tag.TAG_COMPOUND);
        assertEquals(1, own.size(), "the potion's own effects are not given again at full length: " + own);
        assertEquals("minecraft:speed", own.getCompound(0).getString("id"));
        assertEquals(3.0F, saved.getFloat("Radius"));
        assertEquals(10, saved.getInt("WaitTime"));
    }

    @Test
    void waterHurtsEndermenAndBlazes() throws ReflectiveOperationException {
        assertTrue(waterHurts(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEnderman.class));
        assertTrue(waterHurts(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityBlaze.class));
        assertFalse(waterHurts(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class));
    }

    private static boolean waterHurts(Class<? extends EntityLivingBase> mob) throws ReflectiveOperationException {
        return legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion.mcc$waterHurts(org.kylebeep.legacyconnector.Allocated.of(mob));
    }
}
