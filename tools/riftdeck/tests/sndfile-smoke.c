/* Exercise Android's dynamic loader and libsndfile with generated fixtures. */
#include <dlfcn.h>
#include <stdio.h>
#include <sndfile.h>
int main(int argc, char **argv) {
    if (argc != 2) return 2;
    void *lib = dlopen("libsndfile.so", RTLD_NOW | RTLD_LOCAL);
    if (!lib) { fprintf(stderr, "dlopen: %s\n", dlerror()); return 3; }
    SNDFILE *(*open_file)(const char *, int, SF_INFO *) = dlsym(lib, "sf_open");
    sf_count_t (*read_float)(SNDFILE *, float *, sf_count_t) = dlsym(lib, "sf_read_float");
    int (*close_file)(SNDFILE *) = dlsym(lib, "sf_close");
    if (!open_file || !read_float || !close_file) return 4;
    SF_INFO info = {0}; SNDFILE *file = open_file(argv[1], SFM_READ, &info);
    if (!file) { fprintf(stderr, "cannot decode %s\n", argv[1]); return 5; }
    float samples[4096]; sf_count_t n, total = 0; int nonzero = 0;
    while ((n = read_float(file, samples, 4096)) > 0) {
        total += n; for (sf_count_t i = 0; i < n; ++i) if (samples[i] > 0.00001f || samples[i] < -0.00001f) nonzero = 1;
    }
    close_file(file); dlclose(lib);
    if (!total || !nonzero || !info.samplerate || !info.channels) return 6;
    printf("PASS %s: %lld nonzero PCM samples at %d Hz\n", argv[1], (long long)total, info.samplerate);
    return 0;
}
