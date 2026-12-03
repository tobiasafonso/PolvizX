# PolvizX — Visualización Interactiva de Árboles de Posturas (*Stance Trees*)

**PolvizX** es una plataforma multiplataforma de analítica visual para explorar y analizar la polarización de opiniones en redes sociales y medios digitales mediante **Árboles de Posturas (*Stance Trees*)**.

El proyecto es la evolución multiplataforma de **POLVIZ**, desarrollado en el **ICIC (Instituto de Ciencias e Ingeniería de la Computación, CONICET–UNS)** y el Departamento de Ciencias e Ingeniería de la Computación de la **Universidad Nacional del Sur (UNS)**, Bahía Blanca, Argentina.

---

## Financiamiento y Reconocimiento

Este proyecto cuenta con el financiamiento de **Google** a través del programa internacional **Google Academic Research Award (GARA)** (*Society-Centered AI*), en el marco del proyecto de investigación:

> ***“Empowering Inclusive E-Deliberation by Harnessing Collective Wisdom and Minority Perspectives”***  
> *(Empoderando la Deliberación Electrónica Inclusiva Aprovechando la Sabiduría Colectiva y las Perspectivas de las Minorías)*  
> Dirigido por **Ana Maguitman** y **Carlos Chesñevar** (ICIC, CONICET–UNS).

---

## ¿Qué permite hacer PolvizX?

A partir de un conjunto de opiniones o tweets sobre un tema de debate, **PolvizX** construye un árbol jerárquico polarizado donde cada rama y cada hoja sintetizan argumentos y posturas:

* **Pipeline de 5 etapas:** recolección y deduplicación (`MinHash LSH`) → detección/polarización de posturas → modelado temático jerárquico en GPU (`SBERT` + `RAPIDS cuML` + `BERTopic`) → síntesis argumental con LLM (`Gemma` vía Ollama) → construcción global del árbol.
* **Exploración interactiva:** árbol 2D polarizado, evolución temporal en 21 cortes (*timeline* animado), globo geoespacial 3D (WebGL/Three.js), búsqueda textual instantánea (`Elasticsearch`) y catálogo comunitario de árboles públicos.

---

## Componentes del Repositorio

| Módulo | Stack | Estado | Documentación |
| :--- | :--- | :---: | :--- |
| **[`backend/`](./backend/)** | Python, FastAPI, BERTopic, RAPIDS cuML (GPU), Ollama (Gemma), Elasticsearch, Three.js | Disponible | **[Ver documentación completa del Backend →](./backend/README.md)** |
| **`frontend/`** *(próximamente)* | Kotlin Multiplatform / Compose Multiplatform (Android, iOS, Desktop, Web) | En integración | Se incorporará próximamente en este mismo repositorio |

---

## Inicio Rápido (Backend)

```bash
cd backend
cp .env.example .env
pip install --extra-index-url=https://pypi.nvidia.com cuml-cu12 -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

Para ver los diagramas de arquitectura, el flujo de las 5 etapas, ejemplos de CSV/JSON, endpoints REST y despliegue con Docker + GPU, consultá **[`backend/README.md`](./backend/README.md)**.
