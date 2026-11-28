"""Policy knowledge base and retrieval (RAG), the same approach as the Crop Advisory project.

Each `##` section of a knowledge_base/*.md file is one passage with an id such as KB03-1.
Retrieval is TF-IDF with cosine similarity: small, offline and deterministic.
"""
import re
from pathlib import Path

from sklearn.feature_extraction.text import TfidfVectorizer

KB_DIR = Path(__file__).resolve().parent / "knowledge_base"


def load_passages(folder: Path) -> list[dict]:
    passages = []
    for path in sorted(folder.glob("*.md")):
        text = path.read_text()
        source = re.search(r"^Sources?: (.+?)(?=\n\n)", text, re.M | re.S).group(1).replace("\n", " ")
        for n, section in enumerate(re.split(r"^## ", text, flags=re.M)[1:], 1):
            title, _, body = section.partition("\n")
            passages.append({"id": f"KB{path.name[:2]}-{n}", "title": title.strip(), "text": " ".join(body.split()), "source": source})
    return passages


PASSAGES = load_passages(KB_DIR)
KB_IDS = {p["id"] for p in PASSAGES}
_vectorizer = TfidfVectorizer(stop_words="english", ngram_range=(1, 2), sublinear_tf=True)
_matrix = _vectorizer.fit_transform([f"{p['title']} {p['title']} {p['text']}" for p in PASSAGES])  # title counted twice


def retrieve(query: str, k: int = 3) -> list[dict]:
    scores = (_matrix @ _vectorizer.transform([query]).T).toarray().ravel()  # rows are L2-normalised: dot = cosine
    return [PASSAGES[i] | {"score": round(float(scores[i]), 3)} for i in scores.argsort()[::-1][:k] if scores[i] > 0]
