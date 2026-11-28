"""LLM predictability features for a fixed train/test sample (must match app/src/pro/cpp/llm_features.cpp).
Usage: llm_feats.py MODEL.gguf OUT.npz DATA_DIR
The Pro app head = StandardScaler + LogisticRegression fit on train_X[:, :5] / train_y."""
import os, sys, random, struct, numpy as np, pyarrow.parquet as pq
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
import train as T
from llama_cpp import Llama

D = sys.argv[3]  # data dir used by train.py
rng = random.Random(42)
data = T.load(D, rng)
train_rows, test_rows = {}, {}
for src, docs in data.items():  # same split as train.py main()
    rows, test = [], []
    for doc, cs in docs.items():
        part = test if (src != "mine" and rng.random() < 0.15) else rows
        part += [(c, T.LABEL[src], src) for c in cs]
    rng.sample(rows, min(len(rows), T.CAP))
    train_rows[src], test_rows[src] = rows, test
pick = random.Random(7)
def cut(t): return " ".join(t.split()[:100])
train = [x for s in ["sehaj", "amrit", "wikichat", "aya", "wiki", "news"] for x in pick.sample(train_rows[s], 80)]
test = [x for s in ["sehaj", "amrit", "wikichat", "aya", "wiki", "news"] for x in pick.sample(test_rows[s], 40)]
test += [(l.strip(), 1, "mine_test") for l in open(os.path.join(HERE, 'ai_native_samples.txt')) if l.strip()]
hn = [c for t in pq.read_table(f'{D}/news_test.parquet').column('text').to_pylist() for c in T.chunks(t, random.Random(1))]
test += [(c, 0, "news_test") for c in pick.sample(hn, 40)]

raw = open(os.path.join(HERE, '../app/src/main/assets/model.bin'), 'rb').read()
dim, scale, bias = struct.unpack('<iff', raw[:12]); w = np.frombuffer(raw[12:], np.int8)
def ngram(t): return 1 / (1 + np.exp(-(sum(w[k] * scale * v for k, v in T.features(t).items()) + bias)))

m = Llama(sys.argv[1], n_ctx=1024, logits_all=True, verbose=False, n_threads=4)
def llm(t):
    toks = [m.token_bos()] + m.tokenize(t.encode(), add_bos=False)
    toks = toks[:600]
    m.reset(); m.eval(toks)
    lg = m.scores[:len(toks) - 1]  # float32 view, no copy
    mx = lg.max(1, keepdims=True); e = np.exp(lg - mx); z = e.sum(1, keepdims=True)
    lse = (np.log(z) + mx)[:, 0]
    tgt = np.array(toks[1:]); tok_lp = lg[np.arange(len(tgt)), tgt] - lse
    ent = lse - (e * lg).sum(1) / z[:, 0]  # H = logZ - E[logit]
    rank1 = (lg.argmax(1) == tgt).mean()
    return [tok_lp.mean(), tok_lp.std(), ent.mean(), -tok_lp.mean() / ent.mean(), rank1]

out = {}
for name, rows in (("train", train), ("test", test)):
    F = []
    for i, (t, y, s) in enumerate(rows):
        t = cut(t); F.append(llm(t) + [ngram(t)])
        if i % 100 == 0: print(name, i, len(rows), flush=True)
    out[name + "_X"] = np.array(F); out[name + "_y"] = np.array([r[1] for r in rows]); out[name + "_src"] = np.array([r[2] for r in rows])
np.savez(sys.argv[2], **out)
