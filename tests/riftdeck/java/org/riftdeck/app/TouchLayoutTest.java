package org.riftdeck.app;
public final class TouchLayoutTest {
    public static void main(String[] args) {
        TouchLayout layout = new TouchLayout();
        String[] tokens = layout.arguments();
        int weapon = java.util.Arrays.asList(TouchLayout.NAMES).indexOf("next");
        if (weapon < 0 || java.util.Arrays.asList(TouchLayout.NAMES).contains("prev") ||
            !TouchLayout.LABELS[weapon].equals("WEAPON") || !tokens[weapon * 10].equals("+touch_next_x") ||
            !tokens[weapon * 10 + 8].equals("+touch_next_enabled")) throw new AssertionError("single weapon control and existing profile keys");
        if (tokens.length != 120 || !tokens[0].equals("+touch_move_x") || !tokens[1].equals("0.15") ||
            !tokens[82].equals("+touch_menu_y") || !tokens[92].equals("+touch_strafe_y") || !tokens[100].equals("+touch_camera_x") || !tokens[110].equals("+touch_visibility_x") || !tokens[4].equals("+touch_move_scale")) throw new AssertionError("layout tokens");
        if (layout.canPlace(0, layout.x[1], layout.y[1])) throw new AssertionError("overlap accepted");
        layout.x[0] = -200; layout.y[0] = 1200;
        if (!layout.arguments()[1].equals("0.0") || !layout.arguments()[3].equals("1.0")) throw new AssertionError("bounds");
        layout.scale[0] = 500; layout.opacity[0] = 0;
        if (!layout.arguments()[5].equals("2.0") || !layout.arguments()[7].equals("0.05")) throw new AssertionError("style bounds");
        layout.enabled[0] = false; if (!layout.arguments()[9].equals("false")) throw new AssertionError("enabled flag");
        layout.reset(0); if (layout.x[0] != TouchLayout.DEFAULT_X[0] || layout.opacity[0] != 100 || !layout.enabled[0]) throw new AssertionError("individual reset");
        layout.x[1] = 0; layout.enabled[1] = false; layout.resetAll();
        if (layout.x[1] != TouchLayout.DEFAULT_X[1] || !layout.enabled[1]) throw new AssertionError("full reset");
        TouchLayout menu = new TouchLayout(true);
        if (menu.count()!=3 || !menu.labels()[0].equals("D-PAD") || menu.x[0]!=-1) throw new AssertionError("menu defaults");
        String[] menuArgs=menu.menuArguments();
        if (!menuArgs[0].equals("+touch_menu_controls_opacity") || !menuArgs[2].equals("+touch_menuctrl_dpad_x") || !menuArgs[3].equals("-1")) throw new AssertionError("menu arguments");
        menu.x[0]=400; menu.y[0]=500; menu.scale[0]=140; menu.opacity[0]=60; menu.enabled[0]=false;
        if (!menu.menuArguments()[3].equals("0.4") || !menu.menuArguments()[11].equals("false")) throw new AssertionError("menu edit");
        if (layout.x[0]!=TouchLayout.DEFAULT_X[0]) throw new AssertionError("menu changed gameplay");
        menu.reset(0); if(menu.x[0]!=-1 || menu.y[0]!=-1 || !menu.enabled[0]) throw new AssertionError("menu reset");
        java.util.Map<String,Object> profileA=new java.util.HashMap<>(),profileB=new java.util.HashMap<>();
        profileA.put("layout.move.x",150); profileB.put("layout.move.x",420);
        TouchLayout staged=MenuLayoutStorage.read(profileA); staged.x[1]=720; staged.opacity[1]=55; staged.enabled[2]=false; staged.globalOpacity=60;
        if(MenuLayoutStorage.read(profileA).x[1]!=-1) throw new AssertionError("cancel changed saved profile");
        profileA.putAll(MenuLayoutStorage.write(staged));
        TouchLayout reloaded=MenuLayoutStorage.read(profileA);
        if(reloaded.x[1]!=720 || reloaded.opacity[1]!=55 || reloaded.enabled[2] || reloaded.globalOpacity!=60) throw new AssertionError("profile roundtrip");
        if(MenuLayoutStorage.read(profileB).x[1]!=-1 || !profileA.get("layout.move.x").equals(150)) throw new AssertionError("profile or gameplay isolation");
        profileB.putAll(MenuLayoutStorage.write(reloaded));
        if(MenuLayoutStorage.read(profileB).x[1]!=720) throw new AssertionError("profile copy");
        reloaded.resetAll(); reloaded.globalOpacity=35; profileA.putAll(MenuLayoutStorage.write(reloaded));
        if(MenuLayoutStorage.read(profileA).x[1]!=-1 || MenuLayoutStorage.read(profileB).x[1]!=720) throw new AssertionError("profile reset isolation");
        System.out.println("PASS: touch layout bounds, overlap and argument names");
    }
}
