package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.sounds.SoundSource;
import org.kylebeep.legacyconnector.core.Ids;

/**
 * The volume slider of each of the game's own sounds before 1.9, by its old name: the "category" of 1.8's sounds.json. 1.7.10's says the same for every
 * sound it has (1.8 added the guardian, the rabbit and the fire charge).
 */
final class OldSoundSliders {
    private static final Map<String, SoundSource> SLIDERS = new HashMap<>();

    static {
        put(SoundSource.MASTER, """
                gui.button.press""");
        put(SoundSource.MUSIC, """
                music.game music.game.creative music.game.end music.game.end.credits music.game.end.dragon music.game.nether music.menu""");
        put(SoundSource.RECORDS, """
                note.bass note.bassattack note.bd note.harp note.hat note.pling note.snare records.11 records.13 records.blocks records.cat
                records.chirp records.far records.mall records.mellohi records.stal records.strad records.wait records.ward""");
        put(SoundSource.WEATHER, """
                ambient.weather.rain ambient.weather.thunder""");
        put(SoundSource.BLOCKS, """
                dig.cloth dig.glass dig.grass dig.gravel dig.sand dig.snow dig.stone dig.wood fire.fire fire.ignite game.player.swim.splash
                game.tnt.primed item.fireCharge.use liquid.lava liquid.lavapop liquid.water portal.portal portal.trigger random.anvil_break
                random.anvil_land random.anvil_use random.chestclosed random.chestopen random.click random.door_close random.door_open random.explode
                random.fizz random.wood_click tile.piston.in tile.piston.out""");
        put(SoundSource.HOSTILE, """
                creeper.primed game.hostile.die game.hostile.hurt game.hostile.hurt.fall.big game.hostile.hurt.fall.small game.hostile.swim
                game.hostile.swim.splash mob.blaze.breathe mob.blaze.death mob.blaze.hit mob.creeper.death mob.creeper.say mob.enderdragon.end
                mob.enderdragon.growl mob.enderdragon.hit mob.enderdragon.wings mob.endermen.death mob.endermen.hit mob.endermen.idle
                mob.endermen.portal mob.endermen.scream mob.endermen.stare mob.ghast.affectionate_scream mob.ghast.charge mob.ghast.death
                mob.ghast.fireball mob.ghast.moan mob.ghast.scream mob.guardian.attack mob.guardian.curse mob.guardian.death mob.guardian.elder.death
                mob.guardian.elder.hit mob.guardian.elder.idle mob.guardian.flop mob.guardian.hit mob.guardian.idle mob.guardian.land.death
                mob.guardian.land.hit mob.guardian.land.idle mob.magmacube.big mob.magmacube.jump mob.magmacube.small mob.silverfish.hit
                mob.silverfish.kill mob.silverfish.say mob.silverfish.step mob.skeleton.death mob.skeleton.hurt mob.skeleton.say mob.skeleton.step
                mob.slime.attack mob.slime.big mob.slime.small mob.spider.death mob.spider.say mob.spider.step mob.wither.death mob.wither.hurt
                mob.wither.idle mob.wither.shoot mob.wither.spawn mob.zombie.death mob.zombie.hurt mob.zombie.infect mob.zombie.metal
                mob.zombie.remedy mob.zombie.say mob.zombie.step mob.zombie.unfect mob.zombie.wood mob.zombie.woodbreak mob.zombiepig.zpig
                mob.zombiepig.zpigangry mob.zombiepig.zpigdeath mob.zombiepig.zpighurt""");
        put(SoundSource.NEUTRAL, """
                game.neutral.die game.neutral.hurt game.neutral.hurt.fall.big game.neutral.hurt.fall.small game.neutral.swim game.neutral.swim.splash
                game.potion.smash minecart.base mob.bat.death mob.bat.hurt mob.bat.idle mob.bat.loop mob.bat.takeoff mob.cat.hiss mob.cat.hitt
                mob.cat.meow mob.cat.purr mob.cat.purreow mob.chicken.hurt mob.chicken.plop mob.chicken.say mob.chicken.step mob.cow.hurt mob.cow.say
                mob.cow.step mob.horse.angry mob.horse.armor mob.horse.breathe mob.horse.death mob.horse.donkey.angry mob.horse.donkey.death
                mob.horse.donkey.hit mob.horse.donkey.idle mob.horse.gallop mob.horse.hit mob.horse.idle mob.horse.jump mob.horse.land
                mob.horse.leather mob.horse.skeleton.death mob.horse.skeleton.hit mob.horse.skeleton.idle mob.horse.soft mob.horse.wood
                mob.horse.zombie.death mob.horse.zombie.hit mob.horse.zombie.idle mob.irongolem.death mob.irongolem.hit mob.irongolem.throw
                mob.irongolem.walk mob.pig.death mob.pig.say mob.pig.step mob.rabbit.death mob.rabbit.hop mob.rabbit.hurt mob.rabbit.idle
                mob.sheep.say mob.sheep.shear mob.sheep.step mob.villager.death mob.villager.haggle mob.villager.hit mob.villager.idle mob.villager.no
                mob.villager.yes mob.wolf.bark mob.wolf.death mob.wolf.growl mob.wolf.howl mob.wolf.hurt mob.wolf.panting mob.wolf.shake mob.wolf.step
                mob.wolf.whine random.bow random.bowhit step.cloth step.grass step.gravel step.ladder step.sand step.snow step.stone step.wood""");
        put(SoundSource.PLAYERS, """
                game.player.die game.player.hurt game.player.hurt.fall.big game.player.hurt.fall.small game.player.swim minecart.inside portal.travel
                random.break random.burp random.drink random.eat random.levelup random.orb random.pop random.splash random.successful_hit""");
        put(SoundSource.AMBIENT, """
                ambient.cave.cave fireworks.blast fireworks.blast_far fireworks.largeBlast fireworks.largeBlast_far fireworks.launch fireworks.twinkle
                fireworks.twinkle_far""");
    }

    private OldSoundSliders() {}

    private static void put(SoundSource slider, String names) {
        for (String name : names.trim().split("\\s+")) SLIDERS.put(Ids.normalizePath(name), slider);
    }

    /** Null for a name the game did not have. */
    static SoundSource of(String name) {
        return SLIDERS.get(Ids.normalizePath(name));
    }
}
