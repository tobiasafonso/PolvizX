import zipfile
import json
import pandas as pd
from typing import Optional, Dict, Any

class StanceTreeArchive:
    #--------------------------------------------------------------------------------------------------------#
    #                Funciones necesarias para leer los datos cargados en un StanceTree{ID}.zip              #
    #--------------------------------------------------------------------------------------------------------#

    # Funciones necesarias para leer los archivos dentro del .zip
    def __init__(self, zip_path: str):
        self.zip_path = zip_path
        self._zip_ref: Optional[zipfile.ZipFile] = None

    def __enter__(self):
        self._zip_ref = zipfile.ZipFile(self.zip_path, 'r')
        return self

    def __exit__(self, exc_type, exc_val, exc_tb):
        self._zip_ref.close()
        self._zip_ref = None

    def _find_file(self, pattern: str) -> Optional[str]:
        for n in self._zip_ref.namelist():
            if pattern in n and not n.startswith("__"):
                return n
        return None

    # Transformamos los .csv en Pandas DataFrame
    def get_hierarchy_df(self) -> pd.DataFrame:
        filename = self._find_file("hierarchical_topics.csv")
        if not filename:
            raise FileNotFoundError("hierarchical_topics.csv no encontrado en el ZIP.")
        with self._zip_ref.open(filename) as f:
            return pd.read_csv(f)

    def get_arguments_df(self) -> pd.DataFrame:
        filename = self._find_file("arguments.csv")
        if not filename:
            raise FileNotFoundError("arguments.csv no encontrado en el ZIP.")
        with self._zip_ref.open(filename) as f:
            return pd.read_csv(f)

    def get_dataset_df(self) -> Optional[pd.DataFrame]:
        filename = self._find_file("dataset_processed.csv")
        if not filename:
            return None
        with self._zip_ref.open(filename) as f:
            header_df = pd.read_csv(f, nrows=0)
        id_cols = {'id', 'tweet_id', 'tweetid', 'status_id', 'statusid'}
        dtypes = {col: str for col in header_df.columns if col.lower() in id_cols}
        with self._zip_ref.open(filename) as f:
            return pd.read_csv(f, dtype=dtypes)

    #  Transformamos los .json que contienen info adicional de las extensiones y los parseamos a diccionarios 
    def get_metadata(self) -> Dict[str, Any]:
        filename = self._find_file("metadata.json")
        if not filename:
            return {}
        with self._zip_ref.open(filename) as f:
            return json.loads(f.read().decode('utf-8'))

    def get_timeline(self) -> Dict[str, Any]:
        filename = self._find_file("timeline.json")
        if not filename:
            raise FileNotFoundError("timeline.json no encontrado en el ZIP.")
        with self._zip_ref.open(filename) as f:
            return json.loads(f.read().decode('utf-8'))

    def get_geodata(self) -> Optional[Dict[str, Any]]:
        filename = self._find_file("geodata.json")
        if not filename:
            return None
        with self._zip_ref.open(filename) as f:
            return json.loads(f.read().decode('utf-8'))
