from pydantic import BaseModel, Field
from typing import Optional, List, Dict, Any

#---------------------------------#
#           CONSULTAS             #
#---------------------------------#


# Nodo individual
class NodeModel(BaseModel):
    id: int
    type: Optional[str] = None
    name: Optional[str] = None
    stance: Optional[str] = None
    color: Optional[float] = None
    distance: Optional[float] = None
    argument: Optional[str] = None
    child_left: Optional[int] = None
    child_right: Optional[int] = None
    child_left_name: Optional[str] = None
    child_right_name: Optional[str] = None
    op1: Optional[str] = None
    op2: Optional[str] = None
    op3: Optional[str] = None
    topics: Optional[List[int]] = None
    level_relative: Optional[int] = None

# Padre e Hijos de un nodo
class NodeHierarchyResponse(BaseModel):
    root: NodeModel
    descendants: List[NodeModel] = Field(default_factory=list)

# Vista detallada nodo
class SubTopicDetails(BaseModel):
    id: int
    name: str
    stance: str
    argument: str
    op1: Optional[str] = None
    op2: Optional[str] = None
    op3: Optional[str] = None

# Vista detallada nodo
class NodeDetailsResponse(BaseModel):
    id: int
    type: str
    name: str
    stance: Optional[str] = None
    argument: Optional[str] = None
    op1: Optional[str] = None
    op2: Optional[str] = None
    op3: Optional[str] = None
    sub_topics: Optional[List[SubTopicDetails]] = None

# Obtener arbol
class TreeVisualData(BaseModel):
    count: int
    ids: List[int]
    x: List[float]
    y: List[float]
    c: List[float]
    s: List[float] = Field(default_factory=list)
    l: List[int]
    title: str = ""
    timelineLabels: List[str] = Field(default_factory=list)
    sizesOverTime: List[List[float]] = Field(default_factory=list)
    colorsOverTime: List[List[float]] = Field(default_factory=list)
    densities: List[float] = Field(default_factory=list)

# Obtener listado arboles 
class UserTreesResponse(BaseModel):
    user_id: str
    files: List[str]

# Obtener listado arboles 
class PublicTreesResponse(BaseModel):
    files: List[str]
