package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import com.google.common.base.Optional;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.*;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.*;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.EntityState;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** What a 1.12.2 mod writes with the keys of the game's own entity classes, or into what those classes held in fields, reaches the game's mob. */
class GameKeys1122Test {
    private static Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    /** The keys are private in 1.12.2 too: mods open them. */
    @SuppressWarnings("unchecked")
    private static <T> DataParameter<T> key(Class<? extends Entity> owner, String name) throws ReflectiveOperationException {
        return (DataParameter<T>) Declared.openField(owner, name).get(null);
    }

    private static <T> void acts(Entity view, Class<? extends Entity> owner, String name, T value, BooleanSupplier acted) throws ReflectiveOperationException {
        DataParameter<T> key = key(owner, name);
        assertFalse(acted.getAsBoolean(), name + " before");
        view.getDataManager().set(key, value);
        assertTrue(acted.getAsBoolean(), name + " after " + value);
        assertEquals(value, view.getDataManager().get(key), name + " read back");
    }

    private static final byte ONE = 1;

    @Test
    void monsters() throws ReflectiveOperationException {
        var blaze = new Blaze(EntityType.BLAZE, level);
        acts(new EntityBlaze(blaze) {}, EntityBlaze.class, "ON_FIRE", ONE, blaze::isOnFire);
        var spider = new Spider(EntityType.SPIDER, level);
        acts(new EntitySpider(spider) {}, EntitySpider.class, "CLIMBING", ONE, spider::isClimbing);
        var ghast = new Ghast(EntityType.GHAST, level);
        acts(new EntityGhast(ghast) {}, EntityGhast.class, "ATTACKING", true, ghast::isCharging);
        var slime = new Slime(EntityType.SLIME, level);
        acts(new EntitySlime(slime) {}, EntitySlime.class, "SLIME_SIZE", 4, () -> slime.getSize() == 4);
        var zombie = new Zombie(EntityType.ZOMBIE, level);
        acts(new EntityZombie(zombie) {}, EntityZombie.class, "IS_CHILD", true, zombie::isBaby);
        var witch = new Witch(EntityType.WITCH, level);
        acts(new EntityWitch(witch) {}, EntityWitch.class, "IS_DRINKING", true, witch::isDrinkingPotion);
        var wither = new WitherBoss(EntityType.WITHER, level);
        acts(new EntityWither(wither) {}, EntityWither.class, "INVULNERABILITY_TIME", 90, () -> wither.getInvulnerableTicks() == 90);
        acts(new EntityWither(wither) {}, EntityWither.class, "SECOND_HEAD_TARGET", 8, () -> wither.getAlternativeTarget(1) == 8);
    }

    @Test
    void creeperAndEnderman() throws ReflectiveOperationException {
        var creeper = new Creeper(EntityType.CREEPER, level);
        var view = new EntityCreeper(creeper) {};
        acts(view, EntityCreeper.class, "POWERED", true, creeper::isPowered);
        acts(view, EntityCreeper.class, "IGNITED", true, creeper::isIgnited);
        view.getDataManager().set(key(EntityCreeper.class, "IGNITED"), false);
        assertFalse(creeper.isIgnited());
        var enderman = new EnderMan(EntityType.ENDERMAN, level);
        var other = new EntityEnderman(enderman) {};
        acts(other, EntityEnderman.class, "CARRIED_BLOCK", Optional.of(Blocks.STONE.getDefaultState()),
                () -> enderman.getCarriedBlock() != null && enderman.getCarriedBlock().is(net.minecraft.world.level.block.Blocks.STONE));
        acts(other, EntityEnderman.class, "SCREAMING", true, enderman::isCreepy);
        other.getDataManager().set(key(EntityEnderman.class, "CARRIED_BLOCK"), Optional.absent());
        assertNull(enderman.getCarriedBlock());
    }

    @Test
    void animals() throws ReflectiveOperationException {
        var bat = new Bat(EntityType.BAT, level);
        bat.setResting(false);
        acts(new EntityBat(bat) {}, EntityBat.class, "HANGING", ONE, bat::isResting);
        var sheep = new Sheep(EntityType.SHEEP, level);
        acts(new EntitySheep(sheep) {}, EntitySheep.class, "DYE_COLOR", (byte) DyeColor.BLUE.getId(), () -> sheep.getColor() == DyeColor.BLUE);
        var pig = new Pig(EntityType.PIG, level);
        acts(new EntityPig(pig) {}, EntityPig.class, "SADDLED", true, pig::isSaddled);
        var wolf = new Wolf(EntityType.WOLF, level);
        var view = new EntityWolf(wolf) {};
        var owner = new UUID(5, 6);
        acts(view, EntityTameable.class, "OWNER_UNIQUE_ID", Optional.of(owner), () -> owner.equals(wolf.getOwnerUUID()));
        acts(view, EntityTameable.class, "TAMED", (byte) 5, () -> wolf.isTame() && wolf.isInSittingPose());
        acts(view, EntityWolf.class, "BEGGING", true, wolf::isInterested);
        var horse = new Horse(EntityType.HORSE, level);
        acts(new EntityHorse(horse) {}, EntityHorse.class, "HORSE_VARIANT", 3 | 2 << 8, () -> new EntityHorse(horse) {}.getHorseVariant() == (3 | 2 << 8));
        var donkey = new Donkey(EntityType.DONKEY, level);
        acts(new EntityDonkey(donkey) {}, AbstractChestHorse.class, "DATA_ID_CHEST", true, donkey::hasChest);
        assertEquals(16, donkey.getInventory().getContainerSize(), "with room for what goes in");
        var villager = new Villager(EntityType.VILLAGER, level);
        view(villager).getDataManager().set(key(EntityVillager.class, "PROFESSION"), 1);
        assertEquals(1, view(villager).getProfession());
    }

    private static EntityVillager view(Villager villager) {
        return new EntityVillager(villager) {};
    }

    @Test
    void begging() {
        var wolf = new Wolf(EntityType.WOLF, level);
        var view = new EntityWolf(wolf) {};
        view.setBegging(true);
        assertTrue(wolf.isInterested());
        assertTrue(view.isBegging());
    }

    @Test
    void anOcelotsSkin() {
        var cat = new Cat(EntityType.CAT, level);
        var view = new EntityOcelot(cat) {};
        for (int skin = 1; skin < 4; skin++) {
            view.setTameSkin(skin);
            assertEquals(skin, view.getTameSkin());
        }
    }

    @Test
    void aCart() throws ReflectiveOperationException {
        var cart = new Minecart(EntityType.MINECART, level);
        var view = new EntityMinecart(cart) {
            @Override
            public Type getType() {
                return Type.RIDEABLE;
            }
        };
        acts(view, EntityMinecart.class, "ROLLING_AMPLITUDE", 8, () -> cart.getHurtTime() == 8);
        acts(view, EntityMinecart.class, "DAMAGE", 12.5F, () -> cart.getDamage() == 12.5F);
        acts(view, EntityMinecart.class, "SHOW_BLOCK", true, cart::hasCustomDisplay);
    }

    /** Each key names something the game has: all of them are read, for a mob of the game that holds them. */
    @Test
    void everyKeyCanBeRead() throws ReflectiveOperationException {
        List<Entity> views = List.of(new EntityBlaze(new Blaze(EntityType.BLAZE, level)) {}, new EntityWitch(new Witch(EntityType.WITCH, level)) {},
                new EntityEnderman(new EnderMan(EntityType.ENDERMAN, level)) {}, new EntityCreeper(new Creeper(EntityType.CREEPER, level)) {},
                new EntityWolf(new Wolf(EntityType.WOLF, level)) {}, new EntityHorse(new Horse(EntityType.HORSE, level)) {},
                new EntityLlama(new Llama(EntityType.LLAMA, level)) {}, new EntityParrot(new Parrot(EntityType.PARROT, level)) {},
                new EntityRabbit(new Rabbit(EntityType.RABBIT, level)) {}, new EntityPolarBear(new PolarBear(EntityType.POLAR_BEAR, level)) {},
                new EntityShulker(new Shulker(EntityType.SHULKER, level)) {}, new EntityGuardian(new Guardian(EntityType.GUARDIAN, level)) {},
                new EntityVex(new Vex(EntityType.VEX, level)) {}, new EntityZombie(new Zombie(EntityType.ZOMBIE, level)) {},
                new EntityWither(new WitherBoss(EntityType.WITHER, level)) {}, new EntitySnowman(new SnowGolem(EntityType.SNOW_GOLEM, level)) {},
                new EntityIronGolem(new IronGolem(EntityType.IRON_GOLEM, level)) {}, view(new Villager(EntityType.VILLAGER, level)));
        int read = 0;
        for (var view : views) {
            for (Class<?> c = view.getClass().getSuperclass(); c != Entity.class; c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if (field.getType() != DataParameter.class || !Modifier.isStatic(field.getModifiers())) continue;
                    field.setAccessible(true);
                    assertNotNull(view.getDataManager().get((DataParameter<?>) field.get(null)), c.getSimpleName() + "." + field.getName());
                    read++;
                }
            }
        }
        assertTrue(read > 60, read + " keys");
    }

    // ---- what the classes held in fields

    @Test
    void theHorsesChestIsItsOwn() {
        var donkey = new Donkey(EntityType.DONKEY, level);
        class ADonkey extends EntityDonkey {
            ADonkey() {
                super(donkey);
            }

            legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseChest chest() {
                return horseChest;
            }
        }
        var view = new ADonkey();
        var chest = view.chest();
        assertNotNull(chest);
        chest.setInventorySlotContents(0, new ItemStack(Items.SADDLE));
        assertTrue(donkey.isSaddled());
        view.setChested(true);
        assertEquals(17, chest.getSizeInventory());
        chest.setInventorySlotContents(16, new ItemStack(Items.WHEAT, 5));
        assertEquals(5, donkey.getInventory().getItem(15).getCount());
        donkey.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 3));
        assertSame(Items.STICK, chest.getStackInSlot(2).getItem());
        assertEquals(2, chest.decrStackSize(2, 2).getCount());
        assertEquals(1, donkey.getInventory().getItem(1).getCount());
        assertTrue(chest.getStackInSlot(17).isEmpty());
        assertFalse(chest.isEmpty());
    }

    @Test
    void theVillagersInventoryIsItsOwn() {
        var villager = new Villager(EntityType.VILLAGER, level);
        villager.getInventory().setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 6));
        var items = view(villager).getVillagerInventory();
        assertEquals(8, items.getSizeInventory());
        assertEquals(6, items.getStackInSlot(3).getCount());
        items.setInventorySlotContents(0, new ItemStack(Items.CARROT, 2));
        assertEquals(2, villager.getInventory().countItem(net.minecraft.world.item.Items.CARROT));
        assertTrue(view(villager).replaceItemInInventory(307, new ItemStack(Items.WHEAT)));
        assertEquals(1, villager.getInventory().countItem(net.minecraft.world.item.Items.WHEAT));
    }

    @Test
    void theTradeThatWasMadeIsUsed() {
        var villager = new Villager(EntityType.VILLAGER, level);
        var wheat = offer(net.minecraft.world.item.Items.WHEAT);
        var carrots = offer(net.minecraft.world.item.Items.CARROT);
        villager.getOffers().clear();
        villager.getOffers().add(wheat);
        villager.getOffers().add(carrots);
        view(villager).useRecipe(new MerchantRecipe(new ItemStack(Items.CARROT, 4), new ItemStack(Items.EMERALD)));
        assertEquals(0, wheat.getUses());
        assertEquals(1, carrots.getUses());
    }

    private static MerchantOffer offer(net.minecraft.world.item.Item buys) {
        return new MerchantOffer(new ItemCost(buys, 4), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 12, 0, 0.05F);
    }

    /** AbstractSkeleton.setCombatTask: a mod that armed it lets it choose anew. */
    @Test
    void aSkeletonChoosesItsWeapon() {
        class ASkeleton extends Skeleton {
            private int asked;

            ASkeleton() {
                super(EntityType.SKELETON, GameKeys1122Test.level);
            }

            @Override
            public void reassessWeaponGoal() {
                asked++;
            }
        }
        var skeleton = new ASkeleton();
        int before = skeleton.asked;
        new EntitySkeleton(skeleton) {}.setCombatTask();
        assertEquals(before + 1, skeleton.asked);
    }

    /** AbstractHorse.openGUI had its way to a player before: this only keeps it. */
    @Test
    void theHorsesWindow() throws ReflectiveOperationException {
        var shown = new Player[1];
        var donkey = new Donkey(EntityType.DONKEY, level) {
            @Override
            public void openCustomInventoryScreen(Player player) {
                shown[0] = player;
            }
        };
        var modern = AServerPlayer.of(level, GameType.SURVIVAL);
        var player = (EntityPlayer) EntityBridge1122.wrap(modern);
        donkey.setTamed(false);
        new EntityDonkey(donkey) {}.openGUI(player);
        assertNull(shown[0]);
        donkey.setTamed(true);
        new EntityDonkey(donkey) {}.openGUI(player);
        assertSame(modern, shown[0]);
    }

    @Test
    void aYoungAnimal() throws ReflectiveOperationException {
        var pig = new Pig(EntityType.PIG, level);
        pig.setAge(-300);
        assertEquals(true, new EntityPig(pig) {}.getDataManager().get(key(EntityAgeable.class, "BABY")));
    }

    /** EntityDataManager.set with the value a key has does nothing in 1.12.2, and a number can say less than the game's mob holds. */
    @Test
    @SuppressWarnings("unchecked")
    void whatIsReadAndWrittenBackChangesNothing() throws ReflectiveOperationException {
        var fisherman = new Villager(EntityType.VILLAGER, level);
        fisherman.setVillagerData(fisherman.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
        var horse = new Horse(EntityType.HORSE, level);
        horse.setBodyArmorItem(named(net.minecraft.world.item.Items.LEATHER_HORSE_ARMOR));
        var llama = new Llama(EntityType.LLAMA, level);
        llama.setBodyArmorItem(named(net.minecraft.world.item.Items.RED_CARPET));
        var slime = new Slime(EntityType.SLIME, level);
        slime.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(7);
        List<Entity> views = List.of(view(new Villager(EntityType.VILLAGER, level)), view(fisherman), new EntityHorse(horse) {}, new EntityLlama(llama) {},
                new EntitySlime(slime) {}, new EntityWolf(new Wolf(EntityType.WOLF, level)) {}, new EntityEnderman(new EnderMan(EntityType.ENDERMAN, level)) {});
        for (var view : views) {
            for (Class<?> c = view.getClass().getSuperclass(); c != Entity.class; c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if (field.getType() != DataParameter.class || !Modifier.isStatic(field.getModifiers())) continue;
                    field.setAccessible(true);
                    var key = (DataParameter<Object>) field.get(null);
                    var before = EntityState.of(view.mcc$entity);
                    view.getDataManager().set(key, view.getDataManager().get(key));
                    assertEquals(before, EntityState.of(view.mcc$entity), c.getSimpleName() + "." + field.getName());
                }
            }
        }
    }

    private static net.minecraft.world.item.ItemStack named(net.minecraft.world.item.Item item) {
        var stack = new net.minecraft.world.item.ItemStack(item);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Heirloom"));
        return stack;
    }

    /** The same through the setters mods call. */
    @Test
    void whatIsReadAndSetAgainChangesNothing() {
        var jobless = new Villager(EntityType.VILLAGER, level);
        var villager = view(jobless);
        villager.setProfession(villager.getProfession());
        assertSame(VillagerProfession.NONE, jobless.getVillagerData().getProfession());
        villager.setProfession(1);
        assertSame(VillagerProfession.LIBRARIAN, jobless.getVillagerData().getProfession());
        var risen = new ZombieVillager(EntityType.ZOMBIE_VILLAGER, level);
        risen.setVillagerData(risen.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
        var zombie = new EntityZombieVillager(risen) {};
        zombie.setProfession(zombie.getProfession());
        assertSame(VillagerProfession.FISHERMAN, risen.getVillagerData().getProfession());
        var boat = new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, level);
        boat.setVariant(net.minecraft.world.entity.vehicle.Boat.Type.CHERRY);
        var rowed = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat(boat) {};
        rowed.setBoatType(rowed.getBoatType());
        assertSame(net.minecraft.world.entity.vehicle.Boat.Type.CHERRY, boat.getVariant());
        var name = Component.literal("Red").withStyle(net.minecraft.ChatFormatting.RED);
        jobless.setCustomName(name);
        villager.setCustomNameTag(villager.getCustomNameTag());
        villager.getDataManager().set(Entity.CUSTOM_NAME, villager.getDataManager().get(Entity.CUSTOM_NAME));
        assertEquals(name, jobless.getCustomName());
        villager.setCustomNameTag("Blue");
        assertEquals(Component.literal("Blue"), jobless.getCustomName());
    }

    /** {@code new EntityVillager(world)} is a farmer in 1.12.2. */
    @Test
    void aVillagerAModMakesIsAFarmer() {
        var made = new Villager(EntityType.VILLAGER, level);
        org.kylebeep.legacyconnector.core.EntityKinds.made(made);
        view(made).setProfession(0);
        assertSame(VillagerProfession.FARMER, made.getVillagerData().getProfession());
    }

    /** getHorseArmorType asks the stack first and the number only without one; no write to the number touches the item. */
    @Test
    void theArmoursNumberLeavesTheArmour() throws ReflectiveOperationException {
        var horse = new Horse(EntityType.HORSE, level);
        horse.setBodyArmorItem(named(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR));
        DataParameter<Integer> number = key(EntityHorse.class, "HORSE_ARMOR");
        var view = new EntityHorse(horse) {};
        for (int i : new int[] {2, 0}) {
            view.getDataManager().set(number, i);
            assertTrue(net.minecraft.world.item.ItemStack.matches(named(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR), horse.getBodyArmorItem()), "after " + i);
        }
        var bare = new Horse(EntityType.HORSE, level);
        var other = new EntityHorse(bare) {};
        acts(other, EntityHorse.class, "HORSE_ARMOR", 3, () -> bare.getBodyArmorItem().is(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR));
        assertSame(HorseArmorType.DIAMOND, other.getHorseArmorType());
        other.getDataManager().set(number, 0);
        assertTrue(bare.getBodyArmorItem().isEmpty());
    }

    @Test
    void aLlamasCarpetIsDyedNotLost() throws ReflectiveOperationException {
        var llama = new Llama(EntityType.LLAMA, level);
        llama.setBodyArmorItem(named(net.minecraft.world.item.Items.WHITE_CARPET));
        DataParameter<Integer> colour = key(EntityLlama.class, "DATA_COLOR_ID");
        var view = new EntityLlama(llama) {};
        view.getDataManager().set(colour, 14);
        assertTrue(net.minecraft.world.item.ItemStack.matches(named(net.minecraft.world.item.Items.RED_CARPET), llama.getBodyArmorItem()));
        view.getDataManager().set(colour, -1);
        assertFalse(llama.getBodyArmorItem().isEmpty());
        var bare = new Llama(EntityType.LLAMA, level);
        var other = new EntityLlama(bare) {};
        other.getDataManager().set(colour, 14);
        assertSame(DyeColor.RED, bare.getSwag());
        other.getDataManager().set(colour, -1);
        assertTrue(bare.getBodyArmorItem().isEmpty());
    }
}
