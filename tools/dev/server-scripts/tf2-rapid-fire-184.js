// #184: rapid-fire weapons of TF2 Stuff Reloaded (the only jar needed in run-subtest/mods/1.12.2). Prepend lib.js. Lines TF2RATE.
// 1. Server side: a real player (ServerPlayer.doTick) always has one shot request waiting, as a client holding the button sends them; the shots are
//    counted from the clip. Expected ticks per shot = the weapon's own fire rate / 50 ms. Slow control: the rocket launcher.
// 2. Client side, as far as a server can show it: the server's slot update puts an equal copy of the stack in the hand. "asked" does what the hand
//    renderer does now (HeldStackSwap, then the item's hook with both stacks), "swapped" what 1.21.1 does alone (the hook gets the new stack twice).
var Hand = Java.type("net.minecraft.world.InteractionHand");
function out(s) { log.info("TF2RATE " + s); }
if (typeof fp === "undefined") { fp = null; RUNS = ["overdose", "smg", "rocketlauncher"]; RUN = null; }
function caps() { return Java.type("rafradek.TF2weapons.TF2weapons"); }
function S1122() { return Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122"); }
function weapon(n) { return S1122().toModern(Java.type("rafradek.TF2weapons.item.ItemFromData").getNewStack(n)); }
function data(m) { return S1122().view(m).getCapability(caps().WEAPONS_DATA_CAP, null); }
if (tick == 10) { fp = realPlayer("tf2shooter"); fp.setInvulnerable(true); fp.setGameMode(Java.type("net.minecraft.world.level.GameType").CREATIVE); }
if (fp != null && tick >= 20 && (RUN != null || RUNS.length > 0)) {
  try {
    var wrapped = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(fp);
    var cap = wrapped.getCapability(caps().WEAPONS_CAP, null);
    if (RUN == null) {
      RUN = { name: RUNS.shift(), t: 0, shots: [] };
      fp.setItemInHand(Hand.MAIN_HAND, weapon(RUN.name));
    }
    var held = fp.getItemInHand(Hand.MAIN_HAND), item = S1122().view(held).getItem();
    var LHand = Java.type("legacyconnector.v1_12_2.net.minecraft.util.EnumHand");
    var Msg = Java.type("rafradek.TF2weapons.message.TF2Message$PredictionMessage");
    if (cap.predictionList[0].isEmpty()) {
      var msg = new Msg(fp.getX(), fp.getY(), fp.getZ(), -60.0, 0.0, 1, LHand.MAIN_HAND);
      msg.target = new (Java.type("java.util.ArrayList"))();
      cap.predictionList[0].addLast(msg);
    }
    var clip = item.getClip(S1122().view(held));
    fp.doTick();
    RUN.t++;
    var now = item.getClip(S1122().view(fp.getItemInHand(Hand.MAIN_HAND)));
    if (now < clip) RUN.shots.push(RUN.t);
    if (RUN.t >= 100) {
      var n = RUN.shots.length, rate = item.getFiringSpeed(S1122().view(held), wrapped), gap = n > 1 ? (RUN.shots[n - 1] - RUN.shots[0]) / (n - 1) : -1;
      out("RESULT server " + RUN.name + " fireRate=" + rate + "ms shots=" + n + " first=" + RUN.shots[0] + " ticksPerShot=" + gap + " expected=" + rate / 50
        + " active=" + data(held).active + " cool=" + data(held).fire1Cool + " clip=" + now);
      ["asked", "swapped"].forEach(function (mode) {
        var shown = weapon(RUN.name);
        data(shown).active = 2; data(shown).fire1Cool = 100;
        var fresh = shown.copy();
        // a slot update carries no capability data
        fresh = weapon(RUN.name);
        fresh.applyComponents(shown.getComponentsPatch());
        var MS = Java.type("net.minecraft.world.item.ItemStack");
        var equal = MS.matches(shown, fresh), both = Java.type("org.kylebeep.legacyconnector.util.HeldStackSwap").hookSeesSwap(shown, fresh);
        var before = data(fresh).active;
        var dips = fresh.getItem().shouldCauseReequipAnimation(mode == "asked" && both ? shown : fresh, fresh, false);
        out("RESULT client-" + mode + " " + RUN.name + " equal=" + equal + " hookSeesSwap=" + both + " active " + before + " -> " + data(fresh).active
          + " cool=" + data(fresh).fire1Cool + " handDips=" + dips);
      });
      RUN = null;
      if (RUNS.length == 0) out("DONE");
    }
  } catch (e) { out(P("RESULT FAIL " + (RUN ? RUN.name : "?"), function () { throw e; })); RUN = null; if (RUNS.length == 0) out("DONE"); }
}
