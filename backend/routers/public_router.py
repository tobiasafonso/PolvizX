from fastapi import APIRouter, HTTPException
from repositories.tree_repository import tree_repository
from models.tree import PublicTreesResponse
from routers.trees_router import visualize_tree, get_node_hierarchy
from routers.geo_router import serve_globe, get_user_geodata, search_user_geodata

    #------------------------------------------------------#
    #                     Public Router                    #
    #----Responsabilidad:----------------------------------#
    #    - Conectar el frontend de el apartado comunidades #
    #------------------------------------------------------#


router = APIRouter(tags=["Public Trees"])

# Consulta por los nombres de los arboles
@router.get("/public/trees", response_model=PublicTreesResponse)
def get_public_trees():
    return PublicTreesResponse(files=tree_repository.list_public_trees())

# Hacer publico un arbol privado
@router.post("/user/{user_id}/publish/{filename}")
def publish_tree(user_id: str, filename: str):
    try:
        dst = tree_repository.publish_tree(user_id, filename)
        return {"status": "success", "message": "Arbol publicado en el catalogo publico", "path": dst}
    except FileNotFoundError:
        raise HTTPException(404, "Arbol no encontrado")

# Hacer privado un arbol publico
@router.delete("/user/{user_id}/unpublish/{filename}")
def unpublish_tree(user_id: str, filename: str):
    if not tree_repository.unpublish_tree(user_id, filename):
        raise HTTPException(404, "Arbol publico no encontrado")
    return {"status": "success", "message": "Arbol despublicado"}

@router.get("/public/visualize/{filename}")
@router.get("/public/tree_visual_data/{filename}")
def get_public_visual_data(filename: str):
    return visualize_tree("public", filename)

@router.get("/public/node_hierarchy/{filename}/{node_id}")
def get_public_node_hierarchy(filename: str, node_id: int, levels: int = 1):
    return get_node_hierarchy("public", filename, node_id, levels)

@router.get("/public/globe/{filename}")
def serve_public_globe(filename: str):
    return serve_globe("public", filename)

@router.get("/public/geodata/{filename}")
def get_public_geodata(filename: str):
    return get_user_geodata("public", filename)

@router.get("/public/geosearch/{filename}")
def search_public_geodata(filename: str, q: str):
    return search_user_geodata("public", filename, q)
