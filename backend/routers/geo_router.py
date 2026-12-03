import os
from fastapi import APIRouter, HTTPException
from fastapi.responses import HTMLResponse

from models.archive import StanceTreeArchive
from repositories.tree_repository import tree_repository
from services.geo_service import geo_service

    #------------------------------------------------------------------#
    #                       Geo Router                                 #
    #----Responsabilidad:----------------------------------------------#
    #    - Consultas sobre el mundo 3d de distribucion de opiniones    #
    #    - Devolver el html para embeberlo en el frontend con el globo #
    #------------------------------------------------------------------#


router = APIRouter(tags=["Geographic Visualization"])

# Retorna el html que contiene el globo interactivo (Three.js/WebGL)
@router.get("/globe/{user_id}/{filename}")
def serve_globe(user_id: str, filename: str):
    zip_path = tree_repository.get_tree_path(user_id, filename)
    if not os.path.exists(zip_path):
        raise HTTPException(404, "Arbol no encontrado")
    is_public = (user_id == "public" or user_id == "community")
    html = geo_service.render_globe_html(user_id=user_id, filename=filename, is_public=is_public)
    return HTMLResponse(html)

# Retorna los puntos a marcar en el globo
@router.get("/user/{user_id}/geodata/{filename}")
def get_user_geodata(user_id: str, filename: str):
    zip_path = tree_repository.get_tree_path(user_id, filename)
    if not os.path.exists(zip_path):
        raise HTTPException(404, "Arbol no encontrado")
    with StanceTreeArchive(zip_path) as archive:
        return archive.get_geodata()

# Recibe una palabra y retorna los puntos que la contienen
@router.get("/user/{user_id}/geosearch/{filename}")
def search_user_geodata(user_id: str, filename: str, q: str):
    zip_path = tree_repository.get_tree_path(user_id, filename)
    if not os.path.exists(zip_path):
        raise HTTPException(404, "Arbol no encontrado")
    df = geo_service.load_geodata_from_zip(zip_path)
    try:
        return geo_service.get_geodata_search_response(user_id, filename, df, q, zip_path=zip_path)
    except RuntimeError as e:
        raise HTTPException(503, str(e))
