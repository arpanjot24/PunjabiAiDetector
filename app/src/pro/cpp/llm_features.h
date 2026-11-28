#pragma once
#include "llama.h"

// Fills out[5] with predictability features of text. Returns 0 on success, <0 on error.
int llm_features(llama_context *ctx, const llama_vocab *vocab, const char *text, int text_len, float out[5]);
