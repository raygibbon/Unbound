#include "launch_spec.h"

#include <stdint.h>
#include <ctype.h>
#include <stdlib.h>
#include <string.h>

static int fail(const char **error, const char *message)
{
    if (error) *error = message;
    return -1;
}

static int present(const char *value)
{
    return value && value[0];
}

static int patch_file(const char *path)
{
    size_t len = strlen(path);
    if (len < 4 || path[len - 4] != '.') return 0;
    int a = tolower((unsigned char)path[len - 3]);
    int b = tolower((unsigned char)path[len - 2]);
    int c = tolower((unsigned char)path[len - 1]);
    return (a == 'd' && b == 'e' && c == 'h') || (a == 'b' && b == 'e' && c == 'x');
}

int rd_launch_validate(const RdLaunchSpec *spec, const char **error)
{
    size_t i;
    if (error) *error = NULL;
    if (!spec) return fail(error, "missing launch specification");
    if (!present(spec->engine_version) || strcmp(spec->engine_version, "5.0.3") != 0)
        return fail(error, "unsupported engine version");
    if (!present(spec->iwad)) return fail(error, "missing IWAD path");
    if (!present(spec->config)) return fail(error, "missing configuration path");
    if (!present(spec->save_dir)) return fail(error, "missing save directory");
    if (spec->mod_count && !spec->mods) return fail(error, "missing mod list");
    if (spec->mod_count > ((SIZE_MAX / sizeof(char *)) - 10) / 2)
        return fail(error, "too many mods");
    for (i = 0; i < spec->mod_count; ++i)
        if (!present(spec->mods[i])) return fail(error, "empty mod path");
    return 0;
}

char **rd_launch_argv(const RdLaunchSpec *spec, const char *executable,
                      const char **error)
{
    size_t i, n = 0;
    char **args;
    if (rd_launch_validate(spec, error)) return NULL;
    if (!present(executable)) { fail(error, "missing executable"); return NULL; }
    args = calloc(spec->mod_count * 2 + 10, sizeof(*args));
    if (!args) { fail(error, "out of memory"); return NULL; }
    args[n++] = (char *)executable;
    args[n++] = "-iwad"; args[n++] = (char *)spec->iwad;
    args[n++] = "-config"; args[n++] = (char *)spec->config;
    args[n++] = "-savedir"; args[n++] = (char *)spec->save_dir;
    /* UZDoom handles external DeHackEd patches separately from resource files.
       Preserve order within each group; UZDoom applies patches after resources. */
    int file_flag = 0, patch_flag = 0;
    for (i = 0; i < spec->mod_count; ++i) if (!patch_file(spec->mods[i])) {
        if (!file_flag) { args[n++] = "-file"; file_flag = 1; }
        args[n++] = (char *)spec->mods[i];
    }
    for (i = 0; i < spec->mod_count; ++i) if (patch_file(spec->mods[i])) {
        if (!patch_flag) { args[n++] = "-deh"; patch_flag = 1; }
        args[n++] = (char *)spec->mods[i];
    }
    args[n] = NULL;
    return args;
}
