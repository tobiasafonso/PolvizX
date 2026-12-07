# PolvizX — Visualización Interactiva de Árboles de Posturas (*Stance Trees*)

**PolvizX** es una plataforma multiplataforma de analítica visual para explorar y analizar la polarización de opiniones en redes sociales y medios digitales mediante **Árboles de Posturas (*Stance Trees*)**.

El proyecto es la evolución multiplataforma de **POLVIZ**, desarrollado en el **ICIC (Instituto de Ciencias e Ingeniería de la Computación, CONICET–UNS)** y el Departamento de Ciencias e Ingeniería de la Computación de la **Universidad Nacional del Sur (UNS)**, Bahía Blanca, Argentina. Este proyecto cuenta con el financiamiento de **Google** a través del programa internacional **Google Academic Research Award (GARA)** (*Society-Centered AI*).

---

## ¿Qué permite hacer PolvizX?

A partir de un conjunto de opiniones o tweets sobre un tema de debate, **PolvizX** construye un árbol jerárquico polarizado donde cada rama y cada hoja sintetizan argumentos y posturas:

* **Pipeline de 5 etapas:** recolección y deduplicación (`MinHash LSH`) -> detección/polarización de posturas -> modelado temático jerárquico en GPU (`SBERT` + `RAPIDS cuML` + `BERTopic`) -> síntesis argumental con LLM (`Gemma` vía Ollama) -> construcción global del árbol.
* **Exploración interactiva multiplataforma:** árbol 2D polarizado, evolución temporal en 21 cortes (*timeline* animado + mapa de calor), globo geoespacial 3D (WebGL/Three.js), vista jerárquica por nodos y Treemap, búsqueda textual instantánea (`Elasticsearch`), verificación en vivo de tweets vía oEmbed y catálogo comunitario de árboles públicos.

---

## Componentes del Repositorio

| Módulo | Stack | Estado | Documentación |
| :--- | :--- | :---: | :--- |
| **[`backend/`](./backend/)** | Python, FastAPI, BERTopic, RAPIDS cuML (GPU), Ollama (Gemma), Elasticsearch, Three.js | Disponible | **[Ver documentación completa del Backend](./backend/README.md)** |
| **[`frontend/`](./frontend/)** | Kotlin Multiplatform, Compose Multiplatform, Ktor, Firebase Auth (Android, iOS, Desktop, Web) | Disponible | **[Ver documentación completa del Frontend](./frontend/README.md)** |

---

## Inicio Rápido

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

Para ver los diagramas de arquitectura, flujos, configuración por plataforma y despliegue con Docker + GPU, consultá **[`backend/README.md`](./backend/README.md)** y **[`frontend/README.md`](./frontend/README.md)**.
