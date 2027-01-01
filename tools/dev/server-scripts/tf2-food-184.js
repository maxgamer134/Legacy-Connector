// #184: foods and drinks finish their use. A real player starts using each item as the right click does (ItemStack.use) and is ticked with
// ServerPlayer.doTick, which its connection calls for a real client (ServerPlayer.tick alone never advances an item in use: that made earlier runs invalid).
// Controls: the vanilla apple must be eaten at hunger 8 and refused at full hunger. Jars in run-subtest/mods/1.12.2: TF2 Stuff Reloaded (foods that
// override onItemRightClick, drinks with an own duration and end), Random Things (bean stew: a food whose onItemUseFinish calls super).
// Lines TF2FOOD, a RESULT per trial. Prepend lib.js.
var BI = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var Hand = Java.type("net.minecraft.world.InteractionHand");
function out(s) { log.info("TF2FOOD: " + s); }
if (typeof fp === "undefined") { fp = null; TRIALS = []; TRIAL = null; EATEN = 0; }
if (tick == 10) {
  var RLoc = Java.type("net.minecraft.resources.ResourceLocation"), Stack = Java.type("net.minecraft.world.item.ItemStack");
  var add = function (name, make, hungers, eats) { hungers.forEach(function (h) { TRIALS.push({ name: name, make: make, hunger: h, eats: eats || function () { return true; } }); }); };
  var plain = function (id) { return function () { return new Stack(BI.ITEM.get(RLoc.parse(id)), 3); }; };
  add("minecraft:apple", plain("minecraft:apple"), [8, 20], function (h) { return h < 20; });
  BI.ITEM.keySet().forEach(function (k) {
    var s = "" + k;
    if (/^rafradek_tf2_weapons:(sandvich|chocolate)$/.test(s)) add(s, plain(s), [8, 20]);
    if (/^randomthings:.*stew/.test(s)) add(s, plain(s), [8]);
  });
  ["bonk", "critcola"].forEach(function (n) {
    add("tf2 " + n, function () {
      var S = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
      var m = S.toModern(Java.type("rafradek.TF2weapons.item.ItemFromData").getNewStack(n));
      m.setCount(3);
      return m;
    }, [20]);
  });
  out("trials: " + TRIALS.map(function (t) { return t.name + "@" + t.hunger; }).join(", "));
  fp = realPlayer("tf2eater");
  fp.setInvulnerable(true);
}
if (fp != null && tick >= 20) {
  if (TRIAL == null && TRIALS.length > 0) {
    TRIAL = TRIALS.shift();
    try {
      var stack = TRIAL.make();
      fp.stopUsingItem();
      fp.getInventory().clearContent();
      fp.removeAllEffects();
      fp.setHealth(10.0);
      fp.getFoodData().setFoodLevel(TRIAL.hunger);
      fp.getFoodData().setSaturation(0);
      fp.setItemInHand(Hand.MAIN_HAND, stack);
      TRIAL.r = "" + stack.use(server.overworld(), fp, Hand.MAIN_HAND).getResult();
      TRIAL.started = fp.isUsingItem();
      TRIAL.duration = stack.getUseDuration(fp);
      TRIAL.ticks = 0;
    } catch (e) { out("RESULT FAIL " + TRIAL.name + " start: " + e); TRIAL = null; }
  } else if (TRIAL != null) {
    var before = fp.isUsingItem();
    fp.doTick();
    TRIAL.ticks++;
    if (!fp.isUsingItem() || TRIAL.ticks > TRIAL.duration + 10) {
      var hand = fp.getItemInHand(Hand.MAIN_HAND);
      var finished = TRIAL.started && !fp.isUsingItem() && TRIAL.ticks >= TRIAL.duration - 1;
      var used = hand.getCount() == 2 || /bowl/.test("" + hand);
      var want = TRIAL.eats(TRIAL.hunger);
      out("RESULT " + (want ? finished && used : !TRIAL.started) + " " + TRIAL.name + "@" + TRIAL.hunger + " use=" + TRIAL.r + " started=" + TRIAL.started
        + " duration=" + TRIAL.duration + " ticks=" + TRIAL.ticks + " stillUsing=" + fp.isUsingItem() + " hand=" + hand + " food=" + fp.getFoodData().getFoodLevel()
        + " health=" + fp.getHealth() + " effects=" + fp.getActiveEffects() + " cooldown=" + fp.getCooldowns().isOnCooldown(hand.getItem()));
      TRIAL = null;
      if (TRIALS.length == 0) out("DONE");
    }
  }
}
