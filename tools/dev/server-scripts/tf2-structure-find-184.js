// #184: where does the TF2 mod's MapGenStructure (MannCoBuilding / TF2 base) start? Calls the generators' own startAt over a chunk grid.
// usage: LIBS=lib tools/dev/run-server-script.sh tools/dev/server-scripts/tf2-structure-find-184.js 400 100
var WB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122");
if (typeof S === "undefined") {
  S = { n: 0 };
  "";
} else {
  S.n++;
  var out = "";
  if (S.n == 50) {
    var w = WB.wrap(server.overworld());
    var CL = null;
    server.overworld().getAllEntities();
    var cls = Java.type("java.lang.Class");
    var ldr = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").class.getClassLoader();
    var mod = null;
    var loaders = [ldr, T("java.lang.Thread").currentThread().getContextClassLoader()];
    var TF = null;
    for (var i = 0; i < loaders.length && TF == null; i++) { try { TF = loaders[i].loadClass("rafradek.TF2weapons.TF2weapons"); } catch (e) {} }
    out += "TF2weapons class: " + TF;
    if (TF != null) {
      var cap = TF.getField("WORLD_CAP").get(null);
      var st = w.getCapability(cap, null);
      out += "\nstorage " + st;
      ["mannCoGenerator", "tf2BaseGenerator"].forEach(function (f) {
        var g = st.getClass().getField(f).get(st);
        out += "\n" + f + " = " + g;
        var hits = [];
        for (var cx = -100; cx <= 100; cx++) for (var cz = -100; cz <= 100; cz++) {
          var s = g.mcc$startAt(w, cx, cz);
          if (s != null && hits.length < 6) hits.push(cx + "," + cz + " box=" + s.getBoundingBox() + " comps=" + s.getComponents().size());
        }
        out += "\n  starts: " + hits.join(" | ");
      });
    }
  }
  out;
}
