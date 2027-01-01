package org.kylebeep.legacyconnector.v1_8_9.bridge;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 1.8 sound event names to 1.9-1.12's ({@code "game.tnt.primed"} -> {@code "entity.tnt.primed"}): 1.9 renamed every event, 1.8 mods play them by
 * the old name ({@code world.playSoundAtEntity(entity, "game.tnt.primed", 1, 1)}). The hand-written entries below win; then the generated table
 * {@code legacyconnector/sounds-189.tsv} (all 246 events of 1.8.9's sounds.json joined to 1.12.2's by their sound files,
 * {@code tools/gen_sounds_189.py}); any other name (a mod's own {@code modid:name}) is used as given.
 */
public final class SoundNames189 {
    private SoundNames189() {}

    /** Hand-written: where the file join picks a sibling event that plays the same files. */
    private static final Map<String, String> MANUAL = Map.ofEntries(
            Map.entry("fireworks.largeBlast", "entity.firework.large_blast"),
            Map.entry("fireworks.largeBlast_far", "entity.firework.large_blast_far"),
            Map.entry("mob.guardian.idle", "entity.guardian.ambient"),
            Map.entry("note.bass", "block.note.bass"),
            Map.entry("mob.slime.big", "entity.slime.jump"),
            Map.entry("mob.slime.small", "entity.small_slime.jump"),

            Map.entry("random.click", "ui.button.click"),
            Map.entry("random.pop", "entity.item.pickup"),
            Map.entry("random.orb", "entity.experience_orb.pickup"),
            Map.entry("random.levelup", "entity.player.levelup"),
            Map.entry("random.explode", "entity.generic.explode"),
            Map.entry("random.fizz", "block.fire.extinguish"),
            Map.entry("random.bow", "entity.arrow.shoot"),
            Map.entry("random.break", "entity.item.break"),
            Map.entry("random.door_open", "block.wooden_door.open"),
            Map.entry("random.door_close", "block.wooden_door.close"),
            Map.entry("random.chestopen", "block.chest.open"),
            Map.entry("random.chestclosed", "block.chest.close"),
            Map.entry("random.anvil_use", "block.anvil.use"),
            Map.entry("random.anvil_land", "block.anvil.land"),
            Map.entry("random.anvil_break", "block.anvil.destroy"),
            Map.entry("random.eat", "entity.generic.eat"),
            Map.entry("random.burp", "entity.player.burp"),
            Map.entry("random.drink", "entity.generic.drink"),
            Map.entry("random.fuse", "entity.tnt.primed"),
            Map.entry("random.successful_hit", "entity.arrow.hit_player"),
            Map.entry("random.bowhit", "entity.arrow.hit"),
            Map.entry("random.hurt", "entity.player.hurt"),
            Map.entry("random.wood_click", "block.wood_button.click_on"),
            Map.entry("random.toast", "entity.player.levelup"),
            Map.entry("fire.fire", "block.fire.ambient"),
            Map.entry("fire.ignite", "item.flintandsteel.use"),
            Map.entry("liquid.water", "block.water.ambient"),
            Map.entry("liquid.lava", "block.lava.ambient"),
            Map.entry("liquid.lavapop", "block.lava.pop"),
            Map.entry("step.stone", "block.stone.step"),
            Map.entry("step.grass", "block.grass.step"),
            Map.entry("step.gravel", "block.gravel.step"),
            Map.entry("step.sand", "block.sand.step"),
            Map.entry("step.wood", "block.wood.step"),
            Map.entry("step.cloth", "block.cloth.step"),
            Map.entry("step.snow", "block.snow.step"),
            Map.entry("dig.stone", "block.stone.break"),
            Map.entry("dig.grass", "block.grass.break"),
            Map.entry("dig.gravel", "block.gravel.break"),
            Map.entry("dig.sand", "block.sand.break"),
            Map.entry("dig.wood", "block.wood.break"),
            Map.entry("dig.cloth", "block.cloth.break"),
            Map.entry("dig.glass", "block.glass.break"),
            Map.entry("dig.snow", "block.snow.break"),
            Map.entry("note.harp", "block.note.harp"),
            Map.entry("note.bd", "block.note.basedrum"),
            Map.entry("note.snare", "block.note.snare"),
            Map.entry("note.hat", "block.note.hat"),
            Map.entry("note.bassattack", "block.note.bass"),
            Map.entry("portal.portal", "block.portal.ambient"),
            Map.entry("portal.travel", "block.portal.travel"),
            Map.entry("portal.trigger", "block.portal.trigger"),
            Map.entry("mob.zombie.say", "entity.zombie.ambient"),
            Map.entry("mob.zombie.hurt", "entity.zombie.hurt"),
            Map.entry("mob.zombie.death", "entity.zombie.death"),
            Map.entry("mob.skeleton.say", "entity.skeleton.ambient"),
            Map.entry("mob.skeleton.hurt", "entity.skeleton.hurt"),
            Map.entry("mob.skeleton.death", "entity.skeleton.death"),
            Map.entry("mob.creeper.say", "entity.creeper.hurt"),
            Map.entry("mob.creeper.death", "entity.creeper.death"),
            Map.entry("mob.spider.say", "entity.spider.ambient"),
            Map.entry("mob.spider.death", "entity.spider.death"),
            Map.entry("mob.endermen.portal", "entity.endermen.teleport"),
            Map.entry("mob.ghast.fireball", "entity.ghast.shoot"),
            Map.entry("mob.blaze.breathe", "entity.blaze.ambient"),
            Map.entry("mob.cow.say", "entity.cow.ambient"),
            Map.entry("mob.cow.hurt", "entity.cow.hurt"),
            Map.entry("mob.pig.say", "entity.pig.ambient"),
            Map.entry("mob.pig.death", "entity.pig.death"),
            Map.entry("mob.sheep.say", "entity.sheep.ambient"),
            Map.entry("mob.chicken.say", "entity.chicken.ambient"),
            Map.entry("mob.chicken.plop", "entity.chicken.egg"),
            Map.entry("mob.wolf.bark", "entity.wolf.ambient"),
            Map.entry("mob.villager.yes", "entity.villager.yes"),
            Map.entry("mob.villager.no", "entity.villager.no"),
            Map.entry("mob.villager.haggle", "entity.villager.trading"),
            Map.entry("mob.enderdragon.growl", "entity.enderdragon.growl"),
            Map.entry("mob.wither.spawn", "entity.wither.spawn"),
            Map.entry("mob.bat.takeoff", "entity.bat.takeoff"),
            Map.entry("mob.irongolem.throw", "entity.irongolem.attack"),
            Map.entry("mob.horse.death", "entity.horse.death"),
            Map.entry("ambient.cave.cave", "ambient.cave"),
            Map.entry("game.neutral.hurt", "entity.generic.hurt"),
            Map.entry("game.hostile.hurt", "entity.generic.hurt"),
            Map.entry("game.player.hurt", "entity.player.hurt"),
            Map.entry("game.player.die", "entity.player.death"),
            Map.entry("tile.piston.out", "block.piston.extend"),
            Map.entry("tile.piston.in", "block.piston.contract"));

    private static volatile Map<String, String> generated;

    /** The 1.9-1.12 name of a 1.8 sound event name (a {@code minecraft:} prefix is allowed), or the name as given. */
    public static String modern(String name) {
        String key = name.startsWith("minecraft:") ? name.substring(10) : name;
        String m = MANUAL.get(key);
        if (m == null) m = table().get(key);
        return m != null ? m : name;
    }

    static Map<String, String> table() {
        Map<String, String> t = generated;
        if (t != null) return t;
        Map<String, String> out = new HashMap<>();
        try (var in = SoundNames189.class.getResourceAsStream("/legacyconnector/sounds-189.tsv")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] f = line.split("\t");
                    if (f.length >= 2) out.put(f[0].strip(), f[1].strip());
                }
            }
        } catch (java.io.IOException e) {
            // no table: the hand-written names only
        }
        generated = out;
        return out;
    }
}
