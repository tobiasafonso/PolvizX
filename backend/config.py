import os
from typing import List

from pydantic_settings import BaseSettings

class Settings(BaseSettings):
    APP_NAME: str = "StanceTrees API"
    APP_VERSION: str = "2.0.0"
    DEBUG: bool = False

    # Red y servidor
    HOST: str = "0.0.0.0"
    PORT: int = 8000
    CORS_ORIGINS: List[str] = ["*"]

    # Elasticsearch
    ES_HOST: str = os.getenv("ES_HOST", "http://127.0.0.1:9200")
    ES_ENABLED: bool = True

    # LLM (Gemma / Ollama)
    LLM_PROVIDER: str = os.getenv("LLM_PROVIDER", "ollama")  # "ollama" o "llama-cpp"
    OLLAMA_HOST: str = os.getenv("OLLAMA_HOST", "http://127.0.0.1:11434")
    OLLAMA_MODEL: str = os.getenv("OLLAMA_MODEL", "gemma3:4b")
    LLAMA_CPP_MODEL_PATH: str = os.getenv("LLAMA_CPP_MODEL_PATH", "")

    # Deteccion automatica de postura (Etapa 2: Teacher LLM + Student SetFit)
    STANCE_TARGET_PER_CLASS: int = int(os.getenv("STANCE_TARGET_PER_CLASS", "150"))
    STANCE_MAX_LLM_SAMPLES: int = int(os.getenv("STANCE_MAX_LLM_SAMPLES", "1500"))
    STANCE_SETFIT_MODEL: str = os.getenv(
        "STANCE_SETFIT_MODEL",
        "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"
    )

    # Directorios de datos
    BASE_DIR: str = os.path.dirname(os.path.abspath(__file__))
    UPLOAD_DIR: str = os.getenv("UPLOAD_DIR", os.path.join(BASE_DIR, "uploads"))
    RESULTS_DIR: str = os.getenv("RESULTS_DIR", os.path.join(BASE_DIR, "results"))
    PUBLIC_DIR: str = os.path.join(RESULTS_DIR, "public")
    TEMPLATES_DIR: str = os.path.join(BASE_DIR, "templates")

    class Config:
        env_file = ".env"
        extra = "allow"

settings = Settings()

# Asegurar directorios
os.makedirs(settings.UPLOAD_DIR, exist_ok=True)
os.makedirs(settings.RESULTS_DIR, exist_ok=True)
os.makedirs(settings.PUBLIC_DIR, exist_ok=True)
