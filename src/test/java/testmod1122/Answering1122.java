package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Mods' monsters of 1.12.2 that answer the game's questions themselves. */
public final class Answering1122 {
    private Answering1122() {}

    /** Walks at its own speed, gives experience to its killer only, drops what it likes although the zombie it extends has a loot table. */
    public static class Own extends legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie {
        public int dropped, equipment;
        public EntityPlayer killer;

        public Own(World world) {
            super(world);
        }

        @Override
        public float getAIMoveSpeed() {
            return super.getAIMoveSpeed() * 2.0F;
        }

        @Override
        public int getExperiencePoints(EntityPlayer player) {
            killer = player;
            return player == null ? 0 : 7;
        }

        @Override
        public ResourceLocation getLootTable() {
            return new ResourceLocation("minecraft", "entities/zombie");
        }

        @Override
        public void dropLoot(boolean wasRecentlyHit, int lootingModifier, DamageSource source) {
            dropped++;
        }

        @Override
        public void dropEquipment(boolean wasRecentlyHit, int lootingModifier) {
            equipment++;
        }
    }

    /** Without a loot table: the drops are the mob's few items, then its equipment. */
    public static class Few extends legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature {
        public String order = "";

        public Few(World world) {
            super(world);
        }

        @Override
        public void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
            order += "few ";
        }

        @Override
        public void dropEquipment(boolean wasRecentlyHit, int lootingModifier) {
            order += "equipment ";
        }
    }
}
