# Pre-importar cuML antes de que PyTorch/SetFit inicialice CUDA (evita segfault en cudf/numba)
try:
    from cuml.manifold import UMAP as _cuUMAP  # noqa: F401
    from cuml.cluster import HDBSCAN as _cuHDBSCAN  # noqa: F401
except Exception:
    pass

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from contextlib import asynccontextmanager

from config import settings
from routers.datasets_router import router as datasets_router
from routers.trees_router import router as trees_router
from routers.public_router import router as public_router
from routers.geo_router import router as geo_router
from routers.search_router import router as search_router
from services.elasticsearch_service import es_service
from services.llm_service import LLMService

# Hacer al iniciar yield hacer al finalizar
@asynccontextmanager
async def lifespan(app: FastAPI):
    print("=" * 60)
    print(f" Iniciando {settings.APP_NAME} v{settings.APP_VERSION}")
    print(f" Elasticsearch: {'Conectado' if es_service.is_available else 'Desconectado'}")
    llm = LLMService()
    print(f" LLM Provider ({settings.LLM_PROVIDER}): {'Disponible' if llm.is_available() else 'No disponible'}")
    print("=" * 60)
    yield
    print(" Apagando servidor StanceTrees...")

app = FastAPI(
    title=settings.APP_NAME,
    version=settings.APP_VERSION,
    lifespan=lifespan
)

# Evita error cors
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Registrar Routers
app.include_router(datasets_router)
app.include_router(trees_router)
app.include_router(public_router)
app.include_router(geo_router)
app.include_router(search_router)

@app.get("/")
def health_check():
    return {
        "status": "online",
        "app": settings.APP_NAME,
        "version": settings.APP_VERSION,
        "elasticsearch": es_service.is_available,
        "llm_ready": LLMService().is_available()
    }

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("main:app", host=settings.HOST, port=settings.PORT, reload=settings.DEBUG)
