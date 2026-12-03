# PolvizX / StanceTrees — Backend API

Backend modular en **Python / FastAPI** para construir, almacenar, buscar y visualizar **Árboles de Posturas (*Stance Trees*)** a partir de colecciones de opiniones o tweets.

A partir de un archivo CSV de opiniones, el sistema ejecuta un **pipeline de 5 etapas** que combina:
* **MinHash LSH** para deduplicación léxica rápida.
* **SBERT + RAPIDS cuML (`cuUMAP` / `cuHDBSCAN`) + BERTopic en GPU NVIDIA** para descubrir y jerarquizar los temas del debate:
  * **SBERT (`SentenceTransformer`)** convierte cada opinión en un vector numérico de 384 dimensiones que captura su significado semántico.
  * **`cuUMAP` (RAPIDS cuML)** reduce esos vectores de 384 a 5 dimensiones preservando vecindarios semánticos, evitando la maldición de la dimensionalidad.
  * **`cuHDBSCAN` (RAPIDS cuML)** agrupa los vectores cercanos en clusters por densidad y separa como ruido (`Topic = -1`) las opiniones aisladas.
  * **BERTopic** nombra cada cluster con sus palabras clave más representativas y los une progresivamente en un árbol jerárquico (dendrograma) polarizado por postura.
* **Ollama (Gemma)** para síntesis argumental de tópicos hoja y síntesis global *bottom-up* de ramas internas.
* **TimelineEngine** (21 percentiles + densidad temporal) y **GeoDataService** (clustering geoespacial ~11 km + globo 3D WebGL).
* **Elasticsearch** para búsqueda textual instantánea sobre los tópicos y el globo 3D.

---

## Tabla de Contenidos

1. [Cómo funciona el Backend (3 Diagramas)](#-cómo-funciona-el-backend-3-diagramas)
2. [Las 5 Etapas del Pipeline](#-las-5-etapas-del-pipeline)
3. [Estructura de Carpetas y Archivos](#-estructura-de-carpetas-y-archivos)
4. [Formato del Paquete `StanceTree_{id}.zip`](#-formato-del-paquete-stancetree_idzip)
5. [Formato de Entrada (CSV y `mapping_config`)](#-formato-de-entrada-csv-y-mapping_config)
6. [Referencia de Endpoints REST y Ejemplos JSON](#-referencia-de-endpoints-rest-y-ejemplos-json)
7. [Variables de Entorno (`config.py`)](#-variables-de-entorno-configpy)
8. [Instalación y Ejecución](#-instalación-y-ejecución)

---

## 🧭 Cómo funciona el Backend (3 Diagramas)

### 1. Transformación de Datos en el Pipeline (`PipelineContext`, Etapa 1 → 5)
Muestra qué entra, qué transforma cada etapa y qué artefactos se generan al final:

```mermaid
flowchart TD
    IN["CSV crudo en uploads/ + mapping_config"] --> S1

    subgraph S1["Stage 1 - stage1_collection.py"]
        S1A["pd.read_csv + TweetDataset.apply_mapping"]
        S1B["Filtra full_text > 10 chars y >= 20 filas"]
        S1C["MinHashDeduplicator (Jaccard >= 0.8)"]
        S1A --> S1B --> S1C
    end

    S1 -->|"ctx.df, ctx.df_unique, ctx.expand_map"| S2

    subgraph S2["Stage 2 - stage2_stance_detection.py"]
        S2A["Detecta stance_col (0.0 Anti / 1.0 Neu / 2.0 Pro)"]
        S2B["Inyecta ' Stance_Pro' y ' Stance_Anti' en df_unique"]
        S2A --> S2B
    end

    S2 -->|"ctx.df_unique polarizado"| S3

    subgraph S3["Stage 3 - stage3_topic_modeling.py (GPU)"]
        S3A["_fit_topic_model: SBERT -> cuUMAP (384D->5D) -> cuHDBSCAN -> BERTopic"]
        S3B["_expand_topics_to_duplicates: asigna ctx.df['Topic']"]
        S3C["_build_polarized_hierarchy: dendrograma + Color (0.0..1.0)"]
        S3D["_extract_leaf_arguments: op1, op2, op3 sin tokens Stance"]
        S3E["Libera VRAM GPU (gc.collect + cuda.empty_cache)"]
        S3F["_build_timeline: 21 percentiles, sizes y colors (0.0..1.0)"]
        S3G["geo_service.get_geodata_response: clusters ~11 km + timeline"]
        S3A --> S3B --> S3C --> S3D --> S3E --> S3F --> S3G
    end

    S3 -->|"hier_topics, args_rows, timeline_json_str, geodata_res"| S4

    subgraph S4["Stage 4 - stage4_argument_synthesis.py"]
        S4A["Si Ollama activo: sintetiza argument_gemma de cada hoja"]
    end

    S4 -->|"args_rows con argument_gemma"| S5

    subgraph S5["Stage 5 - stage5_tree_construction.py"]
        S5A["_synthesize_branch_arguments: síntesis bottom-up de ramas"]
        S5B["Empaqueta los 6 archivos en StanceTree_{id8}.zip"]
        S5C["es_service.index_tweets (excluye Topic -1)"]
        S5A --> S5B --> S5C
    end

    S5 --> OUT1[("results/{user_id}/StanceTree_{id8}.zip")]
    S5 --> OUT2[("Elasticsearch: stancetrees_{user}_{file}")]
    S5 -.->|"finally en orchestrator.py"| DEL["Borra CSV temporal de uploads/"]
```

---

### 2. Mapa de Capas y Dependencias (Quién usa a quién)
El proyecto se organiza en **4 capas limpias** (los routers nunca contienen lógica de negocio):

```mermaid
flowchart LR
    subgraph L1["1. Entrada HTTP (routers/)"]
        R_DS["datasets_router.py"]
        R_TR["trees_router.py"]
        R_PU["public_router.py"]
        R_GE["geo_router.py"]
        R_SE["search_router.py"]
    end

    subgraph L2["2. Orquestación y Pipeline"]
        TPS["topic_pipeline_service.py"]
        ORCH["orchestrator.py (Lock GPU + JOBS)"]
        STG["stage1..stage5 + context.py"]
    end

    subgraph L3["3. Servicios de Dominio (services/)"]
        TLS["tree_layout_service.py"]
        GEO["geo_service.py"]
        ESS["elasticsearch_service.py"]
        LLM["llm_service.py"]
        TME["timeline_engine.py"]
        DED["deduplication_service.py"]
    end

    subgraph L4["4. Datos y Disco (models/ + repositories/)"]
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

### 3. Flujo de Lectura ante cada acción en el Cliente
Una vez generado el `.zip`, todas las consultas leen los archivos en memoria (sin descomprimir a disco) o consultan Elasticsearch:

```mermaid
flowchart LR
    U1["Abrir Árbol"] --> E1["GET /visualize/{file}"] --> M1["TreeLayoutService.process_visual_data"]
    M1 --> Z1["ZIP: hierarchical_topics + arguments + metadata + timeline"]

    U2["Clic en Nodo"] --> E2["GET /node_details/{file}/{id}"] --> M2["TreeLayoutService.process_node_details"]
    M2 --> Z2["ZIP: hierarchical_topics + arguments (DFS hojas + % posturas)"]

    U3["Ver Opiniones"] --> E3["GET /node_items/{file}/{id}"] --> M3["TreeLayoutService.process_node_items"]
    M3 --> Z3["ZIP: dataset_processed + hierarchical_topics"]

    U4["Buscar Palabra"] --> E4["GET /search/{file}?q="] --> M4["ElasticsearchService.search_topic_ids"]
    M4 --> ES1[("ES: agregación por topic_id")]

    U5["Abrir Globo 3D"] --> E5["GET /geodata/{file}"] --> M5["StanceTreeArchive.get_geodata"]
    M5 --> Z5["ZIP: geodata.json (cacheado)"]

    U6["Buscar en Globo 3D"] --> E6["GET /geosearch/{file}?q="] --> M6["GeoDataService.get_geodata_search_response"]
    M6 --> ES2[("ES: textos coincidentes -> filtra dataset_processed")]

    U7["Renombrar / Publicar"] --> E7["POST /rename o /publish"] --> M7["TreeRepository"]
    M7 --> SYNC["Actualiza .zip en disco + sincroniza índice en ES"]
```

---

## 🧪 Las 5 Etapas del Pipeline

El procesamiento corre en segundo plano coordinado por [`PipelineOrchestrator`](./pipeline/orchestrator.py) (protegido con un `threading.Lock` para evitar colisiones de VRAM cuando llegan dos datasets a la vez) pasando una instancia compartida de [`PipelineContext`](./pipeline/context.py):

| Etapa | Archivo | Progreso | Qué hace en concreto |
| :---: | :--- | :---: | :--- |
| **1** | [`stage1_collection.py`](./pipeline/stage1_collection.py) | `2% → 15%` | **Topic-guided opinion collection:** lee el CSV, normaliza columnas vía `TweetDataset.apply_mapping`, filtra opiniones cortas (`<= 10` chars) y deduplica retweets/copias con `MinHashDeduplicator` (shingles de 5 chars, 128 permutaciones, Jaccard ≥ 0.8), devolviendo `df_unique` y `expand_map`. |
| **2** | [`stage2_stance_detection.py`](./pipeline/stage2_stance_detection.py) | `18% → 25%` | **Stance detection:** detecta la columna de postura (`2.0` Pro / `1.0` Neutral / `0.0` Anti) e inyecta `' Stance_Pro'` / `' Stance_Anti'` únicamente en `df_unique['full_text']` para que los embeddings separen opiniones opuestas sin ensuciar el texto original en `ctx.df`. |
| **3** | [`stage3_topic_modeling.py`](./pipeline/stage3_topic_modeling.py) | `30% → 80%` | **Topic modeling & polarization analysis:** genera embeddings con SBERT en CUDA, reduce de 384D a 5D con `cuUMAP` (`metric="cosine"`, `min_dist=0.0`), agrupa con `cuHDBSCAN`, entrena `BERTopic` (`KeyBERTInspired`), propaga tópicos a duplicados con `expand_map`, construye el dendrograma polarizado (`Color` en `0.0..1.0`), extrae y limpia `op1`–`op3`, libera VRAM, calcula los 21 cortes del timeline (`searchsorted` + `cumsum`) y precomputa `geodata_res`. |
| **4** | [`stage4_argument_synthesis.py`](./pipeline/stage4_argument_synthesis.py) | `82% → 89%` | **LLM-based argument synthesis:** si Ollama está activo, envía `op1`, `op2`, `op3` de cada tópico hoja a Gemma para generar un resumen conciso de 1–2 oraciones en `argument_gemma`. |
| **5** | [`stage5_tree_construction.py`](./pipeline/stage5_tree_construction.py) | `90% → 100%` | **Stance tree construction:** sintetiza *bottom-up* (ordenado por `Distance` ascendente) los argumentos globales de cada rama interna combinando sus hijos, empaqueta el archivo `StanceTree_{task_id[:8]}.zip` e indexa `ctx.df` en Elasticsearch. |

> **Modo `stage="3"`:** permite subir un `.zip` ya generado para re-ejecutar únicamente **Stage 4 → Stage 5** (regenerando la síntesis LLM sin volver a correr BERTopic en GPU).

---

## 📁 Estructura de Carpetas y Archivos

```text
backend/
├── main.py                          # Punto de entrada FastAPI, lifespan, CORS y GET /
├── config.py                        # Configuración centralizada (Settings / .env)
├── requirements.txt                 # Dependencias Python
├── Dockerfile                       # Imagen GPU (PyTorch CUDA 12.4 + RAPIDS cuML)
├── .env.example                     # Plantilla de variables de entorno
│
├── pipeline/                        # Motor científico modular de 5 etapas
│   ├── context.py                   # PipelineContext: estado compartido en memoria
│   ├── orchestrator.py              # PipelineOrchestrator, JOBS, lock GPU y cleanup
│   ├── stage1_collection.py         # Etapa 1: Ingesta CSV y deduplicación MinHash
│   ├── stage2_stance_detection.py   # Etapa 2: Detección e inyección semántica de postura
│   ├── stage3_topic_modeling.py     # Etapa 3: SBERT, cuML, BERTopic, Timeline y Geodatos
│   ├── stage4_argument_synthesis.py # Etapa 4: Síntesis argumental de hojas (LLM)
│   └── stage5_tree_construction.py  # Etapa 5: Síntesis de ramas, ZIP e indexación ES
│
├── routers/                         # Controladores REST (sin lógica de negocio)
│   ├── datasets_router.py           # POST /upload-dataset, GET /status/{task_id}
│   ├── trees_router.py              # Listado, descarga, layout, jerarquía, detalles, ítems y rename
│   ├── public_router.py             # Catálogo comunidad y publicación/despublicación
│   ├── geo_router.py                # Globo 3D HTML, geodatos cacheados y geo-búsqueda
│   └── search_router.py             # Búsqueda textual en Elasticsearch y reindexación
│
├── services/                        # Servicios de dominio reutilizables
│   ├── tree_layout_service.py       # Layout 2D in-order, DFS de hojas, BFS, detalles e ítems
│   ├── geo_service.py               # Clustering geográfico (~11 km), timeline y render globo
│   ├── elasticsearch_service.py     # Índices ES, bulk indexing, búsquedas y sincronización
│   ├── llm_service.py               # Cliente Ollama / llama-cpp (Gemma / Llama)
│   ├── timeline_engine.py           # 21 percentiles, densidades (1/Δt) y etiquetas UTC
│   ├── deduplication_service.py     # Shingles (k=5) + MinHashLSH
│   └── topic_pipeline_service.py    # Fachada hacia PipelineOrchestrator
│
├── models/                          # Abstracciones de datos y esquemas Pydantic
│   ├── archive.py                   # StanceTreeArchive: context manager para leer el .zip
│   ├── dataset_wrapper.py           # TweetDataset: mapping, columnas, geo y Snowflake IDs
│   ├── dataset.py                   # Esquemas de upload, mapping y status
│   └── tree.py                      # Esquemas de nodos, árbol y listados
│
├── repositories/
│   └── tree_repository.py           # Gestión de .zip en results/ sincronizada con ES
│
└── templates/
    └── globe.html                   # Interfaz 3D interactiva del globo (Three.js / WebGL)
```

---

## 📦 Formato del Paquete `StanceTree_{id}.zip`

Cada árbol procesado se guarda como un único archivo autocontenido con **6 artefactos canónicos**, leídos en memoria por [`StanceTreeArchive`](./models/archive.py):

| Archivo interno | Método de lectura | Contenido |
| :--- | :--- | :--- |
| `hierarchical_topics.csv` | `get_hierarchy_df()` | Ramas del dendrograma (`Parent_ID`, `Parent_Name`, `Child_Left_ID`, `Child_Right_ID`, `Distance`, `Topics`, `Color`, `argument_gemma`). |
| `arguments.csv` | `get_arguments_df()` | Tópicos hoja (`topic`, `op1`, `op2`, `op3`, `argument_gemma`, `color`, `stance`). |
| `dataset_processed.csv` | `get_dataset_df()` | Todas las opiniones etiquetadas con `Topic` (columnas de ID de Twitter leídas como `str` para evitar pérdida de precisión en 64 bits). |
| `metadata.json` | `get_metadata()` | `{"is_twitter": bool, "title": str}`. |
| `timeline.json` | `get_timeline()` | `timelineLabels` (21 fechas UTC), `densities` (20 valores en `0..1`) y `nodes[id]` con `sizes` y `colors` acumulados en `0..1`. |
| `geodata.json` | `get_geodata()` | Puntos agrupados por grilla de `0.1°` (~11 km), estadísticas globales y series temporales por cluster. |

---

## 📄 Formato de Entrada (CSV y `mapping_config`)

### Ejemplo de CSV de entrada
El backend detecta columnas automáticamente por nombres comunes (`full_text`/`text`/`document`, `stance_t`/`stance`, `latitude`/`lat`, `longitude`/`lon`/`lng`, `tweet_id`/`id`, `created_at`/`date`), o bien usando un `mapping_config` explícito:

```csv
tweet_id,full_text,stance_t,latitude,longitude,created_at
1512345678901234567,"Renewable energy reduces emissions long term",2.0,-38.7183,-62.2663,2022-04-08 14:20:00
1512345678909876543,"Carbon taxes hurt working families every winter",0.0,-34.6037,-58.3816,2022-04-08 15:05:00
```

* **Escala interna de postura (`stance_t`):** `2.0` = Pro (a favor) · `1.0` = Neutral · `0.0` = Anti (en contra).
* **Extracción de fechas (`TweetDataset.extract_timestamps`):**
  1. Si `isTwitterDataset` es `true` y hay ID de Twitter, decodifica la fecha exacta en milisegundos con **Twitter Snowflake**: `(int(id) >> 22) + 1288834974657`.
  2. Si no, parsea la columna de fecha (`created_at`, `date`, `timestamp`, `time`).
  3. Si no existen fechas, usa el índice de fila (`0, 1, 2, ...`).

### Ejemplo de `mapping_config` (campo opcional de `POST /upload-dataset`)
```json
{
  "textColumn": "comentario",
  "stanceColumn": "postura",
  "proValues": ["Pro", "favor", "2.0"],
  "antiValues": ["Anti", "contra", "0.0"],
  "latitudeColumn": "lat",
  "longitudeColumn": "lng",
  "isTwitterDataset": true,
  "tweetIdColumn": "status_id"
}
```

---

## 🌐 Referencia de Endpoints REST y Ejemplos JSON

Documentación interactiva Swagger disponible al levantar el servidor en `http://localhost:8000/docs`.

| Grupo | Método y Ruta | Descripción |
| :--- | :--- | :--- |
| **Salud** | `GET /` | Estado del servidor, Elasticsearch y LLM. |
| **Pipeline** | `POST /upload-dataset` | Sube CSV (`stage=2`) o ZIP (`stage=3`) y encola el procesamiento en segundo plano. |
| | `GET /status/{task_id}` | Progreso (`0..100`), mensaje actual, `queue_position` y `result_path`. |
| **Árboles** | `GET /user/{u}/trees` | Lista los `.zip` del usuario ordenados por fecha de modificación. |
| | `GET /user/{u}/visualize/{f}` | Layout 2D completo + timeline (alias: `/user/{u}/tree_visual_data/{f}`). |
| | `GET /user/{u}/node_hierarchy/{f}/{id}?levels=1` | Subárbol desde `id` hasta profundidad `levels`. |
| | `GET /user/{u}/node_details/{f}/{id}` | Argumento LLM, porcentajes de postura y sub-tópicos. |
| | `GET /user/{u}/node_items/{f}/{id}` | Opiniones individuales (`text`, `stance`, `tweet_id`) del nodo. |
| | `GET /user/{u}/download/{f}` | Descarga directa del `.zip`. |
| | `POST /user/{u}/rename` | Renombra el `.zip` y sincroniza el índice en Elasticsearch. |
| **Búsqueda** | `GET /user/{u}/search/{f}?q=palabra` | Devuelve `matching_topic_ids` y `total_hits` desde Elasticsearch (`503` si ES falla). |
| | `POST /user/{u}/reindex/{f}` | Reindexa `dataset_processed.csv` del `.zip` en Elasticsearch. |
| **Globo 3D** | `GET /globe/{u}/{f}` | Página HTML interactiva WebGL (Three.js). |
| | `GET /user/{u}/geodata/{f}` | Devuelve `geodata.json` cacheado directo del `.zip`. |
| | `GET /user/{u}/geosearch/{f}?q=palabra` | Filtra puntos geográficos usando Elasticsearch. |
| **Públicos** | `GET /public/trees` | Lista los árboles del catálogo comunitario. |
| | `POST /user/{u}/publish/{f}` · `DELETE .../unpublish/{f}` | Publica o despublica un árbol (copiando o borrando su índice en ES). |
| | `GET /public/{visualize,node_hierarchy,globe,geodata,geosearch}/...` | Acceso abierto a árboles publicados (`user_id="public"`). |

### Ejemplos de respuestas JSON

<details>
<summary><strong>GET /status/{task_id}</strong></summary>

```json
{
  "status": "processing",
  "progress": 68,
  "message": "Stage 3: Construyendo dendrograma polarizado...",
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

## ⚙️ Variables de Entorno (`config.py`)

Copiá [`.env.example`](./.env.example) a `.env` para personalizar el entorno del servidor sin editar código:

| Variable | Valor por defecto | Descripción |
| :--- | :--- | :--- |
| `HOST` / `PORT` | `0.0.0.0` / `8000` | Dirección y puerto donde escucha Uvicorn. |
| `DEBUG` | `False` | Activa recarga automática en desarrollo. |
| `ES_HOST` | `http://127.0.0.1:9200` | URL del clúster de Elasticsearch. |
| `ES_ENABLED` | `True` | Habilita o deshabilita la conexión con Elasticsearch. |
| `LLM_PROVIDER` | `ollama` | Motor de inferencia: `"ollama"` o `"llama-cpp"`. |
| `OLLAMA_HOST` | `http://127.0.0.1:11434` | URL del servidor Ollama. |
| `OLLAMA_MODEL` | `gemma:2b` | Modelo en Ollama (ej. `gemma:2b`, `gemma4:e4b`, `gemma4:12b`). |
| `LLAMA_CPP_MODEL_PATH` | `""` | Ruta local a un `.gguf` (solo si `LLM_PROVIDER=llama-cpp`). |
| `UPLOAD_DIR` / `RESULTS_DIR` | `./uploads`, `./results` | Carpetas de CSVs temporales y árboles `.zip` persistidos. |

---

## 🚀 Instalación y Ejecución

### Requisitos de Hardware (Servidor Linux con GPU)
* **SO:** Linux x86_64 (requerido por NVIDIA RAPIDS `cuML`).
* **GPU:** NVIDIA con CUDA (8 GB VRAM mínimo; 12–16 GB+ recomendado).
* **RAM:** 16–32 GB.
* **Servicios externos:** Elasticsearch 8.x y Ollama (opcional: si Ollama está apagado, Stage 4 y Stage 5 se saltan la síntesis sin fallar).

### Opción 1: Docker + GPU NVIDIA (Recomendado)
```bash
cd backend
docker build -t polvizx-backend .
docker run --gpus all -p 8000:8000 \
  -e ES_HOST=http://host.docker.internal:9200 \
  -e OLLAMA_HOST=http://host.docker.internal:11434 \
  -v $(pwd)/results:/app/results \
  polvizx-backend
```

### Opción 2: Entorno Python en Linux
```bash
cd backend
cp .env.example .env
pip install --extra-index-url=https://pypi.nvidia.com cuml-cu12 -r requirements.txt
ollama pull gemma:2b
uvicorn main:app --host 0.0.0.0 --port 8000
```
