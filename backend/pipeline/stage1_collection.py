import pandas as pd

from models.dataset_wrapper import TweetDataset
from services.deduplication_service import MinHashDeduplicator
from pipeline.context import PipelineContext

class Stage1OpinionCollection:
    #----------------------------------------------------------------------------#
    #    Etapa 1: Topic-guided opinion collection from social media              #
    #----Responsabilidad:--------------------------------------------------------#
    #    - Carga y validacion del archivo CSV de opiniones.                      #
    #    - Mapeo de columnas con TweetDataset.                                   #
    #    - Deduplicacion lexica de opiniones mediante MinHash LSH.               #
    #----------------------------------------------------------------------------#

    # Umbral de similitud Jaccard 0.8 
    def __init__(self, deduplication_threshold: float = 0.8, num_perm: int = 128):
        self.deduplicator = MinHashDeduplicator(threshold=deduplication_threshold, num_perm=num_perm)

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        ctx.update_status(2, "Stage 1: Cargando dataset de opiniones (CSV)...")
        df = pd.read_csv(ctx.file_path)

        dataset = TweetDataset(df)
        ctx.is_twitter = dataset.apply_mapping(ctx.mapping_config)
        col_text = dataset.text_col
        if not col_text:
            raise ValueError("Falta columna de texto valida (con nombre 'text', 'full_text', 'document' o nombre custom desde mapping_config)")

        df['full_text'] = df[col_text].astype(str).fillna("")
        df = df[df['full_text'].str.len() > 10].reset_index(drop=True)
        if len(df) < 20:
            raise ValueError("El dataset contiene muy pocas opiniones validas (<20).")

        # Deduplicacion con MinHash LSH
        ctx.update_status(10, "Stage 1: Deduplicando opiniones con MinHash LSH...")
        df_unique, expand_map, _ = self.deduplicator.deduplicate(df, text_col='full_text')

        if len(df_unique) < 20:
            raise ValueError("Dataset deduplicado insuficiente (<20 opiniones unicas).")

        ctx.df = df
        ctx.df_unique = df_unique
        ctx.expand_map = expand_map
        ctx.update_status(15, f"Stage 1 completada: {len(df_unique)} opiniones unicas identificadas.")
        return ctx
