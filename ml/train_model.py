"""
Train Pure-ML Job Trust Guard classifier on Kaggle EMSCAD fake_job_postings.csv
and export exact TF-IDF + LogisticRegression weights to JSON for zero-dependency
inference inside Spring Boot and the Chrome Extension.
"""
import json
import math
import pathlib
import re
import pandas as pd
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (
    classification_report,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)
from sklearn.model_selection import train_test_split

BASE_DIR = pathlib.Path(__file__).resolve().parent
CSV_PATH = BASE_DIR / "fake_job_postings.csv"
BACKEND_MODEL_PATH = BASE_DIR.parent / "backend" / "src" / "main" / "resources" / "ml" / "job_security_model.json"
EXTENSION_MODEL_PATH = BASE_DIR.parent / "browser-extension" / "job_security_model.json"

TOKEN_RE = re.compile(r"[a-z0-9_]{2,}")


def combine_row_text(df: pd.DataFrame) -> pd.Series:
    cols = [
        "title",
        "company_profile",
        "description",
        "requirements",
        "benefits",
        "employment_type",
        "required_experience",
        "industry",
    ]
    parts = [df[c].fillna("").astype(str) for c in cols if c in df.columns]
    combined = parts[0]
    for p in parts[1:]:
        combined = combined + " " + p
    return combined.str.replace(r"\s+", " ", regex=True).str.strip()


def manual_predict_proba(text: str, model_data: dict) -> float:
    """Reference implementation matching Java and JS runtime scoring."""
    tokens = TOKEN_RE.findall((text or "").lower())
    vocab = model_data["features"]
    tf: dict[str, int] = {}
    for i, tok in enumerate(tokens):
        if tok in vocab:
            tf[tok] = tf.get(tok, 0) + 1
        if i + 1 < len(tokens):
            bg = f"{tok} {tokens[i + 1]}"
            if bg in vocab:
                tf[bg] = tf.get(bg, 0) + 1

    if not tf:
        logit = model_data["intercept"]
        return 1.0 / (1.0 + math.exp(-logit))

    norm_sq = 0.0
    weighted_sum = 0.0
    for term, count in tf.items():
        spec = vocab[term]
        tfidf = (1.0 + math.log(count)) * spec["idf"]
        norm_sq += tfidf * tfidf
        weighted_sum += tfidf * spec["weight"]

    norm = math.sqrt(norm_sq) if norm_sq > 0 else 1.0
    logit = model_data["intercept"] + (weighted_sum / norm)
    return 1.0 / (1.0 + math.exp(-logit))


def main() -> None:
    df = pd.read_csv(CSV_PATH)
    X_text = combine_row_text(df)
    y = df["fraudulent"].astype(int)

    X_train, X_test, y_train, y_test = train_test_split(
        X_text, y, test_size=0.20, random_state=42, stratify=y
    )

    vectorizer = TfidfVectorizer(
        lowercase=True,
        token_pattern=r"(?u)[a-z0-9_]{2,}",
        ngram_range=(1, 2),
        min_df=3,
        max_df=0.85,
        max_features=8000,
        sublinear_tf=True,
        norm="l2",
        smooth_idf=True,
    )
    X_train_vec = vectorizer.fit_transform(X_train)
    X_test_vec = vectorizer.transform(X_test)

    clf = LogisticRegression(
        class_weight="balanced",
        C=1.5,
        max_iter=1000,
        random_state=42,
    )
    clf.fit(X_train_vec, y_train)

    y_prob = clf.predict_proba(X_test_vec)[:, 1]
    y_pred = (y_prob >= 0.5).astype(int)

    roc_auc = roc_auc_score(y_test, y_prob)
    precision = precision_score(y_test, y_pred)
    recall = recall_score(y_test, y_pred)
    f1 = f1_score(y_test, y_pred)

    print(f"Dataset size: {len(df)} rows (real={(y==0).sum()}, fake={(y==1).sum()})")
    print(f"Test ROC-AUC : {roc_auc:.4f}")
    print(f"Test Precision: {precision:.4f} | Recall: {recall:.4f} | F1: {f1:.4f}")
    print("Confusion Matrix:\n", confusion_matrix(y_test, y_pred))
    print("\nClassification Report:\n", classification_report(y_test, y_pred, digits=4))

    feature_names = vectorizer.get_feature_names_out()
    idf_values = vectorizer.idf_
    coefs = clf.coef_[0]
    intercept = float(clf.intercept_[0])

    features = {}
    for term, idf_val, weight in zip(feature_names, idf_values, coefs):
        w = float(weight)
        if abs(w) < 1e-4:
            continue
        features[str(term)] = {
            "idf": round(float(idf_val), 6),
            "weight": round(w, 6),
        }

    top_fake = sorted(features.items(), key=lambda kv: kv[1]["weight"], reverse=True)[:12]
    top_real = sorted(features.items(), key=lambda kv: kv[1]["weight"])[:12]
    print("Top fake indicators:", [k for k, _ in top_fake])
    print("Top real indicators:", [k for k, _ in top_real])

    model_payload = {
        "modelType": "TFIDF_LOGISTIC_REGRESSION",
        "dataset": "EMSCAD fake_job_postings.csv",
        "datasetRows": int(len(df)),
        "fakeRows": int((y == 1).sum()),
        "metrics": {
            "rocAuc": round(float(roc_auc), 4),
            "precision": round(float(precision), 4),
            "recall": round(float(recall), 4),
            "f1": round(float(f1), 4),
        },
        "intercept": round(intercept, 6),
        "featureCount": len(features),
        "features": features,
    }

    # Verify numerical parity between sklearn and portable manual scoring
    sample_texts = list(X_test.iloc[:20])
    sample_vecs = vectorizer.transform(sample_texts)
    sklearn_probs = clf.predict_proba(sample_vecs)[:, 1]
    max_diff = max(abs(float(sp) - manual_predict_proba(txt, model_payload)) for sp, txt in zip(sklearn_probs, sample_texts))
    print(f"Portable parity max probability diff vs scikit-learn: {max_diff:.8f}")

    # Smoke test realistic snippets
    real_sde = (
        "Backend Software Engineer Amazon Build scalable distributed Java Spring Boot microservices, "
        "REST APIs, MySQL databases, unit tests, and AWS deployment pipelines. Full-time health insurance benefits."
    )
    scam_job = (
        "Data Entry Clerk Urgent Immediate Start Earn $3500 weekly from home no experience needed. "
        "Send money order or refundable security deposit for home office equipment setup."
    )
    print(f"Sample real SDE fraud prob : {manual_predict_proba(real_sde, model_payload):.4f}")
    print(f"Sample scam job fraud prob : {manual_predict_proba(scam_job, model_payload):.4f}")

    for out_path in (BACKEND_MODEL_PATH, EXTENSION_MODEL_PATH):
        out_path.parent.mkdir(parents=True, exist_ok=True)
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(model_payload, f, separators=(",", ":"))
        size_kb = out_path.stat().st_size / 1024.0
        print(f"Saved model JSON -> {out_path} ({size_kb:.1f} KB)")


if __name__ == "__main__":
    main()
