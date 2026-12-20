#include <fluidsynth.h>
#include <stddef.h>

/* Optional soundfont argument exercises actual MIDI synthesis. */
int main(int argc, char **argv)
{
    fluid_settings_t *settings = new_fluid_settings();
    if (!settings) return 1;
    if (fluid_settings_setnum(settings, "synth.sample-rate", 44100.0) != 1) return 2;
    fluid_synth_t *synth = new_fluid_synth(settings);
    if (!synth) return 3;
    if (argc > 1 && fluid_synth_sfload(synth, argv[1], 1) == FLUID_FAILED) return 4;
    if (argc > 1 && fluid_synth_noteon(synth, 0, 60, 100) != FLUID_OK) return 5;
    float left[1024], right[1024];
    if (fluid_synth_write_float(synth, 1024, left, 0, 1, right, 0, 1) != FLUID_OK) return 6;
    if (argc > 1) {
        size_t i;
        for (i = 0; i < 1024; ++i) if (left[i] != 0.0f || right[i] != 0.0f) break;
        if (i == 1024) return 7;
    }
    delete_fluid_synth(synth);
    delete_fluid_settings(settings);
    return 0;
}
