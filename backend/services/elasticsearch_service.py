import pandas as pd
from typing import Optional, Dict, Any, List
from elasticsearch import Elasticsearch
from elasticsearch.helpers import bulk as es_bulk
from config import settings
from models.dataset_wrapper import TweetDataset


INDEX_MAPPINGS = {
    "mappings": {
        "properties": {
            "text":     {"type": "text", "analyzer": "standard"},
            "topic_id": {"type": "integer"},
            "lat":      {"type": "float"},
            "lon":      {"type": "float"},
            "stance":   {"type": "float"},
        }
    }
}


def _numeric_col(df: pd.DataFrame, col: Optional[str]) -> List[Optional[float]]:
    if not col:
        return [None] * len(df)
    return [float(v) if pd.notna(v) else None for v in pd.to_numeric(df[col], errors="coerce")]


class ElasticsearchService:
    def __init__(self, host: Optional[str] = None):
        self.host = host or settings.ES_HOST
        self.client: Optional[Elasticsearch] = None
        self.is_available = False
        self._initialize()

    # Verifica que la libreria funcione bien
    def _initialize(self):
        if not settings.ES_ENABLED:
            print(" Elasticsearch deshabilitado o libreria no instalada.")
            return

        try:
            self.client = Elasticsearch(
                self.host,
                verify_certs=False,
                ssl_show_warn=False,
                basic_auth=None,
                headers={"Accept": "application/vnd.elasticsearch+json; compatible-with=8"},
            )
            if self.client.ping():
                self.is_available = True
                print(f" Elasticsearch conectado en {self.host}")
            else:
                info = self.client.info()
                self.is_available = True
                print(f" Conexion establecida con Elasticsearch: {info.get('cluster_name', 'cluster')}")
        except Exception as e:
            print(f" Error conectando con Elasticsearch ({self.host}): {e}")
            self.is_available = False

    # Genera nombres deterministas para los distintos arboles para guardar su indexado
    def get_index_name(self, user_id: str, filename: str) -> str:
        return f"stancetrees_{user_id}_{filename}".lower().replace(".zip", "").replace(" ", "_")

    def _create_index(self, index_name: str):
        if self.client.indices.exists(index=index_name):
            self.client.indices.delete(index=index_name)
        self.client.indices.create(index=index_name, body=INDEX_MAPPINGS)

    def _reindex(self, src_index: str, dst_index: str) -> bool:
        if not self.is_available or not self.client or not self.client.indices.exists(index=src_index):
            return False
        self._create_index(dst_index)
        self.client.reindex(body={"source": {"index": src_index}, "dest": {"index": dst_index}}, refresh=True)
        return True

    def copy_index(self, src_user_id: str, dst_user_id: str, filename: str):
        self._reindex(
            self.get_index_name(src_user_id, filename),
            self.get_index_name(dst_user_id, filename),
        )

    def rename_index(self, user_id: str, old_filename: str, new_filename: str):
        old_index = self.get_index_name(user_id, old_filename)
        new_index = self.get_index_name(user_id, new_filename)
        if self._reindex(old_index, new_index):
            self.client.indices.delete(index=old_index)

    def delete_index(self, user_id: str, filename: str):
        if not self.is_available or not self.client:
            return
        index_name = self.get_index_name(user_id, filename)
        if self.client.indices.exists(index=index_name):
            self.client.indices.delete(index=index_name)

    # Entra user_id, nombre del arbol y el arreglo que contiene todos los tweets normalizados y los indexa    
    def index_tweets(self, user_id: str, filename: str, df: pd.DataFrame, include_all: bool = False):
        if not self.is_available or not self.client:
            return

        index_name = self.get_index_name(user_id, filename)
        try:
            self._create_index(index_name)

            dataset = TweetDataset(df)
            if not dataset.text_col:
                print(" ES indexing aborted: no text column found")
                return

            col_lat, col_lon = dataset.geo_cols
            topics = (
                pd.to_numeric(df["Topic"], errors="coerce").fillna(-1).astype(int).tolist()
                if "Topic" in df.columns else [-1] * len(df)
            )
            texts = df[dataset.text_col].fillna("").astype(str).tolist()
            lats = _numeric_col(df, col_lat)
            lons = _numeric_col(df, col_lon)
            stances = _numeric_col(df, dataset.stance_col)

            actions = [
                {
                    "_index": index_name,
                    "_source": {"text": text, "topic_id": topic_id, "lat": lat, "lon": lon, "stance": stance},
                }
                for text, topic_id, lat, lon, stance in zip(texts, topics, lats, lons, stances)
                if include_all or topic_id != -1
            ]

            if actions:
                es_bulk(self.client, actions, chunk_size=500)
                print(f" ES: {len(actions)} tweets indexados en '{index_name}' (include_all={include_all})")
        except Exception as e:
            print(f" ES indexing failed (non-fatal): {e}")
            raise

    # Buscar texto en las opiniones, retorna los topicos que matchearon
    def search_topic_ids(self, user_id: str, filename: str, query: str) -> Dict[str, Any]:
        if not self.is_available or not self.client:
            print(" [ERROR] es no funciona: Elasticsearch no esta disponible.")
            raise RuntimeError("es no funciona: Elasticsearch no esta disponible.")

        index_name = self.get_index_name(user_id, filename)
        if not self.client.indices.exists(index=index_name):
            print(f" [ERROR] es no funciona: Indice '{index_name}' no encontrado.")
            raise FileNotFoundError(f"Indice '{index_name}' no encontrado.")

        try:
            result = self.client.search(index=index_name, body={
                "query": {"match": {"text": query}},
                "size": 0,
                "aggs": {"by_topic": {"terms": {"field": "topic_id", "size": 10000}}},
            })
        except Exception as e:
            print(f" [ERROR] es no funciona: {e}")
            raise RuntimeError(f"es no funciona: {e}")

        matching_topics = [b["key"] for b in result["aggregations"]["by_topic"]["buckets"]]
        return {
            "query": query,
            "total_hits": result["hits"]["total"]["value"],
            "matching_topic_ids": matching_topics,
        }


es_service = ElasticsearchService()
