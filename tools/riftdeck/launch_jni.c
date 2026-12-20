#include <jni.h>
#include <stdlib.h>
#include "launch_spec.h"
#include "overlay/overlay.h"
#include <math.h>

JNIEXPORT jfloatArray JNICALL Java_org_riftdeck_app_NativeLaunch_touchCircles(
    JNIEnv *env, jclass cls, jfloatArray input, jfloat width, jfloat height, jfloat scale)
{
    RDOverlayLayout layouts[32]; jfloat packed[128], output[96];
    (void)cls;
    if (!input || !isfinite(width) || !isfinite(height) || !isfinite(scale) || width <= 0 || height <= 0 || scale <= 0)
        return NULL;
    jsize length = (*env)->GetArrayLength(env, input);
    if (length <= 0 || length > 128 || length % 4) return NULL;
    (*env)->GetFloatArrayRegion(env, input, 0, length, packed);
    if ((*env)->ExceptionCheck(env)) return NULL;
    int count = length / 4;
    for (int i = 0; i < count; ++i) {
        for (int j = 0; j < 4; ++j) if (!isfinite(packed[i * 4 + j])) return NULL;
        layouts[i] = (RDOverlayLayout){packed[i*4], packed[i*4+1], packed[i*4+2], packed[i*4+3]};
        if (layouts[i].radius < 0 || layouts[i].scale < 0) return NULL;
    }
    float requested = (width < height ? width : height) * scale;
    float unit = rd_overlay_fit_unit(layouts, count, 0, 0, width, height, requested);
    for (int i = 0; i < count; ++i) {
        RDOverlayCircle c = rd_overlay_centre(layouts[i], 0, 0, width, height, unit);
        output[i*3] = c.x; output[i*3+1] = c.y; output[i*3+2] = c.radius;
    }
    jfloatArray result = (*env)->NewFloatArray(env, count * 3);
    if (result) (*env)->SetFloatArrayRegion(env, result, 0, count * 3, output);
    return result;
}

JNIEXPORT jobjectArray JNICALL Java_org_riftdeck_app_NativeLaunch_buildArgs(
    JNIEnv *env, jclass cls, jstring iwad, jobjectArray mods, jstring config, jstring saves)
{
    (void)cls;
    jsize count = mods ? (*env)->GetArrayLength(env, mods) : 0;
    const char **paths = calloc((size_t)count + 1, sizeof(*paths));
    jstring *strings = calloc((size_t)count + 1, sizeof(*strings));
    const char *iw = NULL, *cfg = NULL, *sav = NULL, *error = NULL;
    char **argv = NULL; jobjectArray result = NULL;
    if (!paths || !strings || !iwad || !config || !saves) goto done;
    iw = (*env)->GetStringUTFChars(env, iwad, NULL);
    cfg = (*env)->GetStringUTFChars(env, config, NULL);
    sav = (*env)->GetStringUTFChars(env, saves, NULL);
    if (!iw || !cfg || !sav) goto done;
    for (jsize i = 0; i < count; ++i) {
        strings[i] = (*env)->GetObjectArrayElement(env, mods, i);
        if (!strings[i] || !(paths[i] = (*env)->GetStringUTFChars(env, strings[i], NULL))) goto done;
    }
    RdLaunchSpec spec = {"5.0.3", iw, paths, (size_t)count, cfg, sav};
    argv = rd_launch_argv(&spec, "uzdoom", &error);
    if (!argv) goto done;
    jsize length = 0; while (argv[length + 1]) ++length;
    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    if (!stringClass) goto done;
    result = (*env)->NewObjectArray(env, length, stringClass, NULL);
    for (jsize i = 0; result && i < length; ++i) {
        jstring value = (*env)->NewStringUTF(env, argv[i + 1]);
        if (!value) { result = NULL; break; }
        (*env)->SetObjectArrayElement(env, result, i, value);
        (*env)->DeleteLocalRef(env, value);
    }
done:
    if (paths && strings) for (jsize i = 0; i < count; ++i) {
        if (paths[i]) (*env)->ReleaseStringUTFChars(env, strings[i], paths[i]);
        if (strings[i]) (*env)->DeleteLocalRef(env, strings[i]);
    }
    if (iw) (*env)->ReleaseStringUTFChars(env, iwad, iw);
    if (cfg) (*env)->ReleaseStringUTFChars(env, config, cfg);
    if (sav) (*env)->ReleaseStringUTFChars(env, saves, sav);
    free(argv); free(paths); free(strings);
    if (!result && !(*env)->ExceptionCheck(env)) {
        jclass ex = (*env)->FindClass(env, "java/lang/IllegalArgumentException");
        if (ex) (*env)->ThrowNew(env, ex, error ? error : "Cannot build launch arguments");
    }
    return result;
}
