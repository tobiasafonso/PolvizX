import gc
import ast
import json
from difflib import SequenceMatcher
from typing import List, Optional, Tuple
import numpy as np
import pandas as pd

from models.dataset_wrapper import TweetDataset
from services.timeline_engine import timeline_engine
from services.geo_service import geo_service
from services.tree_layout_service import TreeLayoutService
from pipeline.context import PipelineContext


def _normalize_stances(values) -> np.ndarray:
    arr = pd.to_numeric(pd.Series(values), errors="coerce")
    return np.select(
        [arr == 2.0, arr == 0.0, arr.notna()],
        [1.0, 0.0, 0.5],
        default=np.nan
    )


def compute_adaptive_min_df(num_docs: int) -> int:
    """Ajusta min_df de CountVectorizer al tamano del dataset para no perder vocabulario en datasets chicos."""
    if num_docs < 100:
        return 2
    if num_docs < 1000:
        return max(2, num_docs // 100)
    return 10


def select_diverse_opinions(
    candidate_docs: List[str],
    candidate_embeddings: np.ndarray,
    topic_embedding: np.ndarray,
    n_docs: int = 3,
    max_similarity: float = 0.3,
    max_candidates: int = 200,
) -> List[str]:
    """Elige las opiniones mas representativas del topico asegurando diversidad textual entre ellas."""
    if not candidate_docs:
        return [""] * n_docs

    cleaned_docs = [
        str(op).replace(" Stance_Pro", "").replace(" Stance_Anti", "").strip()
        for op in candidate_docs
    ]
    if len(cleaned_docs) <= n_docs:
        result = [doc[:300] for doc in cleaned_docs]
        return result + [""] * (n_docs - len(result))

    # Ordenamos por similitud coseno contra el embedding de las palabras clave del topico
    doc_norms = np.linalg.norm(candidate_embeddings, axis=1) + 1e-12
    topic_norm = float(np.linalg.norm(topic_embedding)) + 1e-12
    similarities = (candidate_embeddings @ topic_embedding) / (doc_norms * topic_norm)
    ranked_indices = np.argsort(-similarities)[:max_candidates]

    selected: List[str] = []
    fallback: List[Tuple[float, str]] = []
    for idx in ranked_indices:
        cand = cleaned_docs[int(idx)]
        if not cand or cand in selected:
            continue
        max_sim = max((SequenceMatcher(None, cand, prev).ratio() for prev in selected), default=0.0)
        if max_sim < max_similarity:
            selected.append(cand)
            if len(selected) >= n_docs:
                break
        else:
            fallback.append((max_sim, cand))

    # Si faltan opiniones, completamos priorizando las menos parecidas a las ya seleccionadas
    fallback.sort(key=lambda pair: pair[0])
    for _, cand in fallback:
        if len(selected) >= n_docs:
            break
        if cand not in selected:
            selected.append(cand)

    result = [doc[:300] for doc in selected[:n_docs]]
    return result + [""] * (n_docs - len(result))


def _calc_color(stances) -> float:
    if not stances:
        return 0.5
    norm = _normalize_stances(stances)
    valid = norm[~np.isnan(norm)]
    return float(np.mean(valid)) if len(valid) > 0 else 0.5


# Calcula el tamaño y color acumulado de un nodo en cada uno de los 21 cortes temporales
def _node_timeline_series(
    timestamps: np.ndarray,
    stances: Optional[np.ndarray],
    bin_thresholds: list,
    default_color: float,
) -> dict:
    if len(timestamps) == 0 or not bin_thresholds:
        return {
            "sizes": [0.0] * len(bin_thresholds),
            "colors": [default_color] * len(bin_thresholds),
        }

    order = np.argsort(timestamps)
    sorted_ts = timestamps[order]
    cut_counts = np.searchsorted(sorted_ts, bin_thresholds, side="right")
    sizes = [float(count / len(sorted_ts)) for count in cut_counts]

    if stances is None:
        return {"sizes": sizes, "colors": [default_color] * len(bin_thresholds)}

    sorted_stances = stances[order]
    valid = ~np.isnan(sorted_stances)
    valid_cumsum = np.cumsum(valid)
    stance_cumsum = np.cumsum(np.where(valid, sorted_stances, 0.0))

    colors = []
    for count in cut_counts:
        if count > 0 and valid_cumsum[count - 1] > 0:
            colors.append(float(stance_cumsum[count - 1] / valid_cumsum[count - 1]))
        else:
            colors.append(default_color)

    return {"sizes": sizes, "colors": colors}


class Stage3TopicModeling:
    #-----------------------------------------------------------------------------------------------------------------#
    #                               Etapa 3: Topic modeling and polarization analysis                                 #
    #----Responsabilidad:---------------------------------------------------------------------------------------------#
    #    - Transformacion de cada opinion en un vector                                                                #
    #    - Reduccion de los vectores de 384 dimensiones a 5                                                           #
    #    - Filtro de las opiniones ruido                                                                              #
    #    - Generar modelo BERT para clasificar las opiniones y posterior clasificacion de las opiniones con el modelo #
    #    - Agregar las opiniones duplicadas representadas en los topicos                                              #
    #    - Construccion del dendrograma polarizado                                                                    #
    #    - Generacion de la evolucion del arbol al paso del tiempo                                                    #
    #    - Precomputacion de los geodatos                                                                             #
    #-----------------------------------------------------------------------------------------------------------------#

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        # Detección de aceleración por GPU CUDA
        import torch
        docs = ctx.df_unique["full_text"].tolist()

        topic_model, embedding_model, embeddings = self._fit_topic_model(ctx, docs)
        self._expand_topics_to_duplicates(ctx)

        topic_stance_map = (
            ctx.df.groupby("Topic")[ctx.stance_col].apply(list).to_dict()
            if ctx.stance_col else {}
        )
        ctx.hier_topics = self._build_polarized_hierarchy(ctx, topic_model, docs, topic_stance_map)
        ctx.args_rows = self._extract_leaf_arguments(
            ctx, topic_model, embedding_model, embeddings, topic_stance_map
        )

        # 6. Liberacion de memoria GPU, para que no crashee en la proxima etapa, por falta de memoria
        del topic_model
        del embedding_model
        del embeddings
        ctx.df_unique = None
        gc.collect()
        if torch.cuda.is_available():
            torch.cuda.empty_cache()

        # 7. Dinamica temporal del arbol (TimelineEngine), evolucion de tamaño y postura a lo largo del tiempo
        ctx.timeline_json_str = self._build_timeline(ctx)

        # 8. Precomputacion de geodatos
        ctx.update_status(78, "Stage 3: Precomputando distribucion geoespacial...")
        ctx.geodata_res = geo_service.get_geodata_response(ctx.df, original_df=ctx.df, is_twitter=ctx.is_twitter)

        ctx.update_status(80, "Stage 3 completada: Topicos, polarizacion y series temporales modeladas.")
        return ctx

    def _fit_topic_model(self, ctx: PipelineContext, docs):
        from bertopic import BERTopic
        from sentence_transformers import SentenceTransformer
        from cuml.manifold import UMAP as cuUMAP
        from cuml.cluster import HDBSCAN as cuHDBSCAN
        from sklearn.feature_extraction.text import CountVectorizer
        from bertopic.representation import KeyBERTInspired
        import bertopic._bertopic

        def validator_permisivo(X, n_samples):
            X[X < 0] = 0
            return X

        bertopic._bertopic.validate_distance_matrix = validator_permisivo

        # Usamos el Transformer all-MiniLM-L6-v2 para transformar cada opinion en un vector, que representa su significado semantico sin importar las palabras exactas (sintaxis).
        # Si dos opiniones usan palabras distintas pero expresan ideas muy parecidas semanticamente, sus vectores van a quedar muy cerca geometricamente
        # A diferencia del pipeline original que utilizaba el cpu, se hace utilizando los nucleos CUDA de la gpu (PyTorch/CUDA aca y RAPIDS cuML en UMAP/HDBSCAN)
        # Utilizar la gpu nos permite analizar paquetes de 128 opiniones en simultaneo
        ctx.update_status(30, "Stage 3: Generando Embeddings semanticos...")
        embedding_model = SentenceTransformer("all-MiniLM-L6-v2", device="cuda")
        embeddings = embedding_model.encode(docs, batch_size=128, show_progress_bar=True)

        # Reducimos las dimensiones de los vectores que generamos en el paso anterior de 384 a 5, todo sobre GPU
        ctx.update_status(40, "Stage 3: Reduccion dimensional en GPU (cuML UMAP)...")
        gpu_umap = cuUMAP(n_neighbors=15, n_components=5, min_dist=0.0, metric="cosine")

        # Catalogamos como ruido (id -1) los vectores que no tienen al menos 5 vecinos cercanos
        # Y tambien catalogamos como ruido las comunidades aisladas, que no forman una red de al menos 15 
        # (El punto A esta cerca del punto B, el punto B esta cerca del punto C y el punto C esta cerca del punto D, al menos 15 asi)
        ctx.update_status(48, "Stage 3: Clustering en GPU...")
        gpu_hdbscan = cuHDBSCAN(min_cluster_size=15, min_samples=5, prediction_data=True, gen_min_span_tree=True)

        # Una vez que los clusteres de opiniones ya fueron generados, se les da nombre a cada uno
        # Ajustamos min_df segun el tamano del dataset para mantener vocabulario util en datasets chicos y grandes
        ctx.update_status(52, "Stage 3: Generando nombres de los clusters...")
        min_df = compute_adaptive_min_df(len(docs))

        def _create_topic_model(vec_min_df: int):
            vectorizer_model = CountVectorizer(stop_words="english", min_df=vec_min_df, max_features=50000)
            representation_model = KeyBERTInspired()
            return BERTopic(
                language="english",
                calculate_probabilities=False,
                umap_model=gpu_umap,
                hdbscan_model=gpu_hdbscan,
                embedding_model=embedding_model,
                vectorizer_model=vectorizer_model,
                representation_model=representation_model,
                verbose=True,
            )

        # Utilizamos las variables seteadas configuradas para entrenar el modelo BERT que clasifica
        ctx.update_status(56, "Stage 3: Entrenando modelo BERTopic...")
        topic_model = _create_topic_model(min_df)

        # Con el modelo BERT que generamos clasificamos cada opinion en su topico correspondiente
        # Si HDBSCAN descubre menos topicos que min_df, hacemos fallback automatico a min_df=1
        try:
            topics, _ = topic_model.fit_transform(docs, embeddings)
        except ValueError as exc:
            if "max_df" in str(exc) and min_df > 1:
                topic_model = _create_topic_model(1)
                topics, _ = topic_model.fit_transform(docs, embeddings)
            else:
                raise
        ctx.df_unique["Topic"] = topics
        return topic_model, embedding_model, embeddings

    def _expand_topics_to_duplicates(self, ctx: PipelineContext):
        # Añadimos las opiniones duplicadas a los topicos que generamos, utilizando los recursos(GPU) de manera eficiente, no clasificando dos opiniones identicas dos veces
        ctx.update_status(62, "Stage 3: Expandiendo topicos a duplicados...")
        topic_values = np.full(len(ctx.df), -1, dtype=int)
        rep_topics = ctx.df_unique["Topic"].to_dict()
        for rep_idx, dup_indices in ctx.expand_map.items():
            topic_values[dup_indices] = rep_topics[rep_idx]
        ctx.df["Topic"] = topic_values

    def _build_polarized_hierarchy(self, ctx: PipelineContext, topic_model, docs, topic_stance_map) -> pd.DataFrame:
        # Construccion del dendrograma, cada topico como una hoja, y va uniendo sucesivamente en pares a los topicos mas afines
        # Repetimos este paso iterativamente hasta agrupar todos los topicos en un unico arbol binario
        ctx.update_status(68, "Stage 3: Construyendo dendrograma polarizado...")
        hier_topics = topic_model.hierarchical_topics(docs)

        # Calculamos la polarizacion promedio de cada rama en base a cuantas opiniones a favor o en contra contiene, en una escala flotante de 0.0 a 1.0 
        node_colors = []
        for raw_topics in hier_topics["Topics"]:
            topic_list = raw_topics if isinstance(raw_topics, list) else ast.literal_eval(str(raw_topics))
            stances = [s for tid in topic_list for s in topic_stance_map.get(tid, [])]
            node_colors.append(_calc_color(stances))

        hier_topics["Color"] = node_colors
        return hier_topics

    def _extract_leaf_arguments(
        self,
        ctx: PipelineContext,
        topic_model,
        embedding_model,
        embeddings: np.ndarray,
        topic_stance_map,
    ):
        # 5. Extraccion de 3 opiniones representativas y diversas para cada topico hoja
        info = topic_model.get_topic_info()
        valid_topics = info[info["Topic"] != -1]["Topic"].tolist()
        if not valid_topics:
            return []

        docs_list = ctx.df_unique["full_text"].astype(str).tolist()
        topics_list = ctx.df_unique["Topic"].tolist()
        topic_to_positions = {}
        for pos, tid in enumerate(topics_list):
            if tid != -1:
                topic_to_positions.setdefault(int(tid), []).append(pos)

        # Calculamos los embeddings de las palabras clave de todos los topicos en un solo batch
        keyword_texts = []
        for topic_id in valid_topics:
            words = [w for w, _ in (topic_model.get_topic(topic_id) or [])]
            keyword_texts.append(" ".join(words))
        topic_embeddings = embedding_model.encode(keyword_texts, batch_size=128, show_progress_bar=False)

        args_rows = []
        for topic_id, topic_emb in zip(valid_topics, topic_embeddings):
            positions = topic_to_positions.get(int(topic_id), [])
            if positions:
                cand_docs = [docs_list[p] for p in positions]
                cand_embs = embeddings[positions]
                ops = select_diverse_opinions(cand_docs, cand_embs, topic_emb, n_docs=3, max_similarity=0.3)
            else:
                raw_ops = topic_model.get_representative_docs(topic_id) or []
                ops = [op.replace(" Stance_Pro", "").replace(" Stance_Anti", "")[:300] for op in raw_ops[:3]]
                ops += [""] * (3 - len(ops))

            color = _calc_color(topic_stance_map.get(topic_id, []))
            label = "favor" if color > 0.6 else "anti" if color < 0.4 else "neutral"
            args_rows.append({
                "topic": topic_id,
                "op1": ops[0],
                "op2": ops[1],
                "op3": ops[2],
                "argument_gemma": "",
                "color": color,
                "stance": label,
            })
        return args_rows

    def _build_timeline(self, ctx: PipelineContext) -> str:
        ctx.update_status(74, "Stage 3: Calculando dinamica temporal y series de percentiles...")
        ctx.df["__extracted_ts"] = TweetDataset(ctx.df).extract_timestamps(is_twitter=ctx.is_twitter)

        valid_mask = ctx.df["__extracted_ts"].notna() & (ctx.df["Topic"] != -1)
        valid_ts = ctx.df.loc[valid_mask, "__extracted_ts"].astype(float).to_numpy()
        bin_thresholds, timeline_labels, densities = timeline_engine.compute_bins(valid_ts, num_bins=21)

        nodes_data = ctx.hier_topics.set_index("Parent_ID").to_dict(orient="index")
        leaf_topics = {int(t) for t in ctx.df["Topic"].unique() if int(t) != -1}
        default_colors = {int(r["topic"]): float(r["color"]) for r in ctx.args_rows}
        default_colors.update({int(pid): float(data["Color"]) for pid, data in nodes_data.items()})

        # Agrupar timestamps y posturas normalizadas por cada topico hoja
        df_valid = ctx.df.loc[valid_mask]
        norm_stances = _normalize_stances(df_valid[ctx.stance_col]) if ctx.stance_col else None
        leaf_ts, leaf_st = {}, {}
        for topic_id, pos in df_valid.groupby("Topic").indices.items():
            leaf_ts[int(topic_id)] = valid_ts[pos]
            if norm_stances is not None:
                leaf_st[int(topic_id)] = norm_stances[pos]

        # Armar la serie temporal (tamaño y color) para cada rama y cada hoja
        timeline_nodes = {}
        for node_id in list(nodes_data.keys()) + list(leaf_topics):
            leaves = [lid for lid in TreeLayoutService.get_descendant_leaves(nodes_data, node_id, leaf_topics) if lid in leaf_ts]
            node_ts = np.concatenate([leaf_ts[lid] for lid in leaves]) if leaves else np.array([], dtype=float)
            node_st = np.concatenate([leaf_st[lid] for lid in leaves]) if (leaves and norm_stances is not None) else None
            timeline_nodes[str(int(node_id))] = _node_timeline_series(
                node_ts, node_st, bin_thresholds, default_colors.get(int(node_id), 0.5)
            )

        return json.dumps({
            "timelineLabels": timeline_labels,
            "densities": densities,
            "nodes": timeline_nodes,
        })
