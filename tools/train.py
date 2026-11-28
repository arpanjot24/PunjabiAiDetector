"""Train the on-device Punjabi AI-text classifier.

Data (HuggingFace), AI: Nam-toon-studio/Sehaj-Gurmukhi-Frontier-Reasoning, Nam-toon-studio/amrit-punjabi-own-instruct,
ai4bharat/indic-align (wiki_chat shard 0, anudesh). Human: CohereLabs/aya_dataset (Panjabi), wikimedia/wikipedia 20231101.pa,
mteb/PunjabiNewsClassification, ai4bharat/IndicSentiment (pa reviews). Humanized AI: Sarvam-1 output from gen_evasive.py.
Usage: python3 train.py DATA_DIR OUT_ASSET_PATH [HOLDOUT_SOURCE]
Features must match Detector.kt exactly: FNV-1a hash of char 1-4 grams of " "+word+" ", 2^18 buckets.
"""
import random, re, struct, sys
import numpy as np
import pyarrow.parquet as pq
from scipy.sparse import csr_matrix
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, roc_auc_score

DIM = 1 << 18
GURMUKHI = re.compile("[਀-੿]")


def fnv(s):
    h = 0x811C9DC5
    for ch in s:
        h ^= ord(ch)
        h = (h * 0x01000193) & 0xFFFFFFFF
    return h


MARKUP = re.compile(r"[#*|`_>~]")


def normalize(text):
    # Markdown symbols are stripped so the model can't just learn "has formatting" (users often paste plain text).
    return " ".join(MARKUP.sub(" ", text).split())


def features(text):
    """Char 1-4 grams of each " word ", plus word unigrams and bigrams, log-scaled and L2-normalised."""
    counts = {}

    def add(key):
        k = fnv(key) % DIM
        counts[k] = counts.get(k, 0) + 1

    ws = normalize(text).split()
    for w in ws:
        w = " " + w + " "
        for n in range(1, 5):
            for i in range(len(w) - n + 1):
                add(w[i:i + n])
    for w in ws:
        add("\u0002" + w)
    for a, b in zip(ws, ws[1:]):
        add(a + "\u0001" + b)
    if not counts:
        return {}
    v = {k: np.log1p(c) for k, c in counts.items()}
    norm = np.sqrt(sum(x * x for x in v.values()))
    return {k: x / norm for k, x in v.items()}


def chunks(text, rng):
    """Cut text into 30-150 word pieces, like what users paste into the app."""
    words = text.split()
    i = 0
    while len(words) - i >= 30:
        n = rng.randint(30, 150)
        yield " ".join(words[i:i + n])
        i += n


def is_punjabi(t):
    return len(GURMUKHI.findall(t)) > 0.6 * len(t.replace(" ", ""))


def answers(conv):
    return " ".join((t[1] or "") for t in conv if len(t) > 1)


def load(d, rng):
    """Returns {source: {doc_id: [chunks]}} and the label of each source."""
    import json
    raw = {
        "sehaj": [json.loads(l)["output"] for l in open(f"{d}/sehaj.jsonl")],
        "amrit": [json.loads(l)["response"] for l in open(f"{d}/amrit.jsonl")],
        "wikichat": [answers(c) for c in pq.read_table(f"{d}/wikichat0.parquet", columns=["pan_Guru"]).column(0).to_pylist()],
        "anudesh": [answers(c) for c in pq.read_table(f"{d}/anudesh.parquet").column("interactions").to_pylist()],
        "news": pq.read_table(f"{d}/news_train.parquet").column("text").to_pylist(),
    }
    aya = pq.read_table(f"{d}/aya.parquet", columns=["language", "targets"]).to_pylist()
    raw["aya"] = [r["targets"] for r in aya if r["language"] == "Panjabi"]
    wiki = pq.read_table(f"{d}/wiki_pa.parquet", columns=["text"]).column(0).to_pylist()
    rng.shuffle(wiki)
    # Extra native-AI samples (stories, recipes, letters, greetings, AI-written news) the public sets lack.
    import os
    raw["mine"] = [l for l in open(os.path.join(os.path.dirname(__file__), "ai_native_train.txt")) if l.strip()]
    # "Humanized" AI text: Sarvam-1 continuing casual first-person openings (tools/gen_evasive.py).
    # Openings 35+ are held out entirely so the test measures unseen topics.
    ev = [json.loads(l) for l in open(f"{d}/evasive_sarvam.jsonl")]
    raw["evasive"] = [e["text"] for e in ev if e["opening"] < 35]
    raw["evasive_held"] = [e["text"] for e in ev if e["opening"] >= 35]
    # Casual human Punjabi: human-translated product reviews (ai4bharat/IndicSentiment), 6 per document.
    rv = [json.loads(l)["INDIC REVIEW"] for l in open(f"{d}/indicsent_pa.json") if l.strip()]
    raw["reviews"] = [" ".join(r for r in rv[i:i + 6] if r) for i in range(0, len(rv), 6)]
    # Human web text from before ChatGPT (ai4bharat/IndicCorpV2 pa.txt, byte-range slices saved as indiccorp_*.txt).
    # Dialect/casual paragraphs are kept as their own source so the model learns that people write that way too.
    import glob, re
    seen, corp = set(), []
    for f in sorted(glob.glob(f"{d}/indiccorp_*.txt")):
        for l in open(f, errors="ignore"):
            l = l.strip()
            if len(l.split()) >= 30 and l not in seen:
                seen.add(l); corp.append(l)
    casual_marks = re.compile(r"( ਆ[।,]| ਨੇ[।,]|ਹੋਊ|ਜਾਊ|ਕਰੂ| ਈ | ਬਈ | ਯਾਰ |ਆਂਦਾ| ਸੀਗਾ|ਹੈਗਾ| ਜਿਹੜਾ| ਤਾਂ ਕੀ |ਮੈਂ ਤਾਂ)")
    raw["casual"] = [l for l in corp if len(casual_marks.findall(l)) >= 2]
    raw["corp"] = random.Random(5).sample(corp, 15000)
    # "Undetectable"-style AI text written by a frontier model (test passages live in ai_evasive_test.txt, never trained on).
    raw["evasive_mine"] = [l for l in open(os.path.join(os.path.dirname(__file__), "ai_evasive_train.txt")) if l.strip()]
    raw["wiki"] = [" ".join(l for l in t.split("\n") if len(l.split()) > 8) for t in wiki[:8000]]  # drop headings, stubs
    out = {}
    for src, texts in raw.items():
        docs = {}
        for i, t in enumerate(texts):
            cs = [c for c in chunks(normalize(t or ""), rng) if is_punjabi(c)]
            if cs:
                docs[f"{src}{i}"] = cs
        out[src] = docs
    return out


LABEL = {"mine": 1, "sehaj": 1, "amrit": 1, "wikichat": 1, "anudesh": 1, "evasive": 1, "evasive_held": 1, "evasive_mine": 1, "casual": 0, "corp": 0,
         "aya": 0, "wiki": 0, "news": 0, "reviews": 0}
ALWAYS_TEST = {"evasive_held"}
CAP = 15000  # max training chunks per source, so no single source dominates
WEIGHT = {"mine": 30.0, "evasive": 10.0, "reviews": 20.0, "evasive_mine": 40.0, "casual": 6.0, "news": 4.0, "wiki": 3.0, "corp": 2.0}  # chosen by held-out tests


def matrix(rows):
    data, ind, ptr = [], [], [0]
    for r in rows:
        f = features(r)
        ind += f.keys(); data += f.values(); ptr.append(len(ind))
    return csr_matrix((data, ind, ptr), shape=(len(rows), DIM), dtype=np.float32)


def main(d, out, holdout=None):
    rng = random.Random(42)
    data = load(d, rng)
    train, test = [], []
    for src, docs in data.items():
        rows = []
        for doc, cs in docs.items():
            part = test if src == holdout or src in ALWAYS_TEST or (src not in ("mine", "evasive_mine") and rng.random() < 0.15) else rows
            part += [(c, LABEL[src], src) for c in cs]
        train += rng.sample(rows, min(len(rows), CAP))
    # Balance classes.
    by = {0: [x for x in train if x[1] == 0], 1: [x for x in train if x[1] == 1]}
    n = min(len(by[0]), len(by[1]))
    train = rng.sample(by[0], n) + rng.sample(by[1], n)
    split = {"test": test}
    print("train", len(train), "test", len(split["test"]))
    X = matrix([x[0] for x in train]); y = np.array([x[1] for x in train])
    sw = np.array([WEIGHT.get(x[2], 1.0) for x in train])
    clf = LogisticRegression(C=16.0, max_iter=3000).fit(X, y, sample_weight=sw)

    test = split["test"]
    Xt = matrix([x[0] for x in test]); yt = np.array([x[1] for x in test])
    p = clf.predict_proba(Xt)[:, 1]
    print(f"held-out accuracy {accuracy_score(yt, p > 0.5):.4f}  AUC {roc_auc_score(yt, p):.4f}")
    for src in sorted({x[2] for x in test}):
        m = np.array([x[2] == src for x in test])
        print(f"  {src}: n={m.sum()} acc={accuracy_score(yt[m], p[m] > 0.5):.4f}")

    # int8 weights + float scale + bias: ~256 KB asset.
    w = clf.coef_[0]
    scale = float(np.abs(w).max() / 127)
    q = np.clip(np.round(w / scale), -127, 127).astype(np.int8)
    with open(out, "wb") as f:
        f.write(struct.pack("<iff", DIM, scale, float(clf.intercept_[0])))
        f.write(q.tobytes())
    # Parity fixture for the Kotlin test: score from the quantized weights.
    sample = test[0][0]
    fx = features(sample)
    z = sum(q[k] * scale * v for k, v in fx.items()) + clf.intercept_[0]
    print("PARITY", repr(sample[:80]), 1 / (1 + np.exp(-z)))


if __name__ == "__main__":
    main(*sys.argv[1:4])
