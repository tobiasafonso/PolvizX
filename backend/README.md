# PolvizX / StanceTrees — Backend API

Modular **Python / FastAPI** backend for building, storing, searching, and visualizing **Stance Trees** from collections of opinions or tweets.

Given an input CSV file of opinions, the system runs a **5-stage pipeline** combining:
* **MinHash LSH** for fast lexical deduplication.
* **SBERT + RAPIDS cuML (`cuUMAP` / `cuHDBSCAN`) + BERTopic on NVIDIA GPU** to discover and organize debate topics hierarchically:
  * **SBERT (`SentenceTransformer`)** encodes each opinion into a 384-dimensional semantic vector.
  * **`cuUMAP` (RAPIDS cuML)** reduces those vectors from 384 to 5 dimensions while preserving semantic neighborhoods, mitigating the curse of dimensionality.
  * **`cuHDBSCAN` (RAPIDS cuML)** clusters dense regions of vectors and separates isolated opinions as noise (`Topic = -1`).
  * **BERTopic** labels each cluster with its most representative keywords and iteratively merges them into a polarized hierarchical tree (dendrogram).
* **Ollama (Gemma)** for leaf-topic argument synthesis and bottom-up global synthesis of internal branches.
* **TimelineEngine** (21 percentile slices + temporal density) and **GeoDataService** (~11 km geospatial clustering + WebGL 3D globe).
* **Elasticsearch** for instant full-text search across topics and the 3D globe.

---

## Table of Contents

1. [How the Backend Works (Diagrams)](#how-the-backend-works-diagrams)
2. [The 5 Pipeline Stages](#the-5-pipeline-stages)
3. [Folder and File Structure](#folder-and-file-structure)
4. [`StanceTree_{id}.zip` Package Format](#stancetree_idzip-package-format)
5. [Input Format (CSV and `mapping_config`)](#input-format-csv-and-mapping_config)
6. [REST Endpoint Reference and JSON Examples](#rest-endpoint-reference-and-json-examples)
7. [Environment Variables (`config.py`)](#environment-variables-configpy)
8. [Installation and Execution](#installation-and-execution)

---

## How the Backend Works (Diagrams)

### 1. Pipeline Flow (`PipelineContext`, Stages 1 → 5)
End-to-end overview from the input CSV to the packaged stance tree and Elasticsearch index:

```mermaid
flowchart LR
    CSV["CSV + mapping"] --> S1["1. Collection (MinHash LSH)"]
    S1 --> S2["2. Stance (Pro / Anti)"]
    S2 --> S3["3. Topic Modeling (GPU + Timeline + Geo)"]
    S3 --> S4["4. Argument Synthesis (LLM leaves)"]
    S4 --> S5["5. Tree Construction (LLM branches + ZIP)"]
    S5 --> ZIP[("StanceTree.zip")]
    S5 --> ES[("Elasticsearch")]
```

---

### 2. Layer and Dependency Map

```mermaid
flowchart LR
    subgraph L1["1. HTTP Entry (routers/)"]
        R_DS["datasets_router.py"]
        R_TR["trees_router.py"]
        R_PU["public_router.py"]
        R_GE["geo_router.py"]
        R_SE["search_router.py"]
    end

    subgraph L2["2. Orchestration & Pipeline"]
        TPS["topic_pipeline_service.py"]
        ORCH["orchestrator.py (GPU Lock + JOBS)"]
        STG["stage1..stage5 + context.py"]
    end

    subgraph L3["3. Domain Services (services/)"]
        TLS["tree_layout_service.py"]
        GEO["geo_service.py"]
        ESS["elasticsearch_service.py"]
        LLM["llm_service.py"]
        SDS["stance_detection_service.py"]
        TME["timeline_engine.py"]
        DED["deduplication_service.py"]
    end

    subgraph L4["4. Data & Storage (models/ + repositories/)"]
        ARC["archive.py (StanceTreeArchive)"]
        TDW["dataset_wrapper.py (TweetDataset)"]
        REP["tree_repository.py (TreeRepository)"]
        CFG["config.py (Settings)"]
    end

    R_DS --> TPS --> ORCH --> STG
    R_PU --> R_TR
    R_PU --> R_GE
    R_TR --> TLS
    R_TR --> REP
    R_GE --> GEO
    R_GE --> ARC
    R_SE --> ESS
    R_SE --> ARC

    STG --> DED
    STG --> SDS
    STG --> TME
    STG --> GEO
    STG --> LLM
    STG --> ESS
    STG --> TLS
    STG --> REP

    TLS --> ARC
    TLS --> TDW
    GEO --> ARC
    GEO --> TDW
    GEO --> TME
    GEO --> ESS
    ESS --> TDW
    REP --> ESS
    REP --> CFG
```

---

### 3. Read Flow per Client Action

```mermaid
flowchart LR
    U1["Open Tree"] --> E1["GET /visualize/{file}"] --> M1["TreeLayoutService.process_visual_data"]
    M1 --> Z1["ZIP: hierarchical_topics + arguments + metadata + timeline"]

    U2["Click Node"] --> E2["GET /node_details/{file}/{id}"] --> M2["TreeLayoutService.process_node_details"]
    M2 --> Z2["ZIP: hierarchical_topics + arguments (leaf DFS + stance %)"]

    U3["View Opinions"] --> E3["GET /node_items/{file}/{id}"] --> M3["TreeLayoutService.process_node_items"]
    M3 --> Z3["ZIP: dataset_processed + hierarchical_topics"]

    U4["Search Keyword"] --> E4["GET /search/{file}?q="] --> M4["ElasticsearchService.search_topic_ids"]
    M4 --> ES1[("ES: aggregation by topic_id")]

    U5["Open 3D Globe"] --> E5["GET /geodata/{file}"] --> M5["StanceTreeArchive.get_geodata"]
    M5 --> Z5["ZIP: geodata.json (cached)"]

    U6["Search on 3D Globe"] --> E6["GET /geosearch/{file}?q="] --> M6["GeoDataService.get_geodata_search_response"]
    M6 --> ES2[("ES: matching texts -> filter dataset_processed")]

    U7["Rename / Publish"] --> E7["POST /rename or /publish"] --> M7["TreeRepository"]
    M7 --> SYNC["Updates .zip on disk + syncs ES index"]
```

---

### 4. Full Class and Object Diagram (UML)
Complete view of backend classes, key attributes, methods, and relationships:

```mermaid
classDiagram
    direction TB

    class Settings {
        +str HOST
        +int PORT
        +str ES_HOST
        +bool ES_ENABLED
        +str LLM_PROVIDER
        +str OLLAMA_HOST
        +str OLLAMA_MODEL
        +str UPLOAD_DIR
        +str RESULTS_DIR
        +str PUBLIC_DIR
        +str TEMPLATES_DIR
    }

    class TopicPipelineService {
        -PipelineOrchestrator orchestrator
        +process_dataset(task_id, file_path, user_id, stage)
        +get_job_status(task_id) Dict
    }

    class PipelineOrchestrator {
        -Lock _gpu_lock
        -Stage1OpinionCollection stage1
        -Stage2StanceDetection stage2
        -Stage3TopicModeling stage3
        -Stage4ArgumentSynthesis stage4
        -Stage5TreeConstruction stage5
        +run(task_id, file_path, user_id, stage)
        +get_job_status(task_id) Dict
    }

    class PipelineContext {
        +str task_id
        +str user_id
        +str file_path
        +DataFrame df
        +DataFrame df_unique
        +Dict expand_map
        +bool is_twitter
        +str stance_col
        +DataFrame hier_topics
        +List args_rows
        +str timeline_json_str
        +Dict geodata_res
        +str final_path
        +update_status(progress, message)
    }

    class Stage1OpinionCollection {
        -MinHashDeduplicator deduplicator
        +execute(ctx) PipelineContext
    }

    class Stage2StanceDetection {
        -StanceDetectionService stance_detector
        +execute(ctx) PipelineContext
    }

    class StanceDetectionService {
        -LLMService llm
        +int target_per_class
        +int max_llm_samples
        +str setfit_model_name
        +collect_teacher_labels(texts, target) Dict
        +build_balanced_training_set(texts, labels) Tuple
        +predict_stances(texts, target) List
    }

    class Stage3TopicModeling {
        +execute(ctx) PipelineContext
        -_fit_topic_model(ctx, docs)
        -_expand_topics_to_duplicates(ctx)
        -_build_polarized_hierarchy(ctx, model, docs, map)
        -_extract_leaf_arguments(ctx, model, emb_model, embs, map)
        -_build_timeline(ctx) str
    }

    class Stage4ArgumentSynthesis {
        -LLMService llm
        +execute(ctx) PipelineContext
    }

    class Stage5TreeConstruction {
        -LLMService llm
        +execute(ctx) PipelineContext
        -_synthesize_branch_arguments(ctx)
    }

    class MinHashDeduplicator {
        +float threshold
        +int num_perm
        +int k
        +get_shingles(text) Set
        +deduplicate(df, text_col) Tuple
    }

    class TimelineEngine {
        +compute_bins(valid_timestamps, num_bins) Tuple
    }

    class LLMService {
        +str provider
        +str ollama_host
        +str ollama_model
        +is_available() bool
        +load()
        +call(instruction, max_tokens) str
    }

    class ElasticsearchService {
        +str host
        +Elasticsearch client
        +bool is_available
        +get_index_name(user_id, filename) str
        +index_tweets(user_id, filename, df)
        +search_topic_ids(user_id, filename, query) Dict
        +copy_index(src_user, dst_user, filename)
        +rename_index(user_id, old_name, new_name)
        +delete_index(user_id, filename)
    }

    class TreeLayoutService {
        +get_descendant_leaves(nodes_data, root_id) List
        +get_tidy_layout(graph, root_id, nodes_data) Dict
        +process_visual_data(zip_path) Dict
        +process_hierarchy(zip_path, node_id, levels) Dict
        +process_node_items(zip_path, node_id) Dict
        +process_node_details(zip_path, node_id) Dict
    }

    class GeoDataService {
        +str templates_dir
        +load_geodata_from_zip(zip_path) DataFrame
        +get_geodata_response(df, zip_path) Dict
        +get_geodata_search_response(user_id, filename, df, query) Dict
        +render_globe_html(user_id, filename, is_public) str
    }

    class TreeRepository {
        +str results_dir
        +str public_dir
        +get_user_dir(user_id) str
        +get_tree_path(user_id, filename) str
        +list_user_trees(user_id) List
        +list_public_trees() List
        +publish_tree(user_id, filename) str
        +unpublish_tree(user_id, filename) bool
        +rename_tree(user_id, old_name, new_name) str
    }

    class StanceTreeArchive {
        +str zip_path
        +get_hierarchy_df() DataFrame
        +get_arguments_df() DataFrame
        +get_dataset_df() DataFrame
        +get_metadata() Dict
        +get_timeline() Dict
        +get_geodata() Dict
    }

    class TweetDataset {
        +DataFrame df
        +apply_mapping(mapping_config) bool
        +get_valid_geo_df() DataFrame
        +extract_timestamps(is_twitter) ndarray
        +text_col() str
        +stance_col() str
        +topic_col() str
        +geo_cols() Tuple
    }

    %% Pipeline Composition
    TopicPipelineService *-- PipelineOrchestrator
    PipelineOrchestrator *-- Stage1OpinionCollection
    PipelineOrchestrator *-- Stage2StanceDetection
    PipelineOrchestrator *-- Stage3TopicModeling
    PipelineOrchestrator *-- Stage4ArgumentSynthesis
    PipelineOrchestrator *-- Stage5TreeConstruction
    PipelineOrchestrator ..> PipelineContext : creates and passes
    PipelineOrchestrator ..> StanceTreeArchive : reads in stage 3

    %% Stage Dependencies
    Stage1OpinionCollection *-- MinHashDeduplicator
    Stage1OpinionCollection ..> TweetDataset
    Stage2StanceDetection ..> TweetDataset
    Stage2StanceDetection *-- StanceDetectionService
    StanceDetectionService *-- LLMService
    Stage3TopicModeling ..> TweetDataset
    Stage3TopicModeling ..> TimelineEngine
    Stage3TopicModeling ..> TreeLayoutService
    Stage3TopicModeling ..> GeoDataService
    Stage4ArgumentSynthesis *-- LLMService
    Stage5TreeConstruction *-- LLMService
    Stage5TreeConstruction ..> TreeRepository
    Stage5TreeConstruction ..> ElasticsearchService

    %% Service and Persistence Dependencies
    TreeLayoutService ..> StanceTreeArchive
    TreeLayoutService ..> TweetDataset
    GeoDataService ..> StanceTreeArchive
    GeoDataService ..> TweetDataset
    GeoDataService ..> TimelineEngine
    GeoDataService ..> ElasticsearchService
    ElasticsearchService ..> TweetDataset
    TreeRepository ..> ElasticsearchService

    %% Configuration
    TreeRepository ..> Settings
    GeoDataService ..> Settings
    ElasticsearchService ..> Settings
    LLMService ..> Settings
```

---

## The 5 Pipeline Stages

Processing runs in the background coordinated by [`PipelineOrchestrator`](./pipeline/orchestrator.py) (serialized with a `threading.Lock` to prevent GPU VRAM collisions when multiple datasets arrive concurrently) passing a shared [`PipelineContext`](./pipeline/context.py) instance:

| Stage | File | Progress | Responsibilities |
| :---: | :--- | :---: | :--- |
| **1** | [`stage1_collection.py`](./pipeline/stage1_collection.py) | `2% → 15%` | **Topic-guided opinion collection:** reads the CSV, normalizes columns via `TweetDataset.apply_mapping`, filters out short opinions (`<= 10` chars), and deduplicates retweets/copies with `MinHashDeduplicator` (5-char shingles, 128 permutations, Jaccard ≥ 0.8), producing `df_unique` and `expand_map`. |
| **2** | [`stage2_stance_detection.py`](./pipeline/stage2_stance_detection.py) | `16% → 25%` | **Stance detection:** if the CSV already provides a stance column (`2.0` Pro / `1.0` Neutral / `0.0` Anti), uses it directly; if no column is provided and `stanceTarget` is set, runs a **Teacher–Student** flow via `StanceDetectionService` (the LLM labels random samples until reaching ≥150 Pro and ≥150 Anti with a 1,500 safety cap, trains a balanced **SetFit** model capped at 150/class, and predicts the remaining opinions, propagating via `expand_map`). Then injects `' Stance_Pro'` / `' Stance_Anti'` into `df_unique['full_text']`. |
| **3** | [`stage3_topic_modeling.py`](./pipeline/stage3_topic_modeling.py) | `30% → 80%` | **Topic modeling & polarization analysis:** computes SBERT embeddings on CUDA, reduces from 384D to 5D with `cuUMAP` (`metric="cosine"`, `min_dist=0.0`), clusters with `cuHDBSCAN`, fits `BERTopic` (`KeyBERTInspired` + adaptive `min_df`), expands topics to duplicates via `expand_map`, builds the polarized dendrogram (`Color` in `0.0..1.0`), selects 3 diverse representative opinions (`op1`–`op3`) per leaf, frees GPU VRAM, computes the 21 timeline slices (`searchsorted` + `cumsum`), and precomputes `geodata_res`. |
| **4** | [`stage4_argument_synthesis.py`](./pipeline/stage4_argument_synthesis.py) | `82% → 89%` | **LLM-based argument synthesis:** when Ollama is available, sends `op1`, `op2`, `op3` of each leaf topic to Gemma (`gemma3:4b`) using stance-specific 1-shot prompts to synthesize a concise passive-voice argument (`global_argument` JSON) stored in `argument_gemma`. |
| **5** | [`stage5_tree_construction.py`](./pipeline/stage5_tree_construction.py) | `90% → 100%` | **Stance tree construction:** synthesizes internal branch arguments bottom-up (ordered by ascending `Distance`) by combining child arguments in passive voice, packages `StanceTree_{task_id[:8]}.zip`, and indexes `ctx.df` in Elasticsearch. |

> **`stage="3"` mode:** lets you upload an existing `.zip` to re-run only **Stage 4 → Stage 5** (regenerating LLM argument synthesis without re-running GPU BERTopic).

---

## Folder and File Structure

```text
backend/
├── main.py                          # FastAPI entry point, lifespan, CORS, and GET /
├── config.py                        # Centralized settings (Settings / .env)
├── requirements.txt                 # Python dependencies
├── Dockerfile                       # GPU image (PyTorch CUDA 12.4 + RAPIDS cuML)
├── .env.example                     # Environment variables template
│
├── pipeline/                        # Modular 5-stage engine
│   ├── context.py                   # PipelineContext: shared in-memory state
│   ├── orchestrator.py              # PipelineOrchestrator, JOBS, GPU lock, and cleanup
│   ├── stage1_collection.py         # Stage 1: CSV ingestion and MinHash deduplication
│   ├── stage2_stance_detection.py   # Stage 2: Stance detection and semantic injection
│   ├── stage3_topic_modeling.py     # Stage 3: SBERT, cuML, BERTopic, Timeline, and Geodata
│   ├── stage4_argument_synthesis.py # Stage 4: Leaf argument synthesis (LLM)
│   └── stage5_tree_construction.py  # Stage 5: Branch synthesis, ZIP packaging, and ES indexing
│
├── routers/                         # REST controllers (no business logic)
│   ├── datasets_router.py           # POST /upload-dataset, GET /status/{task_id}
│   ├── trees_router.py              # Listing, download, layout, hierarchy, details, items, and rename
│   ├── public_router.py             # Community catalog and publish/unpublish endpoints
│   ├── geo_router.py                # Interactive 3D globe HTML, cached geodata, and geo-search
│   └── search_router.py             # Elasticsearch full-text search and reindexing
│
├── services/                        # Reusable domain services
│   ├── tree_layout_service.py       # 2D in-order layout, leaf DFS, BFS, node details, and items
│   ├── geo_service.py               # Spatial clustering (~11 km), timeline, and globe renderer
│   ├── elasticsearch_service.py     # ES indices, bulk indexing, search, and synchronization
│   ├── llm_service.py               # Ollama / llama-cpp client (Gemma / Llama / DeepSeek)
│   ├── stance_detection_service.py  # Automatic stance detection (Teacher LLM + Student SetFit)
│   ├── timeline_engine.py           # 21 percentiles, temporal densities (1/Δt), and UTC labels
│   ├── deduplication_service.py     # Character shingles (k=5) + MinHashLSH
│   └── topic_pipeline_service.py    # Facade to PipelineOrchestrator
│
├── models/                          # Data abstractions and Pydantic schemas
│   ├── archive.py                   # StanceTreeArchive: context manager for reading .zip files
│   ├── dataset_wrapper.py           # TweetDataset: mapping, column resolution, geo, Snowflake IDs
│   ├── dataset.py                   # Upload, mapping, and status schemas
│   └── tree.py                      # Node, tree, and listing schemas
│
├── repositories/
│   └── tree_repository.py           # .zip storage in results/ synchronized with ES
│
├── templates/
│   └── globe.html                   # Interactive 3D globe UI (Three.js / WebGL)
│
└── tests/
    ├── test_stance_detection.py     # Unit tests for Teacher-Student flow and pipeline stages
    └── evaluate_stance.py           # Configurable CLI benchmark (Accuracy, Macro-F1, confusion matrix)
```

---

## `StanceTree_{id}.zip` Package Format

Each processed tree is stored as a single self-contained archive with **6 canonical artifacts**, read in memory via [`StanceTreeArchive`](./models/archive.py):

| Internal File | Reader Method | Contents |
| :--- | :--- | :--- |
| `hierarchical_topics.csv` | `get_hierarchy_df()` | Dendrogram branches (`Parent_ID`, `Parent_Name`, `Child_Left_ID`, `Child_Right_ID`, `Distance`, `Topics`, `Color`, `argument_gemma`). |
| `arguments.csv` | `get_arguments_df()` | Leaf topics (`topic`, `op1`, `op2`, `op3`, `argument_gemma`, `color`, `stance`). |
| `dataset_processed.csv` | `get_dataset_df()` | All opinions tagged with `Topic` (Twitter ID columns read as `str` to prevent 64-bit precision loss). |
| `metadata.json` | `get_metadata()` | `{"is_twitter": bool, "title": str}`. |
| `timeline.json` | `get_timeline()` | `timelineLabels` (21 UTC dates), `densities` (20 values in `0..1`), and `nodes[id]` with cumulative `sizes` and `colors` in `0..1`. |
| `geodata.json` | `get_geodata()` | Points aggregated on a `0.1°` (~11 km) grid, global statistics, and per-cluster time series. |

---

## Input Format (CSV and `mapping_config`)

### Sample Input CSV
The backend auto-detects columns from common names (`full_text`/`text`/`document`, `stance_t`/`stance`, `latitude`/`lat`, `longitude`/`lon`/`lng`, `tweet_id`/`id`, `created_at`/`date`), or accepts an explicit `mapping_config`:

```csv
tweet_id,full_text,stance_t,latitude,longitude,created_at
1512345678901234567,"Renewable energy reduces emissions long term",2.0,-38.7183,-62.2663,2022-04-08 14:20:00
1512345678909876543,"Carbon taxes hurt working families every winter",0.0,-34.6037,-58.3816,2022-04-08 15:05:00
```

* **Internal stance scale (`stance_t`):** `2.0` = Pro (in favor) · `1.0` = Neutral · `0.0` = Anti (against).
* **Timestamp extraction (`TweetDataset.extract_timestamps`):**
  1. If `isTwitterDataset` is `true` and a Twitter ID is present, decodes the exact millisecond timestamp via **Twitter Snowflake**: `(int(id) >> 22) + 1288834974657`.
  2. Otherwise parses the date column (`created_at`, `date`, `timestamp`, `time`).
  3. If no dates exist, falls back to the row index (`0, 1, 2, ...`).

### Sample `mapping_config` (optional field in `POST /upload-dataset`)
```json
{
  "textColumn": "comment",
  "stanceColumn": "stance",
  "proValues": ["Pro", "favor", "2.0"],
  "antiValues": ["Anti", "against", "0.0"],
  "latitudeColumn": "lat",
  "longitudeColumn": "lng",
  "isTwitterDataset": true,
  "tweetIdColumn": "status_id",
  "stanceTarget": "Climate change"
}
```
> If `stanceColumn` is `null` and `stanceTarget` is provided, Stage 2 automatically classifies stances using Teacher LLM + Student SetFit with respect to that topic.

---

## REST Endpoint Reference and JSON Examples

Interactive Swagger documentation is available once the server is running at `http://localhost:8000/docs`.

| Group | Method & Path | Description |
| :--- | :--- | :--- |
| **Health** | `GET /` | Server, Elasticsearch, and LLM status. |
| **Pipeline** | `POST /upload-dataset` | Uploads a CSV (`stage=2`) or ZIP (`stage=3`) and queues background processing. |
| | `GET /status/{task_id}` | Progress (`0..100`), status message, `queue_position`, and `result_path`. |
| **Trees** | `GET /user/{u}/trees` | Lists the user's `.zip` files sorted by modification date. |
| | `GET /user/{u}/visualize/{f}` | Full 2D layout + timeline (alias: `/user/{u}/tree_visual_data/{f}`). |
| | `GET /user/{u}/node_hierarchy/{f}/{id}?levels=1` | Subtree rooted at `id` up to depth `levels`. |
| | `GET /user/{u}/node_details/{f}/{id}` | LLM argument, stance percentages, and sub-topics. |
| | `GET /user/{u}/node_items/{f}/{id}` | Individual opinions (`text`, `stance`, `tweet_id`) belonging to the node. |
| | `GET /user/{u}/download/{f}` | Direct `.zip` file download. |
| | `POST /user/{u}/rename` | Renames the `.zip` and synchronizes its Elasticsearch index. |
| **Search** | `GET /user/{u}/search/{f}?q=keyword` | Returns `matching_topic_ids` and `total_hits` from Elasticsearch (`503` if ES is unavailable). |
| | `POST /user/{u}/reindex/{f}` | Reindexes `dataset_processed.csv` from the `.zip` into Elasticsearch. |
| **3D Globe** | `GET /globe/{u}/{f}` | Interactive WebGL (Three.js) HTML page. |
| | `GET /user/{u}/geodata/{f}` | Returns cached `geodata.json` directly from the `.zip`. |
| | `GET /user/{u}/geosearch/{f}?q=keyword` | Filters geographic clusters using Elasticsearch. |
| **Public** | `GET /public/trees` | Lists published trees in the community catalog. |
| | `POST /user/{u}/publish/{f}` · `DELETE .../unpublish/{f}` | Publishes or unpublishes a tree (copying or deleting its ES index). |
| | `GET /public/{visualize,node_hierarchy,globe,geodata,geosearch}/...` | Open access to published trees (`user_id="public"`). |

### JSON Response Examples

<details>
<summary><strong>GET /status/{task_id}</strong></summary>

```json
{
  "status": "processing",
  "progress": 68,
  "message": "Stage 3: Building polarized dendrogram...",
  "error": null,
  "result_path": null,
  "queue_position": null
}
```
</details>

<details>
<summary><strong>GET /user/{u}/visualize/{f}</strong></summary>

```json
{
  "count": 3,
  "ids": [0, 10, 1],
  "x": [0.0, 150.0, 300.0],
  "y": [300.0, 0.0, 300.0],
  "c": [0.92, 0.51, 0.11],
  "s": [],
  "l": [1, 0, 1, 2],
  "title": "Climate Change Debate",
  "timelineLabels": ["2022-01-01 00:00", "..."],
  "sizesOverTime": [[0.1, 1.0], [0.2, 1.0], [0.3, 1.0]],
  "colorsOverTime": [[0.9, 0.92], [0.5, 0.51], [0.1, 0.11]],
  "densities": [0.45, 1.0]
}
```
</details>

<details>
<summary><strong>GET /user/{u}/node_details/{f}/{node_id}</strong></summary>

```json
{
  "id": 10,
  "type": "internal",
  "name": "climate_energy_policy",
  "stance": "50% Pro, 50% Anti, 0% Neutral",
  "argument": "While advocates highlight renewable energy to curb emissions, critics focus on energy costs and taxation.",
  "sub_topics": [
    {
      "id": 0,
      "name": "solar_wind_clean",
      "stance": "favor",
      "argument": "Investing in solar and wind accelerates decarbonization.",
      "op1": "Clean solar energy is great",
      "op2": "Support green tech",
      "op3": "Love wind power"
    }
  ]
}
```
</details>

<details>
<summary><strong>GET /user/{u}/search/{f}?q=solar</strong></summary>

```json
{
  "query": "solar",
  "total_hits": 42,
  "matching_topic_ids": [0, 4, 7]
}
```
</details>

---

## Environment Variables (`config.py`)

Copy [`.env.example`](./.env.example) to `.env` to customize the server environment without modifying code:

| Variable | Default | Description |
| :--- | :--- | :--- |
| `HOST` / `PORT` | `0.0.0.0` / `8000` | Address and port where Uvicorn listens. |
| `DEBUG` | `False` | Enables auto-reload in development. |
| `ES_HOST` | `http://127.0.0.1:9200` | Elasticsearch cluster URL. |
| `ES_ENABLED` | `True` | Enables or disables the Elasticsearch connection. |
| `LLM_PROVIDER` | `ollama` | Inference backend: `"ollama"` or `"llama-cpp"`. |
| `OLLAMA_HOST` | `http://127.0.0.1:11434` | Ollama server URL. |
| `OLLAMA_MODEL` | `gemma3:4b` | Model name in Ollama (e.g., `gemma3:4b`, `gemma4:e4b`, `gemma4:12b`). |
| `LLAMA_CPP_MODEL_PATH` | `""` | Local path to a `.gguf` model (only when `LLM_PROVIDER=llama-cpp`). |
| `STANCE_TARGET_PER_CLASS` | `150` | Minimum Pro/Anti sample quota for the Teacher LLM (and balanced cap per class in SetFit). |
| `STANCE_MAX_LLM_SAMPLES` | `1500` | Maximum number of opinions classified by the LLM before training SetFit. |
| `STANCE_SETFIT_MODEL` | `paraphrase-multilingual-MiniLM-L12-v2` | Base embedding model used by SetFit to predict the rest of the dataset. |
| `UPLOAD_DIR` / `RESULTS_DIR` | `./uploads`, `./results` | Directories for temporary CSV uploads and persisted `.zip` stance trees. |

---

## Installation and Execution

### Option 1: Docker + NVIDIA GPU
```bash
cd backend
docker build -t polvizx-backend .
docker run --gpus all -p 8000:8000 \
  -e ES_HOST=http://host.docker.internal:9200 \
  -e OLLAMA_HOST=http://host.docker.internal:11434 \
  -v $(pwd)/results:/app/results \
  polvizx-backend
```

### Option 2: Python Environment on Linux
```bash
cd backend
cp .env.example .env
pip install --extra-index-url=https://pypi.nvidia.com cuml-cu12 -r requirements.txt
ollama pull gemma3:4b
uvicorn main:app --host 0.0.0.0 --port 8000
```
