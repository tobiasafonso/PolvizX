"""
Paquete pipeline: Implementación modular de las 5 etapas del pipeline de investigación Stance Trees.
1. Stage 1: Topic-guided opinion collection from social media (stage1_collection.py)
2. Stage 2: Stance detection (stage2_stance_detection.py)
3. Stage 3: Topic modeling and polarization analysis (stage3_topic_modeling.py)
4. Stage 4: LLM-based argument synthesis (stage4_argument_synthesis.py)
5. Stage 5: Stance tree construction (stage5_tree_construction.py)
"""

from pipeline.context import PipelineContext
from pipeline.orchestrator import PipelineOrchestrator, JOBS
from pipeline.stage1_collection import Stage1OpinionCollection
from pipeline.stage2_stance_detection import Stage2StanceDetection
from pipeline.stage3_topic_modeling import Stage3TopicModeling
from pipeline.stage4_argument_synthesis import Stage4ArgumentSynthesis
from pipeline.stage5_tree_construction import Stage5TreeConstruction

__all__ = [
    "PipelineContext",
    "PipelineOrchestrator",
    "JOBS",
    "Stage1OpinionCollection",
    "Stage2StanceDetection",
    "Stage3TopicModeling",
    "Stage4ArgumentSynthesis",
    "Stage5TreeConstruction",
]
