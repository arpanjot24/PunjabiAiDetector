package com.example.punjabiai

/** JNI bridge to llama.cpp (app/src/pro/cpp, built by tools/build_pro_native.sh). */
object NativeLlm {
    init { System.loadLibrary("llmjni") }

    /** Returns a model handle, or 0 if the model failed to load. */
    external fun load(path: String, threads: Int): Long

    /** [mean log-prob, std, mean entropy, -mean/entropy, top-1 rate], or null on error. */
    external fun features(handle: Long, utf8: ByteArray): FloatArray?
}
