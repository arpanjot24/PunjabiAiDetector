// Predictability features of a text under an LLM; must match scratch feats.py (llama-cpp-python) used for training:
// [mean token log-prob, std of log-prob, mean entropy, -mean_lp/mean_entropy, fraction of tokens that were the top-1 guess]
#include "llm_features.h"
#include <cmath>
#include <vector>

#pragma clang diagnostic ignored "-Wdeprecated-declarations"

static const int MAX_TOKENS = 600;
static const int CHUNK = 64;  // decode in chunks so logits memory stays ~64 x vocab floats

int llm_features(llama_context *ctx, const llama_vocab *vocab, const char *text, int text_len, float out[5]) {
    std::vector<llama_token> toks(MAX_TOKENS + 1);
    int n = llama_tokenize(vocab, text, text_len, toks.data() + 1, MAX_TOKENS, false, false);
    if (n < 0) {  // buffer too small: tokenize fully, then keep the first tokens like training does
        toks.resize(1 - n);
        n = llama_tokenize(vocab, text, text_len, toks.data() + 1, -n, false, false);
        if (n < 0) return -3;
    }
    toks[0] = llama_vocab_bos(vocab);
    n = std::min(n + 1, MAX_TOKENS);
    if (n < 2) return -1;

    llama_memory_clear(llama_get_memory(ctx), true);
    const int nv = llama_vocab_n_tokens(vocab);
    double sum_lp = 0, sum_lp2 = 0, sum_ent = 0, top1 = 0;
    llama_batch batch = llama_batch_init(CHUNK, 0, 1);
    for (int start = 0; start < n - 1; start += CHUNK) {
        int len = std::min(CHUNK, n - 1 - start);  // positions start..start+len-1 predict the next token
        batch.n_tokens = len;
        for (int j = 0; j < len; j++) {
            batch.token[j] = toks[start + j];
            batch.pos[j] = start + j;
            batch.n_seq_id[j] = 1;
            batch.seq_id[j][0] = 0;
            batch.logits[j] = 1;
        }
        if (llama_decode(ctx, batch) != 0) { llama_batch_free(batch); return -2; }
        for (int j = 0; j < len; j++) {
            const float *lg = llama_get_logits_ith(ctx, j);
            float mx = lg[0]; int arg = 0;
            for (int k = 1; k < nv; k++) if (lg[k] > mx) { mx = lg[k]; arg = k; }
            double z = 0, ez = 0;
            for (int k = 0; k < nv; k++) { double e = std::exp((double) lg[k] - mx); z += e; ez += e * lg[k]; }
            double lse = std::log(z) + mx;
            int tgt = toks[start + j + 1];
            double lp = lg[tgt] - lse;
            sum_lp += lp; sum_lp2 += lp * lp;
            sum_ent += lse - ez / z;  // entropy = logZ - E[logit]
            if (arg == tgt) top1 += 1;
        }
    }
    llama_batch_free(batch);
    const double m = n - 1, mean = sum_lp / m, ent = sum_ent / m;
    out[0] = (float) mean;
    out[1] = (float) std::sqrt(std::max(0.0, sum_lp2 / m - mean * mean));
    out[2] = (float) ent;
    out[3] = (float) (-mean / ent);
    out[4] = (float) (top1 / m);
    return 0;
}
