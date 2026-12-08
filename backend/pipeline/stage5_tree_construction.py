import os
import json
import zipfile
import pandas as pd

from services.elasticsearch_service import es_service
from services.llm_service import LLMService
from repositories.tree_repository import tree_repository
from pipeline.context import PipelineContext
from pipeline.stage4_argument_synthesis import parse_synthesized_argument

class Stage5TreeConstruction:
    #-----------------------------------------------------------------------------------------------------------------#
    #                                        Etapa 5: Stance tree construction                                        #
    #----Responsabilidad:---------------------------------------------------------------------------------------------#
    #   - Sintesis global de argumentos para los nodos internos (ramas) con LLM                                       #
    #   - Generacion y empaquetado del archivo ZIP canonico StanceTree_{id}.zip:                                      #
    #     1. hierarchical_topics.csv (estructura de dendrograma y valencia de polarizacion)                           #
    #     2. arguments.csv (topicos hoja con opiniones representativas y argumentos LLM)                              #
    #     3. metadata.json (metadatos del dataset, titulo y plataforma)                                               #
    #     4. timeline.json                                                                                            #
    #     5. geodata.json (distribucion y coordenadas geograficas)                                                    #
    #     6. dataset_processed.csv (opiniones etiquetadas y texto limpio)                                             #
    #   - Indexacion final en Elasticsearch                                                                           #
    #-----------------------------------------------------------------------------------------------------------------#

    def __init__(self):
        self.llm = LLMService()

    def _synthesize_branch_arguments(self, ctx: PipelineContext):
        node_args = {int(r['topic']): (r.get('argument_gemma') or r.get('op1') or "") for r in ctx.args_rows}
        hier_sorted = ctx.hier_topics.sort_values(by="Distance", ascending=True)
        parent_args = {}

        for pid, left_id, right_id in zip(
            hier_sorted['Parent_ID'], hier_sorted['Child_Left_ID'], hier_sorted['Child_Right_ID']
        ):
            left_txt = node_args.get(int(left_id), "") if pd.notna(left_id) else ""
            right_txt = node_args.get(int(right_id), "") if pd.notna(right_id) else ""
            instruction = (
                "Synthesize a single global argument (1-2 concise sentences) in passive voice combining "
                "these two sub-arguments without adding new information. "
                'Return ONLY JSON: {"global_argument": "..."}\n'
                f"1: {left_txt}\n2: {right_txt}\nOutput:"
            )
            raw_arg = self.llm.call(instruction, max_tokens=220, temperature=0.1)
            arg = parse_synthesized_argument(raw_arg)
            parent_args[int(pid)] = arg
            node_args[int(pid)] = arg

        ctx.hier_topics['argument_gemma'] = ctx.hier_topics['Parent_ID'].astype(int).map(parent_args)

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        if self.llm.is_available() and not ctx.hier_topics.empty:
            ctx.update_status(90, "Stage 5: Sintetizando argumentos globales para ramas del arbol...")
            self._synthesize_branch_arguments(ctx)

        ctx.update_status(92, "Stage 5: Ensamblando y empaquetando arbol de posturas...")

        user_dir = tree_repository.get_user_dir(ctx.user_id)
        final_name = f"StanceTree_{ctx.task_id[:8]}.zip"
        final_path = os.path.join(user_dir, final_name)
        ctx.final_name = final_name
        ctx.final_path = final_path

        # 1. Empaquetado ZIP de los 6 artefactos canonicos
        with zipfile.ZipFile(final_path, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("hierarchical_topics.csv", ctx.hier_topics.to_csv(index=False))
            z.writestr("arguments.csv", pd.DataFrame(ctx.args_rows).to_csv(index=False))
            z.writestr("metadata.json", json.dumps({"is_twitter": ctx.is_twitter, "title": ctx.title or ""}))
            z.writestr("timeline.json", ctx.timeline_json_str)
            z.writestr("geodata.json", json.dumps(ctx.geodata_res))
            if ctx.df is not None:
                z.writestr("dataset_processed.csv", ctx.df.to_csv(index=False))

        # 2. Indexacion final completa en Elasticsearch
        if es_service.is_available and ctx.df is not None:
            ctx.update_status(96, "Stage 5: Indexando opiniones clasificadas en Elasticsearch...")
            es_service.index_tweets(ctx.user_id, final_name, ctx.df)

        ctx.update_status(100, "Stage 5 completada: Arbol de posturas construido exitosamente!")
        return ctx
