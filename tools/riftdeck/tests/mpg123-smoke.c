#include <stdio.h>
#include <stdlib.h>
#include <mpg123.h>
int main(int argc, char **argv) {
    if (argc != 2 || mpg123_init() != MPG123_OK) return 1;
    int err; mpg123_handle *h = mpg123_new(NULL, &err);
    if (!h || mpg123_open(h, argv[1]) != MPG123_OK) return 2;
    unsigned char buf[8192]; size_t got, total = 0; int nonzero = 0, rc;
    do { rc = mpg123_read(h, buf, sizeof buf, &got); total += got; for (size_t i=0;i<got;i++) nonzero |= buf[i]; } while (rc == MPG123_OK || rc == MPG123_NEW_FORMAT);
    printf("decoded=%zu nonzero=%d result=%d\n", total, !!nonzero, rc);
    mpg123_close(h); mpg123_delete(h); mpg123_exit(); return !(total > 0 && nonzero && rc == MPG123_DONE);
}
