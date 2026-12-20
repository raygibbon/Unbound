package org.riftdeck.app;
import java.util.HashMap;
import java.util.Map;
public final class PhysicalBindingsTest {
    public static void main(String[] args) {
        PhysicalBindings profile=new PhysicalBindings();
        if(profile.values[0][0]!=0x1bf || profile.values[1][4]!=0x1c0) throw new AssertionError("defaults");
        profile.assign(0,0,0x1c0);
        if(profile.values[0][0]!=0x1c0 || profile.values[0][2]!=0x1bf) throw new AssertionError("swap conflict");
        if(profile.values[1][4]!=0x1c0) throw new AssertionError("menu changed");
        profile.assign(0,1,0); if(profile.values[0][1]!=0) throw new AssertionError("clear");
        Map<String,Object> saved=new HashMap<>();
        for(int c=0;c<2;c++) for(int i=0;i<PhysicalBindings.KEYS[c].length;i++)
            saved.put("physical."+PhysicalBindings.CONTEXT[c]+"."+PhysicalBindings.KEYS[c][i],profile.values[c][i]);
        PhysicalBindings reload=PhysicalBindings.read(saved);
        if(reload.values[0][0]!=0x1c0 || reload.values[0][2]!=0x1bf || reload.values[0][1]!=0) throw new AssertionError("roundtrip");
        reload.assign(0,0,0x1ca); if(PhysicalBindings.read(saved).values[0][0]!=0x1c0) throw new AssertionError("cancel mutated data");
        saved.put("physical.game.fire",9999); if(PhysicalBindings.read(saved).values[0][0]!=0x1bf) throw new AssertionError("invalid recovery");
        reload.reset(0); if(reload.values[0][0]!=0x1bf || reload.values[1][4]!=0x1c0) throw new AssertionError("reset");
        String[] tokens=profile.arguments(); if(!tokens[0].equals("+physical_game_fire") || !tokens[1].equals("448")) throw new AssertionError("launch args");
        System.out.println("PASS: physical binding defaults, swap, persistence and isolation");
    }
}
