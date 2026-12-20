#include "launch_spec.h"
#include <assert.h>
#include <stdlib.h>
#include <string.h>

int main(void)
{
    const char *mods[] = {"mods/first file.pk3", "mods/雪 café.wad"};
    const char *error = NULL;
    RdLaunchSpec spec = {"5.0.3", "games/doom2.wad", mods, 2,
                         "packs/my pack/config.ini", "packs/my pack/saves"};
    char **argv = rd_launch_argv(&spec, "uzdoom", &error);
    assert(argv && !error);
    assert(!strcmp(argv[1], "-iwad") && !strcmp(argv[2], spec.iwad));
    assert(!strcmp(argv[7], "-file"));
    assert(!strcmp(argv[8], mods[0]) && !strcmp(argv[9], mods[1]));
    assert(!argv[10]);
    free(argv);
    const char *mixed[] = {"mods/one.pk3", "mods/first.DEH", "mods/two.wad", "mods/second.bex"};
    spec.mods = mixed; spec.mod_count = 4;
    argv = rd_launch_argv(&spec, "uzdoom", &error);
    assert(argv && !strcmp(argv[7], "-file") && !strcmp(argv[8], mixed[0]));
    assert(!strcmp(argv[9], mixed[2]) && !strcmp(argv[10], "-deh"));
    assert(!strcmp(argv[11], mixed[1]) && !strcmp(argv[12], mixed[3]) && !argv[13]);
    free(argv);
    spec.engine_version = "other";
    assert(!rd_launch_argv(&spec, "uzdoom", &error) && error);
    spec.engine_version = "5.0.3";
    spec.mods = NULL;
    assert(rd_launch_validate(&spec, &error) != 0);
    spec.mod_count = 0;
    argv = rd_launch_argv(&spec, "uzdoom", &error);
    assert(argv && !argv[7]);
    free(argv);
    return 0;
}
