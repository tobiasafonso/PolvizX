import json
from typing import Optional, Tuple
import numpy as np

from models.dataset_wrapper import TweetDataset
from pipeline.context import PipelineContext
from services.stance_detection_service import StanceDetectionService


class Stage2StanceDetection:
    #-----------------------------------------------------------------------------------------------------------#
    #                                           Etapa 2: Stance detection                                       #
    #----Responsabilidad:---------------------------------------------------------------------------------------#
    #    - Usar la columna de postura del CSV o detectarla automaticamente (LLM Teacher + SetFit Student)       #
    #      cuando el usuario indica un tema de debate (stanceTarget)                                            #
    #    - Inyectar polaridad semantica ('Stance_Pro' / 'Stance_Anti') en el texto de las opiniones unicas      #
    #-----------------------------------------------------------------------------------------------------------#

    def __init__(self, stance_detector: Optional[StanceDetectionService] = None):
        self.stance_detector = stance_detector or StanceDetectionService()

    def _parse_stance_options(self, mapping_config) -> Tuple[Optional[str], str]:
        if not mapping_config:
            return None, ""
        mapping = json.loads(mapping_config) if isinstance(mapping_config, str) else mapping_config
        explicit_col = mapping.get("stanceColumn")
        target = (mapping.get("stanceTarget") or "").strip()
        return explicit_col, target

    def _expand_stances_to_duplicates(self, ctx: PipelineContext):
        # Propaga la postura predicha de cada opinion unica hacia todos sus duplicados MinHash
        stance_values = np.full(len(ctx.df), 1.0, dtype=float)
        rep_stances = ctx.df_unique["stance_t"].to_dict()
        for rep_idx, dup_indices in ctx.expand_map.items():
            stance_values[dup_indices] = rep_stances[rep_idx]
        ctx.df["stance_t"] = stance_values

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        ctx.update_status(16, "Stage 2: Verificando etiquetas de postura y polaridad...")

        explicit_col, stance_target = self._parse_stance_options(ctx.mapping_config)

        if explicit_col:
            stance_col = TweetDataset(ctx.df).stance_col
        elif stance_target:
            # Deteccion automatica (Teacher LLM + Student SetFit) sobre las opiniones unicas
            unique_texts = ctx.df_unique["full_text"].astype(str).tolist()
            predicted = self.stance_detector.predict_stances(
                unique_texts,
                target=stance_target,
                status_cb=ctx.update_status,
            )
            ctx.df_unique["stance_t"] = predicted
            self._expand_stances_to_duplicates(ctx)
            stance_col = "stance_t"
        else:
            stance_col = TweetDataset(ctx.df).stance_col

        ctx.stance_col = stance_col

        if stance_col:
            ctx.has_stance = True
            ctx.update_status(24, "Stage 2: Inyectando polaridad semantica en las opiniones...")

            # Inyeccion semantica de tokens de postura en el espacio de texto
            # 2.0 = Pro / a favor, 0.0 = Anti / en contra
            ctx.df_unique.loc[ctx.df_unique[stance_col] == 2.0, "full_text"] = (
                ctx.df_unique["full_text"].astype(str) + " Stance_Pro"
            )
            ctx.df_unique.loc[ctx.df_unique[stance_col] == 0.0, "full_text"] = (
                ctx.df_unique["full_text"].astype(str) + " Stance_Anti"
            )
            ctx.update_status(25, "Stage 2 completada: Posturas detectadas e inyectadas semanticamente.")
        else:
            ctx.has_stance = False
            ctx.update_status(25, "Stage 2 completada: Sin columna de postura ni tema de debate (modo neutro).")

        return ctx
