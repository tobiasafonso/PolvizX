import os
import numpy as np
import pandas as pd
from typing import Dict, Any, List, Optional

from config import settings
from models.archive import StanceTreeArchive
from models.dataset_wrapper import TweetDataset
from services.timeline_engine import timeline_engine
from services.elasticsearch_service import es_service


def _empty_geo_response(total_tweets: int) -> Dict[str, Any]:
    return {
        "count": 0,
        "points": [],
        "timelineLabels": [],
        "densities": [],
        "stats": {"total_tweets": total_tweets, "geo_tweets": 0, "pro_count": 0, "anti_count": 0},
    }


def _cluster_timeline(
    group: pd.DataFrame,
    stance_col: Optional[str],
    bin_thresholds: List[float],
) -> Dict[str, List]:
    # Calcula la evolucion temporal acumulada del cluster geografico (tamaño y postura por corte)
    group_sorted = group.sort_values(by="__extracted_ts")
    ts_arr = group_sorted["__extracted_ts"].to_numpy()
    stance_arr = group_sorted[stance_col].to_numpy() if stance_col else None
    total = len(group)

    if stance_arr is not None:
        valid_mask = ~np.isnan(stance_arr)
        cumsum_pro = np.cumsum(stance_arr == 2.0)
        cumsum_anti = np.cumsum(stance_arr == 0.0)
        cumsum_valid = np.cumsum(valid_mask)
        cumsum_stance = np.cumsum(np.where(valid_mask, stance_arr, 0.0))

    sizes, colors, counts, pro_counts, anti_counts = [], [], [], [], []
    if bin_thresholds:
        for idx in np.searchsorted(ts_arr, bin_thresholds, side="right"):
            idx = int(idx)
            sizes.append(float(idx / total) if idx > 0 else 0.0)

            pro_acc, anti_acc, stance_acc = 0, 0, 1.0
            if idx > 0 and stance_arr is not None and cumsum_valid[idx - 1] > 0:
                pro_acc = int(cumsum_pro[idx - 1])
                anti_acc = int(cumsum_anti[idx - 1])
                stance_acc = float(cumsum_stance[idx - 1] / cumsum_valid[idx - 1])

            colors.append(stance_acc)
            counts.append(idx)
            pro_counts.append(pro_acc)
            anti_counts.append(anti_acc)

    return {
        "sizesOverTime": sizes,
        "colorsOverTime": colors,
        "countsOverTime": counts,
        "proCountsOverTime": pro_counts,
        "antiCountsOverTime": anti_counts,
    }


class GeoDataService:
    #--------------------------------------------------------------------------#
    #                            Geo Service                                   #
    #----Responsabilidad:------------------------------------------------------#
    #    - A partir de opiniones con coordenadas generar clusteres geograficos #
    #--------------------------------------------------------------------------#

    def __init__(self, templates_dir: Optional[str] = None):
        self.templates_dir = templates_dir or settings.TEMPLATES_DIR

    # Utilizando la clase StanceTreeArchive, se leen los datos de el zip ya procesado, y se con la funcion get_dataset_df, se genera un arreglo que contiene las opiniones y las columnas de lat y long
    # Nos deben indicar la ruta del arbol a extraer la informacion
    def load_geodata_from_zip(self, zip_path: str) -> Optional[pd.DataFrame]:
        with StanceTreeArchive(zip_path) as archive:
            return archive.get_dataset_df()

    def _build_cluster_point(
        self,
        lat: float,
        lng: float,
        group: pd.DataFrame,
        cols: Dict[str, Optional[str]],
        bin_thresholds: List[float],
    ) -> Dict[str, Any]:
        stance_col = cols["stance"]
        topic_col = cols["topic"]
        text_col = cols["text"]
        id_col = cols["tweet_id"]
        ubication_col = cols["ubication"]

        # cuantas opiniones hay a favor y en contra dentro del grupo
        pro_count = int((group[stance_col] == 2.0).sum()) if stance_col else 0
        anti_count = int((group[stance_col] == 0.0).sum()) if stance_col else 0

        # Busca los tres topicos predominantes en cada grupo
        top_topics = (
            {int(k): int(v) for k, v in group[topic_col].value_counts().head(3).items()}
            if topic_col else {}
        )

        # Agarra las primeras 5 opiniones para mostrar cuando se clickea el punto
        texts = []
        if text_col:
            sample = group.head(5)
            sample_ids = sample[id_col].tolist() if id_col else [None] * len(sample)
            texts = [
                {"text": txt, "id": str(raw_id).split(".")[0].strip() if pd.notna(raw_id) else ""}
                for txt, raw_id in zip(sample[text_col].astype(str).tolist(), sample_ids)
            ]

        # Busca el nombre de la ciudad para mostrar del grupo
        places = group[ubication_col].dropna() if ubication_col else pd.Series(dtype=object)
        place = str(places.value_counts().index[0]) if not places.empty else ""

        # Postura promedio del grupo
        stances = group[stance_col].dropna() if stance_col else pd.Series(dtype=float)
        avg_stance = float(stances.mean()) if not stances.empty else 1.0

        return {
            "lat": float(lat),
            "lng": float(lng),
            "count": len(group),
            "pro": pro_count,
            "anti": anti_count,
            "avg_stance": avg_stance,
            "place": place,
            "topics": top_topics,
            "texts": texts,
            **_cluster_timeline(group, stance_col, bin_thresholds),
        }

    # Nos pasan el arreglo que obtuvimos en la funcion anterior, y retorna un JSON con: la cantidad de puntos, puntos, y variables tipo pro_count y anti_count
    def get_geodata_response(
        self,
        df: pd.DataFrame,
        zip_path: Optional[str] = None,
        original_df: Optional[pd.DataFrame] = None,
        is_twitter: bool = False,
    ) -> Dict[str, Any]:
        total_tweets = len(original_df) if original_df is not None else len(df)

        # verificamos si son opiniones con lat y long
        df_geo = TweetDataset(df).get_valid_geo_df()
        if df_geo.empty:
            return _empty_geo_response(total_tweets)

        # Buscamos los nombres de las columnas de forma dinamica
        geo_dataset = TweetDataset(df_geo)
        cols = {
            "stance": geo_dataset.stance_col,
            "topic": geo_dataset.topic_col,
            "text": geo_dataset.text_col,
            "tweet_id": geo_dataset.tweet_id_col,
            "ubication": "ubication" if "ubication" in df_geo.columns else None,
        }

        pro_count = int((df_geo[cols["stance"]] == 2.0).sum()) if cols["stance"] else 0  # Valores a favor 
        anti_count = int((df_geo[cols["stance"]] == 0.0).sum()) if cols["stance"] else 0 # Valores en contra

        # Metadatos desde el ZIP si existe
        if zip_path:
            with StanceTreeArchive(zip_path) as archive:
                is_twitter = archive.get_metadata().get("is_twitter", is_twitter)

        # Extraccion y calculo temporal con TimelineEngine
        timestamps = geo_dataset.extract_timestamps(is_twitter=is_twitter)
        df_geo["__extracted_ts"] = timestamps
        valid_ts = np.array([t for t in timestamps if t is not None])
        bin_thresholds, timeline_labels, densities = timeline_engine.compute_bins(
            valid_ts, num_bins=21, is_formatted_date=True
        )

        # Crea los grupos, con la funcion groupby, que arma grupos de opiniones por 11km a la redonda cada grupo
        # Agregamos a points cada punto
        points = [
            self._build_cluster_point(lat, lng, group, cols, bin_thresholds)
            for (lat, lng), group in df_geo.groupby(["lat_round", "lng_round"])
        ]

        return {
            "count": len(points),
            "points": points,
            "timelineLabels": timeline_labels,
            "densities": densities,
            "stats": {
                "total_tweets": total_tweets,
                "geo_tweets": len(df_geo),
                "pro_count": pro_count,
                "anti_count": anti_count,
            },
        }

    # Le pasamos ruta del zip que estamos buscando, el arreglo con las opiniones, la palabra a buscar. 
    def get_geodata_search_response(
        self,
        user_id: str,
        filename: str,
        df: pd.DataFrame,
        query: str,
        zip_path: Optional[str] = None,
    ) -> Dict[str, Any]:
        col_text = TweetDataset(df).text_col
        if not col_text:
            return _empty_geo_response(len(df))

        if not es_service.is_available or not es_service.client:
            print(" [ERROR] es no funciona: Elasticsearch no esta disponible.")
            raise RuntimeError("es no funciona: Elasticsearch no esta disponible.")

        # Comprueba que el dataset este indexado
        index_name = es_service.get_index_name(user_id, filename)
        if not es_service.client.indices.exists(index=index_name):
            print(f" [ERROR] es no funciona: Indice '{index_name}' no encontrado.")
            raise RuntimeError(f"es no funciona: Indice '{index_name}' no encontrado.")

        # Busca en Elasticsearch usando la clase
        try:
            res = es_service.client.search(index=index_name, body={
                "query": {"match": {"text": query}},
                "size": 10000,
            })
            matching_texts = [h["_source"]["text"] for h in res["hits"]["hits"]]
            df_filtered = df[df[col_text].astype(str).isin(matching_texts)]
        except Exception as e:
            print(f" [ERROR] es no funciona: Error durante la consulta: {e}")
            raise RuntimeError(f"es no funciona: {e}")

        return self.get_geodata_response(df_filtered, zip_path=zip_path, original_df=df)

    # Entra el usuario y el nombre del arbol, y retornamos el HTML del globo 3D con esos parametros inyectados
    def render_globe_html(self, user_id: str, filename: str, is_public: bool) -> str:
        template_path = os.path.join(self.templates_dir, "globe.html")
        with open(template_path, "r", encoding="utf-8") as f:
            html = f.read()

        is_public_js = "true" if is_public else "false"
        return (
            html.replace("##USER_ID##", user_id)
                .replace("##FILENAME##", filename)
                .replace("##IS_PUBLIC_JS##", is_public_js)
        )


geo_service = GeoDataService()
