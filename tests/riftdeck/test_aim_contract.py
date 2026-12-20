from pathlib import Path

game = Path('src/g_game.cpp').read_text()
dispatch = Path('src/d_main.cpp').read_text()
menu = Path('wadsrc/static/menudef.txt').read_text()
launcher = Path('android/app/src/main/java/org/riftdeck/app/ProfileOptions.java').read_text()
activity = Path('android/app/src/main/java/org/riftdeck/app/GameActivity.java').read_text()
assert 'unbound_aim_pitch(unbound_aim_mode, look)' in game
assert 'unbound_aim_centre(previousAimMode, aimMode, offLevel)' in game
assert 'aimPlayer->Angles.Pitch != nullAngle' in game
assert 'cmd->buttons &= ~(BT_LOOKDOWN | BT_LOOKUP)' in game
assert 'aimMode && buttonMap.ButtonDown(Button_Klook)' in game
assert 'aimMode && !buttonMap.ButtonDown(Button_Mlook) && !freelook' in game
assert 'LocalViewPitch = 0;' in game
assert 'if (!demoplayback && unbound_aim_mode == 0) ev->y = 0;' in dispatch
assert '"unbound_aim_mode", "UnboundAimModes"' in menu
assert '"unbound_quick_save_aim"' in menu
assert '"+unbound_aim_mode"' in launcher
assert 'void saveQuickAimSettings(int mode, float autoaim, boolean modeChanged, boolean autoaimChanged, boolean notify)' in activity
assert 'RiftDeckTouch::SaveAimSettings(aimMode, float(requestedAutoaim), savedAimMode != aimMode' in game
angle = game.split('void G_AddViewAngle (int yaw, bool mouse)', 1)[1].split('\n}', 1)[0]
assert 'unbound_aim_mode' not in angle
assert 'aimMode == 0 ? 35.f' in game
assert 'unbound_aim_freelook_flags(aimMode, netgame, demoplayback' in game
assert 'unbound_aim_autoaim_flags(netgame, demoplayback' in game
assert '"+autoaim", "35"' in launcher
assert '"unbound_freelook_autoaim"' in menu
print('PASS: aiming input, menu and persistence integration contract')
