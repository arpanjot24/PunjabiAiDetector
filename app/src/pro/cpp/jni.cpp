#include <jni.h>
#include "llm_features.h"

struct Handle { llama_model *model; llama_context *ctx; };

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_punjabiai_NativeLlm_load(JNIEnv *env, jobject, jstring path, jint threads) {
    llama_backend_init();
    const char *p = env->GetStringUTFChars(path, nullptr);
    llama_model *model = llama_model_load_from_file(p, llama_model_default_params());
    env->ReleaseStringUTFChars(path, p);
    if (!model) return 0;
    auto cp = llama_context_default_params();
    cp.n_ctx = 1024; cp.n_batch = 64; cp.n_ubatch = 64;
    cp.n_threads = threads; cp.n_threads_batch = threads;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (!ctx) { llama_model_free(model); return 0; }
    return reinterpret_cast<jlong>(new Handle{model, ctx});
}

// Text is passed as UTF-8 bytes (JNI's own string encoding mangles emoji).
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_punjabiai_NativeLlm_features(JNIEnv *env, jobject, jlong h, jbyteArray utf8) {
    auto *handle = reinterpret_cast<Handle *>(h);
    jsize len = env->GetArrayLength(utf8);
    jbyte *bytes = env->GetByteArrayElements(utf8, nullptr);
    float f[5];
    int r = llm_features(handle->ctx, llama_model_get_vocab(handle->model), reinterpret_cast<const char *>(bytes), len, f);
    env->ReleaseByteArrayElements(utf8, bytes, JNI_ABORT);
    if (r != 0) return nullptr;
    jfloatArray out = env->NewFloatArray(5);
    env->SetFloatArrayRegion(out, 0, 5, f);
    return out;
}
