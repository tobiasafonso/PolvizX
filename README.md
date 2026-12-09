# PolvizX — Interactive Visualization of Stance Trees

## What Does PolvizX Do?

Starting from a collection of opinions or tweets on a debate topic, **PolvizX** builds a polarized hierarchical tree where each branch and leaf synthesizes arguments and stances:

* **5-stage pipeline:** collection and deduplication (`MinHash LSH`) -> stance detection and polarization -> GPU-accelerated hierarchical topic modeling (`SBERT` + `RAPIDS cuML` + `BERTopic`) -> LLM-based argument synthesis (`Gemma` via Ollama) -> global stance tree construction.
* **Multiplatform interactive exploration:** polarized 2D tree, temporal evolution across 21 percentile slices (animated timeline + activity heatmap), interactive 3D geospatial globe (WebGL/Three.js), hierarchical node explorer and Treemap view, instant full-text search (`Elasticsearch`), live tweet verification via oEmbed, and a community catalog of published trees.

---

## Repository Components

| Module | Stack | Status | Documentation |
| :--- | :--- | :---: | :--- |
| **[`backend/`](./backend/)** | Python, FastAPI, BERTopic, RAPIDS cuML (GPU), Ollama (Gemma), Elasticsearch, Three.js | Available | **[View full Backend documentation](./backend/README.md)** |
| **[`frontend/`](./frontend/)** | Kotlin Multiplatform, Compose Multiplatform, Ktor, Firebase Auth (Android, iOS, Desktop, Web) | Available | **[View full Frontend documentation](./frontend/README.md)** |

---

## Quick Start

### 1. Backend
```bash
cd backend
cp .env.example .env
pip install --extra-index-url=https://pypi.nvidia.com cuml-cu12 -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

### 2. Frontend (Desktop JVM)
```bash
cd frontend
cp polviz.properties.example polviz.properties
./gradlew :composeApp:run
```

For architecture diagrams, data flows, per-platform configuration, and Docker + GPU deployment, see **[`backend/README.md`](./backend/README.md)** and **[`frontend/README.md`](./frontend/README.md)**.
