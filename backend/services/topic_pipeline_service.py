from typing import Optional, Dict, Any
from pipeline.orchestrator import PipelineOrchestrator, JOBS

class TopicPipelineService:
# Clase para abstraer la comunicacion entre las calls a la API y la ejecucion del pipeline de procesamiento

    def __init__(self):
        self.orchestrator = PipelineOrchestrator()

    def get_job_status(self, task_id: str) -> Dict[str, Any]:
        return self.orchestrator.get_job_status(task_id)

    def process_dataset(
        self,
        task_id: str,
        file_path: str,
        user_id: str,
        stage: str = "2",
        mapping_config: Optional[str] = None,
        title: Optional[str] = None
    ):
        return self.orchestrator.run(
            task_id=task_id,
            file_path=file_path,
            user_id=user_id,
            stage=stage,
            mapping_config=mapping_config,
            title=title
        )

topic_pipeline_service = TopicPipelineService()
