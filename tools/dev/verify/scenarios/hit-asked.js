// A part of ForgeMultipart (1.7.10 and 1.12.2) that reads Minecraft.objectMouseOver while the game asks it where a look hits it, and what the layer still
// holds of that object. Loaded by the hit-asked* scenarios after multipart-saved.js; the part stands on the client only, beside a real cover.
var apSaw = {}, apDeep = 0, apMost = 0;
function apMouse() {
    var M = msT(msOld ? 'legacyconnector.v1_7_10.net.minecraft.client.Minecraft' : 'legacyconnector.v1_12_2.net.minecraft.client.Minecraft');
    return M.mcc$get$objectMouseOver(M.getMinecraft());
}
function apName(h) { return h == null ? 'nothing' : String(h.getClass().getSimpleName()); }
function apPut() {
    var type = msOld ? 'lctest:asker' : new (msT('legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation'))('lctest', 'asker');
    var Part = Java.extend(msT('codechicken.multipart.TMultiPart'), {
        getType: function() { return type; },
        collisionRayTrace: function(from, to) {
            apDeep++;
            apMost = Math.max(apMost, apDeep);
            try { if (apDeep < 25) apSaw[apName(apMouse())] = true; } finally { apDeep--; }
            return null;
        }
    });
    var t = msTile(mc.level, 0, 150, 0);
    t.addPart_do(new Part());
    return 'parts here ' + t.jPartList().size();
}
function apSay() { return 'deep ' + apMost + ' saw ' + Object.keys(apSaw).sort().join(','); }
// what the layer keeps of the last look, read from its field so that nothing is made by asking
function apKept() {
    var f = msT(msOld ? 'org.kylebeep.legacyconnector.v1_7_10.client.LegacyHits' : 'org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122').class.getDeclaredField('HIT');
    f.setAccessible(true);
    var hits = f.get(null), g = hits.getClass().getDeclaredField('old');
    g.setAccessible(true);
    return (mc.level == null ? 'no world' : 'in the world') + ', kept ' + apName(g.get(hits).get());
}
'asking part'
