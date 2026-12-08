from pydantic import BaseModel, Field
from typing import Optional, List, Any

# Como encontrar dinamicamente la informacion en el csv
class CsvMappingConfig(BaseModel):
    textColumn: Optional[str] = "full_text"
    stanceColumn: Optional[str] = "stance_t"
    latitudeColumn: Optional[str] = "latitude"
    longitudeColumn: Optional[str] = "longitude"
    proValues: List[str] = Field(default_factory=lambda: ["2.0", "Pro", "favor", "believer"])
    antiValues: List[str] = Field(default_factory=lambda: ["0.0", "Anti", "against", "denier"])
    isTwitterDataset: bool = False
    tweetIdColumn: Optional[str] = "id"
    stanceTarget: Optional[str] = None

# Id de la carga
class UploadResponse(BaseModel):
    task_id: str
    queue_position: int = 1

# Estado de la carga
class StatusResponse(BaseModel):
    status: str
    progress: int = 0
    message: Optional[str] = None
    error: Optional[str] = None
    result_path: Optional[str] = None
    queue_position: Optional[int] = None
