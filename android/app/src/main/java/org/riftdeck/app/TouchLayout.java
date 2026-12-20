package org.riftdeck.app;

/** Normalized centers shared by the launcher editor and native CVAR names. */
final class TouchLayout {
    static final String[] NAMES = {"move", "fire", "altfire", "use", "jump", "crouch", "next", "pause", "menu", "strafe", "camera", "visibility"};
    static final String[] LABELS = {"MOVE", "FIRE", "ALT", "USE", "JUMP", "CROUCH", "WEAPON", "PAUSE", "MENU", "STRAFE", "CAMERA", "VISIBILITY"};
    static final int[] DEFAULT_X = {150, 880, 960, 700, 880, 780, 810, 960, 960, 150, 600, 500};
    static final int[] DEFAULT_Y = {600, 680, 500, 680, 360, 500, 180, 100, 230, 370, 850, 100};
    static final String[] MENU_NAMES = {"dpad", "confirm", "back"};
    static final String[] MENU_LABELS = {"D-PAD", "CONFIRM", "BACK"};
    final boolean menu;
    int globalOpacity = 35;
    final int[] x = DEFAULT_X.clone(), y = DEFAULT_Y.clone();
    final int[] scale = new int[NAMES.length], opacity = new int[NAMES.length];
    final boolean[] enabled = new boolean[NAMES.length];
    TouchLayout() { this(false); }
    TouchLayout(boolean menu) { this.menu = menu; if (menu) for (int i=0;i<3;i++) x[i]=y[i]=-1; java.util.Arrays.fill(scale, 100); java.util.Arrays.fill(opacity, 100); java.util.Arrays.fill(enabled, true); }
    void reset(int i) { x[i] = menu ? -1 : DEFAULT_X[i]; y[i] = menu ? -1 : DEFAULT_Y[i]; scale[i] = opacity[i] = 100; enabled[i] = true; }
    void resetAll() { for (int i = 0; i < count(); i++) reset(i); }
    int count() { return menu ? 3 : NAMES.length; }
    String[] labels() { return menu ? MENU_LABELS : LABELS; }
    static int clamp(int value) { return Math.max(0, Math.min(1000, value)); }
    String[] arguments() {
        String[] args = new String[NAMES.length * 10];
        for (int i = 0; i < NAMES.length; i++) {
            args[i * 10] = "+touch_" + NAMES[i] + "_x"; args[i * 10 + 1] = Float.toString(clamp(x[i]) / 1000f);
            args[i * 10 + 2] = "+touch_" + NAMES[i] + "_y"; args[i * 10 + 3] = Float.toString(clamp(y[i]) / 1000f);
            args[i * 10 + 4] = "+touch_" + NAMES[i] + "_scale"; args[i * 10 + 5] = Float.toString(Math.max(50, Math.min(200, scale[i])) / 100f);
            args[i * 10 + 6] = "+touch_" + NAMES[i] + "_opacity"; args[i * 10 + 7] = Float.toString(Math.max(5, Math.min(100, opacity[i])) / 100f);
            args[i * 10 + 8] = "+touch_" + NAMES[i] + "_enabled"; args[i * 10 + 9] = enabled[i] ? "true" : "false";
        }
        return args;
    }
    String[] menuArguments() {
        String[] args = new String[32];
        args[0] = "+touch_menu_controls_opacity"; args[1] = Float.toString(globalOpacity / 100f);
        for (int i=0;i<3;i++) {
            String key = "+touch_menuctrl_" + MENU_NAMES[i]; int j = 2+i*10;
            args[j]=key+"_x"; args[j+1]=x[i]<0 ? "-1" : Float.toString(clamp(x[i])/1000f);
            args[j+2]=key+"_y"; args[j+3]=y[i]<0 ? "-1" : Float.toString(clamp(y[i])/1000f);
            args[j+4]=key+"_scale"; args[j+5]=Float.toString(Math.max(50,Math.min(200,scale[i]))/100f);
            args[j+6]=key+"_opacity"; args[j+7]=Float.toString(Math.max(5,Math.min(100,opacity[i]))/100f);
            args[j+8]=key+"_enabled"; args[j+9]=enabled[i]?"true":"false";
        }
        return args;
    }
    boolean canPlace(int selected, int newX, int newY) {
        for (int i = 0; i < count(); i++) if (i != selected && x[i] >= 0 && y[i] >= 0) {
            long dx = (long)clamp(newX) - x[i], dy = (long)clamp(newY) - y[i];
            if (dx * dx + dy * dy < 2500) return false;
        }
        return true;
    }
}
