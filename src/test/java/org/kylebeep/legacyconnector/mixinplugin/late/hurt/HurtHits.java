package org.kylebeep.legacyconnector.mixinplugin.late.hurt;

import java.util.List;
import java.util.Stack;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingDamageEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Hits through the game's own {@code hurt} and {@code actuallyHurt} with the mixins of {@link HurtRun} in them; prints the health each costs. */
public final class HurtHits {
    private HurtHits() {}

    private static CombatTracker TRACKER;
    private static ServerLevel level;
    private static DamageSource source;

    /** A mob whose armor takes half and whose enchantments take one point. */
    public static class Mob extends LivingEntity {
        float health, hearts;

        Mob() {
            super(null, null);
        }

        void direct(float amount) {
            actuallyHurt(source, amount);
        }

        @Override
        public boolean isInvulnerableTo(DamageSource source) {
            return false;
        }

        @Override
        public float getHealth() {
            return health;
        }

        @Override
        public void setHealth(float to) {
            health = to;
        }

        @Override
        public float getAbsorptionAmount() {
            return hearts;
        }

        @Override
        protected void internalSetAbsorptionAmount(float to) {
            hearts = to;
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 100;
        }

        /** Half of the hit. */
        @Override
        protected float getDamageAfterArmorAbsorb(DamageSource source, float amount) {
            return amount * 0.5F;
        }

        /** One point, taken off as the game takes its enchantments off. */
        @Override
        protected float getDamageAfterMagicAbsorb(DamageSource source, float amount) {
            float left = Math.max(amount - 1, 0);
            damageContainers.peek().setReduction(DamageContainer.Reduction.ENCHANTMENTS, amount - left);
            return left;
        }

        @Override
        public CombatTracker getCombatTracker() {
            return TRACKER;
        }

        @Override
        public void gameEvent(Holder<GameEvent> event) {}

        @Override
        public Iterable<ItemStack> getArmorSlots() {
            return List.of();
        }

        @Override
        public ItemStack getItemBySlot(EquipmentSlot slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

        @Override
        public boolean isDeadOrDying() {
            return false;
        }

        @Override
        public boolean isSleeping() {
            return false;
        }

        @Override
        public boolean hasEffect(Holder<MobEffect> effect) {
            return false;
        }

        @Override
        public java.util.Collection<MobEffectInstance> getActiveEffects() {
            return List.of();
        }

        @Override
        public EntityType<?> getType() {
            return EntityType.PIG;
        }

        @Override
        public boolean isDamageSourceBlocked(DamageSource by) {
            return false;
        }

        @Override
        public void knockback(double strength, double x, double z) {}

        @Override
        public void indicateDamage(double x, double z) {}

        @Override
        protected void playHurtSound(DamageSource by) {}

        @Override
        public void makeSound(SoundEvent sound) {}

        @Override
        public HumanoidArm getMainArm() {
            return HumanoidArm.RIGHT;
        }
    }

    /** A mod's mob that takes half of every hit. */
    public static class Halving extends Mob {
        @Override
        protected void actuallyHurt(DamageSource by, float amount) {
            super.actuallyHurt(by, amount * 0.5F);
        }
    }

    /** A mod's mob that takes every hit in two halves. */
    public static class Twice extends Mob {
        @Override
        protected void actuallyHurt(DamageSource by, float amount) {
            super.actuallyHurt(by, amount * 0.5F);
            super.actuallyHurt(by, amount * 0.5F);
        }
    }

    /** A 1.21.1 mod's mob: it changes the container and passes the amount on as it got it. */
    public static class Modern extends Mob {
        @Override
        protected void actuallyHurt(DamageSource by, float amount) {
            damageContainers.peek().setNewDamage(6);
            super.actuallyHurt(by, amount);
        }
    }

    /** Dies like any mob and notes what it was asked. */
    public static class Mortal extends Mob {
        List<String> asked;

        @Override
        public boolean isDeadOrDying() {
            return health <= 0;
        }

        @Override
        protected SoundEvent getDeathSound() {
            asked.add("sound");
            return null;
        }

        @Override
        public void makeSound(SoundEvent sound) {
            asked.add("played");
        }

        @Override
        public void die(DamageSource by) {
            asked.add("die");
        }
    }

    /** A mod's mob whose {@code canBreatheUnderwater()} the loader has renamed; the layer's mixin asks it. */
    public static class Diver extends Mob {
        public boolean lc$breathesUnderwater() {
            return true;
        }
    }

    public static class Someone extends Player {
        float health, hearts;

        Someone() {
            super(null, BlockPos.ZERO, 0, null);
        }

        void direct(float amount) {
            actuallyHurt(source, amount);
        }

        @Override
        public boolean isInvulnerableTo(DamageSource source) {
            return false;
        }

        @Override
        public float getHealth() {
            return health;
        }

        @Override
        public void setHealth(float to) {
            health = to;
        }

        @Override
        public float getAbsorptionAmount() {
            return hearts;
        }

        @Override
        protected void internalSetAbsorptionAmount(float to) {
            hearts = to;
        }

        @Override
        public double getAttributeValue(Holder<Attribute> attribute) {
            return 100;
        }

        /** Half of the hit. */
        @Override
        protected float getDamageAfterArmorAbsorb(DamageSource source, float amount) {
            return amount * 0.5F;
        }

        /** One point, taken off as the game takes its enchantments off. */
        @Override
        protected float getDamageAfterMagicAbsorb(DamageSource source, float amount) {
            float left = Math.max(amount - 1, 0);
            damageContainers.peek().setReduction(DamageContainer.Reduction.ENCHANTMENTS, amount - left);
            return left;
        }

        @Override
        public CombatTracker getCombatTracker() {
            return TRACKER;
        }

        @Override
        public void gameEvent(Holder<GameEvent> event) {}

        @Override
        public Iterable<ItemStack> getArmorSlots() {
            return List.of();
        }

        @Override
        public ItemStack getItemBySlot(EquipmentSlot slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

        @Override
        public void awardStat(net.minecraft.resources.ResourceLocation stat, int by) {}

        @Override
        public void causeFoodExhaustion(float by) {}

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    public static class Tracker extends CombatTracker {
        Tracker() {
            super(null);
        }

        @Override
        public void recordDamage(DamageSource by, float amount) {}
    }

    public static class Place extends ServerLevel {
        Place() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public void broadcastDamageEvent(Entity entity, DamageSource by) {}

        @Override
        public long getGameTime() {
            return 0;
        }
    }

    private static <T extends LivingEntity> T made(Class<T> type) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        Allocated.set(mob, Entity.class, "level", level);
        Allocated.set(mob, LivingEntity.class, "damageContainers", new Stack<DamageContainer>());
        Allocated.set(mob, LivingEntity.class, "walkAnimation", new WalkAnimationState());
        return mob;
    }

    private static Mob mob(Class<? extends Mob> type) throws ReflectiveOperationException {
        Mob mob = made(type);
        mob.health = 100;
        return mob;
    }

    private static String lost(Class<? extends Mob> type) throws ReflectiveOperationException {
        Mob mob = mob(type);
        boolean hit = mob.hurt(source, 10);
        return (100 - mob.health) + (hit ? "" : " no hit");
    }

    private static void print(String name, Object value) {
        System.out.println("HIT " + name + "=" + value);
        HurtModes.reset();
    }

    private static <T extends Event> String with(Class<T> type, Consumer<T> handler, Class<? extends Mob> mob) throws ReflectiveOperationException {
        NeoForge.EVENT_BUS.addListener(type, handler);
        try {
            return lost(mob);
        } finally {
            NeoForge.EVENT_BUS.unregister(handler);
        }
    }

    /** The death of a mob by one hit, or by a second one in the pause after it. */
    private static List<String> death(boolean second, boolean old) throws ReflectiveOperationException {
        var field = org.kylebeep.legacyconnector.v1_20_1.migrate.MobTypes1201.class.getDeclaredField("oldMob");
        field.setAccessible(true);
        java.util.function.Predicate<LivingEntity> is = mob -> old;
        field.set(null, is);
        Mortal mob = made(Mortal.class);
        mob.asked = new java.util.ArrayList<>();
        mob.health = second ? 3 : 1;
        mob.hurt(source, 4);
        if (second) {
            mob.invulnerableTime = 20;
            mob.hurt(source, 10);
        }
        return mob.asked;
    }

    /** What the game finds of a 1.20.1 data pack in the world's folder: today's name of the item tags, and the pack's own. */
    private static String packs(java.nio.file.Path dir, boolean oldMods) throws Exception {
        var active = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.class.getDeclaredField("active");
        active.setAccessible(true);
        active.set(null, oldMods);
        var found = new java.util.TreeMap<String, net.minecraft.server.packs.repository.Pack>();
        new net.minecraft.server.packs.repository.FolderRepositorySource(dir, net.minecraft.server.packs.PackType.SERVER_DATA, net.minecraft.server.packs.repository.PackSource.WORLD,
                new net.minecraft.world.level.validation.DirectoryValidator(path -> true)).loadPacks(pack -> found.put(pack.getId(), pack));
        List<String> out = new java.util.ArrayList<>();
        for (var pack : found.values()) {
            try (var files = pack.open()) {
                for (String name : List.of("item", "items")) {
                    var at = net.minecraft.resources.ResourceLocation.parse("mod:tags/" + name + "/gems.json");
                    boolean there = files.getResource(net.minecraft.server.packs.PackType.SERVER_DATA, at) != null;
                    out.add(oldMods ? pack.getId().replaceAll("file/|\\.zip", "") + "." + name + "=" + there : "" + there);
                }
            }
        }
        return String.join(" ", out);
    }

    private static java.nio.file.Path oldPacks() throws java.io.IOException {
        var dir = java.nio.file.Files.createTempDirectory("packs");
        var files = java.util.Map.of("pack.mcmeta", "{\"pack\":{\"description\":\"x\",\"pack_format\":15}}", "data/mod/tags/items/gems.json", "{\"values\":[]}");
        try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(dir.resolve("zip.zip")))) {
            for (var file : files.entrySet()) {
                var at = dir.resolve("folder").resolve(file.getKey());
                java.nio.file.Files.createDirectories(at.getParent());
                java.nio.file.Files.writeString(at, file.getValue());
                zip.putNextEntry(new java.util.zip.ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return dir;
    }

    public static void run() throws Exception {
        GameForTests.boot();
        NeoForge.EVENT_BUS.start();
        TRACKER = Allocated.of(Tracker.class);
        level = Allocated.of(Place.class);
        source = new DamageSource(Holder.direct(new DamageType("test", 0)));

        print("plain", lost(Mob.class));
        HurtModes.head = 0.5F;
        print("head", lost(Mob.class));
        HurtModes.call = 0.5F;
        print("call", lost(Mob.class));
        HurtModes.armor = 0.5F;
        print("armor", lost(Mob.class));
        HurtModes.magic = 0.5F;
        print("magic", lost(Mob.class));
        HurtModes.head = 0.5F;
        float[] seen = {0, 0};
        print("listener", with(LivingHurtEvent.class, e -> {
            seen[0] = e.getAmount();
            e.setAmount(e.getAmount() + 2);
        }, Mob.class) + " saw " + seen[0]);
        HurtModes.head = 0.5F;
        print("damageListener", with(LivingDamageEvent.class, e -> {
            seen[1] = e.getAmount();
            e.setAmount(e.getAmount() + 2);
        }, Mob.class) + " saw " + seen[1]);
        HurtModes.head = 0.5F;
        print("cancelled", with(LivingHurtEvent.class, e -> e.setCanceled(true), Mob.class));
        HurtModes.head = 0;
        print("nothing", lost(Mob.class));
        lost(Mob.class);
        print("read", HurtModes.read);

        for (float head : new float[] {1, 0.5F}) {
            Mob mob = mob(Mob.class);
            mob.hurt(source, 4);
            float before = mob.health;
            mob.invulnerableTime = 20;
            HurtModes.head = head;
            mob.hurt(source, 10);
            print("hurtTime" + head, before - mob.health);
        }
        Mob hearts = mob(Mob.class);
        hearts.hearts = 1;
        HurtModes.head = 0.5F;
        hearts.hurt(source, 10);
        print("hearts", (100 - hearts.health) + " left " + hearts.hearts);
        Mob direct = mob(Mob.class);
        HurtModes.head = 0.5F;
        direct.direct(10);
        print("direct", 100 - direct.health);

        print("halving", lost(Halving.class));
        HurtModes.head = 0.5F;
        print("halvingHead", lost(Halving.class));
        print("twice", lost(Twice.class));
        print("modern", lost(Modern.class));

        for (float head : new float[] {1, 0.5F}) {
            Someone player = made(Someone.class);
            player.health = 100;
            HurtModes.head = head;
            player.direct(10);
            print("player" + head, (100 - player.health) + " read " + HurtModes.read);
        }
        print("deathSound", death(false, true) + " " + death(true, true) + " " + death(true, false));
        print("breath", made(Mob.class).canBreatheUnderwater() + " " + made(Diver.class).canBreatheUnderwater() + " " + made(Halving.class).canBreatheUnderwater());
        var packs = oldPacks();
        print("packs", packs(packs, true) + ", before " + packs(packs, false));
        org.apache.commons.io.FileUtils.deleteDirectory(packs.toFile());
    }
}
