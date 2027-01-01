var o = "";
o += P("after restart", function () { sp1 = realPlayer("Ext"); if (L18) level.setChunkForced(0, 0, true); return pstate(sp1); });
o += P("the dead one after restart", function () { return pstate(realPlayer("Dier")); });
o;
