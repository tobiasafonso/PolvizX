from dataclasses import dataclass, field
from typing import Optional, Dict, Any, List, Callable
import pandas as pd

@dataclass
class PipelineContext:
    #---------------------------------------------------------------------------------------------------------------------------#
    #/ Para agilizar el camino por el pipeline creamos un objeto que va a servir como memoria comun entre etapas del pipeline   /#
    #---------------------------------------------------------------------------------------------------------------------------#
    #       Etapa 1: Topic-guided opinion collection from social media      #
    #       Etapa 2: Stance detection                                       #
    #       Etapa 3: Topic modeling and polarization analysis               #
    #       Etapa 4: LLM-based argument synthesis                           #
    #       Etapa 5: Stance tree construction                               #
    #-----------------------------------------------------------------------#


    # Parametros iniciales
    task_id: str
    user_id: str
    file_path: str
    title: Optional[str] = None
    mapping_config: Optional[str] = None

    # Variable callback para reportar progreso a JOBS
    status_callback: Optional[Callable[[int, str], None]] = None

    # Salidas Etapa 1: Coleccion y dataset limpio
    df: Optional[pd.DataFrame] = None
    df_unique: Optional[pd.DataFrame] = None
    expand_map: Dict[int, List[int]] = field(default_factory=dict)
    is_twitter: bool = False

    # Salidas Etapa 2: Deteccion y normalizacion de postura
    stance_col: Optional[str] = None
    has_stance: bool = False

    # Salidas Etapa 3: Modelado de topicos y dendrograma polarizado
    hier_topics: Optional[pd.DataFrame] = None
    args_rows: List[Dict[str, Any]] = field(default_factory=list)
    timeline_json_str: str = "{}"
    geodata_res: Dict[str, Any] = field(default_factory=dict)

    # Salidas Etapa 4: Sintesis argumentativa enriquecida por LLMs en args_rows
    # (args_rows contiene 'argument_gemma'), solo agregamos ahi los resultados que vamos obteniendo

    # Salidas Etapa 5: Construccion y empaquetado del arbol
    final_path: Optional[str] = None
    final_name: Optional[str] = None

    def update_status(self, progress: int, message: str):
        # Reportamos el estado de avance por las distintas etapas del Pipeline

        if self.status_callback:
            self.status_callback(progress, message)
