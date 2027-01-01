#!/bin/bash
# gives TF2 Stuff Reloaded weapons by data name into the hotbar (slot 0...): tools/dev/tf2give.sh medigun pomson ...
cd "$(dirname "$0")/../.." || exit 1
names="["; for n in "$@"; do names="$names'$n',"; done; names="$names]"
tools/dev/js.sh "(function(){var r='none';server.executeBlocking(function(){var CL=Java.type('org.kylebeep.legacyconnector.v1_12_2.Platform1122').class.getClassLoader();var IF=CL.loadClass('rafradek.TF2weapons.item.ItemFromData');var S=Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122');var inv=server.getPlayerList().getPlayers().get(0).getInventory();var names=$names;var out=[];for(var i=0;i<names.length;i++){var ms=S.toModern(IF.getMethod('getNewStack',Java.type('java.lang.String').class).invoke(null,names[i]));inv.setItem(i,ms);out.push(String(ms.getItem()));}r='gave '+out.join(' ');});return r;})()"
