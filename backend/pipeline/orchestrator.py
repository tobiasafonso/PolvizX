import os
import json
import threading
import traceback
from typing import Optional, Dict, Any

from models.archive import StanceTreeArchive
from pipeline.context import PipelineContext
from pipeline.stage1_collection import Stage1OpinionCollection
from pipeline.stage2_stance_detection import Stage2StanceDetection
from pipeline.stage3_topic_modeling import Stage3TopicModeling
from pipeline.stage4_argument_synthesis import Stage4ArgumentSynthesis
from pipeline.stage5_tree_construction import Stage5TreeConstruction

# Diccionario global de seguimiento de tareas en background
JOBS: Dict[str, Dict[str, Any]] = {}


class PipelineOrchestrator:
    #----------------------------------------------------------#
    #/ Clase que ejecuta cada una de las etapas del pipeline  /#
    #----------------------------------------------------------#
    #       Etapa 1: Topic-guided opinion collection from social media      #
    #       Etapa 2: Stance detection                                       #
    #       Etapa 3: Topic modeling and polarization analysis               #
    #       Etapa 4: LLM-based argument synthesis                           #
    #       Etapa 5: Stance tree construction                               #
    #-----------------------------------------------------------------------#

    def __init__(self):
        self._gpu_lock = threading.Lock()
        self.stage1 = Stage1OpinionCollection()
        self.stage2 = Stage2StanceDetection()
        self.stage3 = Stage3TopicModeling()
        self.stage4 = Stage4ArgumentSynthesis()
        self.stage5 = Stage5TreeConstruction()

    def get_job_status(self, task_id: str) -> Dict[str, Any]:
        return JOBS.get(task_id, {"status": "not_found"})

    def run(
        self,
        task_id: str,
        file_path: str,
        user_id: str,
        stage: str = "2",
        mapping_config: Optional[str] = None,
        title: Optional[str] = None
    ):
        def update_status(progress: int, message: str):
            if task_id in JOBS:
                JOBS[task_id].update({
                    "status": "processing",
                    "progress": progress,
                    "message": message
                })
            print(f"[{task_id}] [Pipeline] {progress}% - {message}")

        try:
            with self._gpu_lock:
                ctx = PipelineContext(
                    task_id=task_id,
                    user_id=user_id,
                    file_path=file_path,
                    title=title,
                    mapping_config=mapping_config,
                    status_callback=update_status
                )

                if stage in ("1", "2"):
                    # Si se crea un arbol desde cero (con o sin deteccion automatica de postura) se ejecutan las 5 etapas

                    # Ejecución secuencial de las 5 etapas
                    ctx = self.stage1.execute(ctx)
                    ctx = self.stage2.execute(ctx)
                    ctx = self.stage3.execute(ctx)
                    ctx = self.stage4.execute(ctx)
                    ctx = self.stage5.execute(ctx)

                elif stage == "3":
                    # Modo de sintesis LLM sobre un archivo ZIP existente, regenera las sintesis de los LLMs
                    update_status(10, "Sintetizando argumentos con LLM sobre archivo existente")

                    with StanceTreeArchive(file_path) as archive:
                        meta = archive.get_metadata()
                        ctx.args_rows = archive.get_arguments_df().to_dict(orient="records")
                        ctx.hier_topics = archive.get_hierarchy_df()
                        ctx.is_twitter = meta.get("is_twitter", False)
                        ctx.title = title or meta.get("title", "")
                        ctx.timeline_json_str = json.dumps(archive.get_timeline())
                        ctx.geodata_res = archive.get_geodata() or {}
                        ctx.df = archive.get_dataset_df()

                    # Ejecutamos Stage 4 (sintesis LLM) y Stage 5 (empaquetado ZIP e indexacion en ES)
                    ctx = self.stage4.execute(ctx)
                    ctx = self.stage5.execute(ctx)

                JOBS[task_id].update({
                    "status": "completed",
                    "progress": 100,
                    "message": "Arbol de posturas generado exitosamente!",
                    "result_path": ctx.final_path
                })

        except Exception as err:
            traceback.print_exc()
            JOBS[task_id].update({
                "status": "failed",
                "progress": 0,
                "error": str(err),
                "message": f"Error: {str(err)}"
            })
        finally:
            if os.path.exists(file_path):
                os.remove(file_path)
