package org.riftdeck.app;

import java.util.Map;

/** Physical source buttons mapped to existing engine gamepad actions. */
final class PhysicalBindings {
    static final String[][] KEYS = {
        {"fire","altfire","use","jump","crouch","reload","weapon_prev","weapon_next","inventory_prev","inventory_next","inventory_use","automap","pause","menu"},
        {"up","down","left","right","confirm","back","pause"}
    };
    static final String[][] LABELS = {
        {"Fire","Secondary fire","Interact","Jump","Crouch","Reload","Previous weapon","Next weapon","Previous inventory","Next inventory","Use inventory","Automap","Pause","Open menu"},
        {"Navigate up","Navigate down","Navigate left","Navigate right","Confirm","Back","Pause / resume"}
    };
    static final int[][] DEFAULTS = {
        {0x1bf,0x1be,0x1c0,0x1c3,0x1c1,0x1c2,0x1bc,0x1bd,0x1b6,0x1b7,0x1b5,0x1b9,0x1c8,0x1b8},
        {0x1b4,0x1b5,0x1b6,0x1b7,0x1c0,0x1c1,0x1b8}
    };
    static final String[] CONTEXT={"game","menu"};
    final int[][] values={DEFAULTS[0].clone(),DEFAULTS[1].clone()};
    int leftDeadzone,rightDeadzone,moveSensitivity=100,turnSensitivity=100,lookSensitivity=100;
    int triggerPress=25,triggerRelease=18;
    boolean invertX,invertY,swapSticks,customTrigger;
    private static int number(Map<String,?> saved,String key,int fallback,int lo,int hi) {
        Object v=saved.get("physical."+key);return v instanceof Integer ? Math.max(lo,Math.min(hi,(Integer)v)) : fallback;
    }
    private static boolean bool(Map<String,?> saved,String key) { return Boolean.TRUE.equals(saved.get("physical."+key)); }
    static PhysicalBindings read(Map<String,?> saved) {
        PhysicalBindings out=new PhysicalBindings();
        for(int c=0;c<2;c++) for(int i=0;i<KEYS[c].length;i++) {
            Object v=saved.get("physical."+CONTEXT[c]+"."+KEYS[c][i]);
            if(v instanceof Integer && valid((Integer)v)) out.values[c][i]=(Integer)v;
        }
        out.leftDeadzone=number(saved,"left_deadzone",0,0,85);out.rightDeadzone=number(saved,"right_deadzone",0,0,85);
        out.moveSensitivity=number(saved,"move_sensitivity",100,25,300);out.turnSensitivity=number(saved,"turn_sensitivity",100,25,300);
        out.lookSensitivity=number(saved,"look_sensitivity",100,25,300);
        out.triggerPress=number(saved,"trigger_press",25,5,95);out.triggerRelease=Math.min(out.triggerPress,number(saved,"trigger_release",18,0,90));
        out.customTrigger=bool(saved,"custom_trigger");
        out.invertX=bool(saved,"invert_x");out.invertY=bool(saved,"invert_y");out.swapSticks=bool(saved,"swap_sticks");
        return out;
    }
    static boolean valid(int key) { return key==0 || (key>=0x108 && key<=0x1ca); }
    void assign(int context,int action,int key) {
        if(context<0||context>1||action<0||action>=values[context].length||!valid(key)) return;
        int previous=values[context][action];
        if(key!=0) for(int i=0;i<values[context].length;i++)
            if(i!=action && values[context][i]==key) values[context][i]=previous;
        values[context][action]=key;
    }
    void reset(int context) { values[context]=DEFAULTS[context].clone(); }
    String[] arguments() {
        int n=(KEYS[0].length+KEYS[1].length+11)*2; String[] out=new String[n];int j=0;
        for(int c=0;c<2;c++) for(int i=0;i<KEYS[c].length;i++) {
            out[j++]="+physical_"+CONTEXT[c]+"_"+KEYS[c][i]; out[j++]=Integer.toString(values[c][i]);
        }
        String[] names={"left_deadzone","right_deadzone","move_sensitivity","turn_sensitivity","look_sensitivity","invert_x","invert_y","swap_sticks","custom_trigger","trigger_press","trigger_release"};
        String[] settings={Float.toString(leftDeadzone/100f),Float.toString(rightDeadzone/100f),Float.toString(moveSensitivity/100f),Float.toString(turnSensitivity/100f),Float.toString(lookSensitivity/100f),invertX?"true":"false",invertY?"true":"false",swapSticks?"true":"false",customTrigger?"true":"false",Float.toString(triggerPress/100f),Float.toString(triggerRelease/100f)};
        for(int i=0;i<names.length;i++) { out[j++]="+physical_"+names[i];out[j++]=settings[i]; }
        return out;
    }
    static String name(int key) {
        String[] standard={"D-pad up","D-pad down","D-pad left","D-pad right","Start","Select","Left stick click","Right stick click","Left shoulder","Right shoulder","Left trigger","Right trigger","A / south","B / east","X / west","Y / north","Paddle 1","Paddle 2","Paddle 3","Paddle 4","Guide","Extra","Touchpad"};
        if(key==0) return "Unassigned";
        if(key>=0x1b4 && key<=0x1ca) return standard[key-0x1b4];
        if(key>=0x108 && key<0x188) return "Joystick button " + (key-0x108+1);
        return "Input " + key;
    }
}
