/* JNI bridge to RNNoise for com.hinterlay.app.audio.NeuralDenoise. */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "rnnoise.h"

typedef struct { RNNModel *model; void *blob; } Model;

JNIEXPORT jlong JNICALL
Java_com_hinterlay_app_audio_NeuralDenoise_nativeLoad(JNIEnv *env, jclass cls, jbyteArray data) {
    jsize n = (*env)->GetArrayLength(env, data);
    Model *m = calloc(1, sizeof(Model));
    if (!m) return 0;
    m->blob = malloc(n);
    if (!m->blob) { free(m); return 0; }
    (*env)->GetByteArrayRegion(env, data, 0, n, (jbyte *) m->blob);
    m->model = rnnoise_model_from_buffer(m->blob, n);
    if (!m->model) { free(m->blob); free(m); return 0; }
    /* Check the weights really load (a bad blob makes rnnoise_create fail). */
    DenoiseState *probe = rnnoise_create(m->model);
    if (!probe) { rnnoise_model_free(m->model); free(m->blob); free(m); return 0; }
    rnnoise_destroy(probe);
    return (jlong) (intptr_t) m;
}

JNIEXPORT jlong JNICALL
Java_com_hinterlay_app_audio_NeuralDenoise_nativeCreate(JNIEnv *env, jclass cls, jlong model) {
    Model *m = (Model *) (intptr_t) model;
    return m ? (jlong) (intptr_t) rnnoise_create(m->model) : 0;
}

/* Cleans [frames] frames of 480 samples (48 kHz, 16-bit scale) in place; writes each frame's speech
   probability into vad. */
JNIEXPORT void JNICALL
Java_com_hinterlay_app_audio_NeuralDenoise_nativeProcess(JNIEnv *env, jclass cls, jlong state, jfloatArray buf, jint frames, jfloatArray vad) {
    DenoiseState *st = (DenoiseState *) (intptr_t) state;
    if (!st || frames <= 0) return;
    const int n = rnnoise_get_frame_size();
    jfloat *b = (*env)->GetPrimitiveArrayCritical(env, buf, NULL);
    jfloat *v = (*env)->GetPrimitiveArrayCritical(env, vad, NULL);
    if (b && v) {
        for (int f = 0; f < frames; f++) v[f] = rnnoise_process_frame(st, b + f * n, b + f * n);
    }
    if (v) (*env)->ReleasePrimitiveArrayCritical(env, vad, v, 0);
    if (b) (*env)->ReleasePrimitiveArrayCritical(env, buf, b, 0);
}

JNIEXPORT void JNICALL
Java_com_hinterlay_app_audio_NeuralDenoise_nativeDestroy(JNIEnv *env, jclass cls, jlong state) {
    if (state) rnnoise_destroy((DenoiseState *) (intptr_t) state);
}
