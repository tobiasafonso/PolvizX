import os
from fastapi import APIRouter, HTTPException, Form
from fastapi.responses import FileResponse, JSONResponse

from repositories.tree_repository import tree_repository
from services.tree_layout_service import tree_layout_service
from models.tree import UserTreesResponse


    #------------------------------------------------------------------#
    #                          Trees Router                            #
    #----Responsabilidad:----------------------------------------------#
    #    - Conectar el frontend con TreeRepository y TreeLayoutService #
    #------------------------------------------------------------------#



router = APIRouter(prefix="/user/{user_id}", tags=["User Trees"])


def _require_tree_path(user_id: str, filename: str) -> str:
    zip_path = tree_repository.get_tree_path(user_id, filename)
    if not os.path.exists(zip_path):
        raise HTTPException(404, "Arbol no encontrado")
    return zip_path


# Devuelve la lista ordenada de todos los arboles .zip generados por el usuario
@router.get("/trees", response_model=UserTreesResponse)
def get_user_trees(user_id: str):
    files = tree_repository.list_user_trees(user_id)
    return UserTreesResponse(user_id=user_id, files=files)

# Descarga el archivo ZIP canonico completo empaquetado en la Etapa 5
@router.get("/download/{filename}")
def download_tree(user_id: str, filename: str):
    zip_path = _require_tree_path(user_id, filename)
    return FileResponse(zip_path, media_type="application/zip", filename=filename)

# Devuelve el JSON necesario para dibujar el arbol
@router.get("/visualize/{filename}")
@router.get("/tree_visual_data/{filename}")
def visualize_tree(user_id: str, filename: str):
    zip_path = _require_tree_path(user_id, filename)
    return JSONResponse(tree_layout_service.process_visual_data(zip_path))

# Consultas especificas de nodos cercanos a otro
@router.get("/node_hierarchy/{filename}/{node_id}")
def get_node_hierarchy(user_id: str, filename: str, node_id: int, levels: int = 1):
    zip_path = _require_tree_path(user_id, filename)
    try:
        return tree_layout_service.process_hierarchy(zip_path, node_id, levels)
    except LookupError as e:
        raise HTTPException(404, str(e))

# Devuelve la lista de opiniones y tweets relacionadas al nodo
@router.get("/node_items/{filename}/{node_id}")
def get_node_items(user_id: str, filename: str, node_id: int):
    zip_path = _require_tree_path(user_id, filename)
    return tree_layout_service.process_node_items(zip_path, node_id)

# Devuelve la informacion de un nodo especifico
@router.get("/node_details/{filename}/{node_id}")
def get_node_details(user_id: str, filename: str, node_id: int):
    zip_path = _require_tree_path(user_id, filename)
    try:
        return tree_layout_service.process_node_details(zip_path, node_id)
    except LookupError as e:
        raise HTTPException(404, str(e))

@router.post("/rename")
def rename_tree(user_id: str, old_name: str = Form(...), new_name: str = Form(...)):
    try:
        renamed = tree_repository.rename_tree(user_id, old_name, new_name)
        return {"status": "success", "old_name": old_name, "new_name": renamed}
    except FileNotFoundError as e:
        raise HTTPException(404, str(e))
    except FileExistsError as e:
        raise HTTPException(400, str(e))
