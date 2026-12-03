import os
from fastapi import APIRouter, HTTPException

from models.archive import StanceTreeArchive
from repositories.tree_repository import tree_repository
from services.elasticsearch_service import es_service

    #------------------------------------------------------#
    #                     Search Router                    #
    #----Responsabilidad:----------------------------------#
    #    - Conectar el frontend con las busquedas en ES    #
    #------------------------------------------------------#


router = APIRouter(prefix="/user/{user_id}", tags=["Elasticsearch Search"])

# Consulta por los tweets que contengan q, y se retorna el id de los topicos que matchearon y la cantidad de resultados
@router.get("/search/{filename}")
def search_tweets(user_id: str, filename: str, q: str, size: int = 100):
    try:
        return es_service.search_topic_ids(user_id, filename, q)
    except FileNotFoundError as e:
        raise HTTPException(404, str(e))
    except Exception as e:
        print(f"[ERROR] es no funciona: {e}")
        raise HTTPException(503, f"es no funciona: {str(e)}")

# Re-Ejecuta la indexacion en ES
@router.post("/reindex/{filename}")
def reindex_tree(user_id: str, filename: str):
    zip_path = tree_repository.get_tree_path(user_id, filename)
    if not os.path.exists(zip_path):
        raise HTTPException(404, "Arbol no encontrado")

    with StanceTreeArchive(zip_path) as archive:
        df = archive.get_dataset_df()
    if df is None:
        raise HTTPException(404, "dataset_processed.csv no encontrado en el archivo ZIP")

    es_service.index_tweets(user_id, filename, df, include_all=False)
    return {"status": "success", "message": f"Arbol '{filename}' reindexado correctamente en Elasticsearch"}
