import json
import pandas as pd
import numpy as np
from typing import Optional, Tuple, List, Dict, Any

class TweetDataset:
    def __init__(self, df: pd.DataFrame):
        # Obtenemos los datos del CSV proporcionado por el usuario en un pandas DataFrame  
        self.df = df

    def apply_mapping(self, mapping_config: Optional[str]) -> bool:
       #--------------------------------------------------------------------------------------------------------#
       #       Recibe mapping_config que contiene como se llama la columna que contiene cada tipo de dato       #
                           #     Ej. la columna que contiene los IDs se llama colIDs    #
       #--------------------------------------------------------------------------------------------------------#
        if not mapping_config:
            return False
        mapping = json.loads(mapping_config) if isinstance(mapping_config, str) else mapping_config
        t_col = mapping.get('textColumn')
        st_col = mapping.get('stanceColumn')
        lat_col = mapping.get('latitudeColumn')
        lon_col = mapping.get('longitudeColumn')
        pro_vals = set(mapping.get('proValues', []))
        anti_vals = set(mapping.get('antiValues', []))
        is_twitter = bool(mapping.get('isTwitterDataset', False))
        tw_id = mapping.get('tweetIdColumn')
        # Obtenemos cada nombre asociado a cada tipo de la columna por el usuario

        if t_col and t_col in self.df.columns:
            self.df['full_text'] = self.df[t_col]
        if is_twitter and tw_id and tw_id in self.df.columns:
            self.df['tweet_id'] = self.df[tw_id].astype(str).str.split('.').str[0].str.strip()
        if st_col and st_col in self.df.columns:
            cleaned = self.df[st_col].astype(str).str.strip()
            self.df['stance_t'] = np.select(
                [cleaned.isin(pro_vals), cleaned.isin(anti_vals)],
                [2.0, 0.0],
                default=1.0
            )
        if lat_col and lat_col in self.df.columns:
            self.df['latitude'] = pd.to_numeric(self.df[lat_col], errors='coerce')
        if lon_col and lon_col in self.df.columns:
            self.df['longitude'] = pd.to_numeric(self.df[lon_col], errors='coerce')
        # Retorna si el dataset corresponde a Twitter tras normalizar columnas y datos
        return is_twitter

    #--------------------------------------------------------------------------------------------------------#
    #            Servicios de busqueda de nombres comunes para un CSV sin mapping_config asociado            #
    #--------------------------------------------------------------------------------------------------------#
    @property
    def text_col(self) -> Optional[str]:
        for col in ['full_text', 'text', 'document']:
            if col in self.df.columns:
                return col
        return None

    @property
    def stance_col(self) -> Optional[str]:
        for col in ['stance_t', 'stance', 'stance_climate_change']:
            if col in self.df.columns:
                return col
        return None

    @property
    def topic_col(self) -> Optional[str]:
        for col in ['Topic', 'topic']:
            if col in self.df.columns:
                return col
        return None

    @property
    def tweet_id_col(self) -> Optional[str]:
        id_cols = {'id', 'tweet_id', 'tweetid', 'status_id', 'statusid'}
        return next((c for c in self.df.columns if c.lower() in id_cols), None)

    @property
    def geo_cols(self) -> Tuple[Optional[str], Optional[str]]:
        lat_col = next((c for c in self.df.columns if c.lower() in ['latitud', 'latitude', 'lat']), None)
        lon_col = next((c for c in self.df.columns if c.lower() in ['longitud', 'longitude', 'lon', 'lng']), None)
        return lat_col, lon_col

    @property
    def has_geo(self) -> bool:
        lat, lon = self.geo_cols
        return lat is not None and lon is not None

    # Genera un DataFrame con los clusteres validos de opiniones geograficas
    def get_valid_geo_df(self) -> pd.DataFrame:
        lat_col, lon_col = self.geo_cols
        if not lat_col or not lon_col:
            return pd.DataFrame()

        df_geo = self.df.dropna(subset=[lat_col, lon_col]).copy()
        df_geo[lat_col] = pd.to_numeric(df_geo[lat_col], errors='coerce')
        df_geo[lon_col] = pd.to_numeric(df_geo[lon_col], errors='coerce')
        df_geo = df_geo.dropna(subset=[lat_col, lon_col])

        # Eliminamos valores sin sentido
        df_geo = df_geo[(df_geo[lat_col] >= -90) & (df_geo[lat_col] <= 90)]
        df_geo = df_geo[(df_geo[lon_col] >= -180) & (df_geo[lon_col] <= 180)]

        # Excluir punto por defecto de los tweets sin localizacion
        df_geo = df_geo[~((df_geo[lat_col].round(4) == 34.2204) & (df_geo[lon_col].round(4) == 70.3800))]

        # Redondeamos 1 decimal para agrupar las opiniones en un radio de aprox. 11km
        df_geo['lat_round'] = df_geo[lat_col].round(1)
        df_geo['lng_round'] = df_geo[lon_col].round(1)
        return df_geo

    def extract_timestamps(self, is_twitter: bool = False) -> np.ndarray:
        # Obtenemos la fecha de cada tweet a partir de su id gracias al algoritmo Snowflake de Twitter

        id_col = self.tweet_id_col
        date_col = next((c for c in self.df.columns if c.lower() in {"date", "created_at", "timestamp", "time"}), None)


        if is_twitter and id_col:
            # Usamos el algoritmo Snowflake para obtener la fecha de cada tweet y ademas si algun ID esta corrupto cargamos al arreglo un None
            timestamps = []
            for val in self.df[id_col]:
                val_s = str(val).split('.')[0].strip()
                timestamps.append((int(val_s) >> 22) + 1288834974657 if val_s.isdigit() else None)
            return np.array(timestamps, dtype=object)
        elif date_col:
            # Si no hay una columna de IDs de Twitter, buscamos una columna de fecha y la pasamos a timestamp en ms
            df_dates = pd.to_datetime(self.df[date_col], errors='coerce')
            return np.array([int(t.timestamp() * 1000) if pd.notna(t) else None for t in df_dates], dtype=object)

        # Si no hay IDs ni fechas validas, usamos el orden de las filas como indice
        return np.arange(len(self.df), dtype=object)
