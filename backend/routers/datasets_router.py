import os
import uuid
import shutil
from fastapi import APIRouter, UploadFile, File, Form, BackgroundTasks, HTTPException
from typing import Optional

from config import settings
from models.dataset import UploadResponse, StatusResponse
from services.topic_pipeline_service import topic_pipeline_service, JOBS

    #------------------------------------------------------------------#
    #                         Dataset Router                           #
    #----Responsabilidad:----------------------------------------------#
    #    - Carga de datos crudos por el cliente                        #
    #    - Informar estado de procesamiento del arbol                  #
    #------------------------------------------------------------------#


router = APIRouter(tags=["Datasets"])

# Carga de los datos crudos (un csv)
@router.post("/upload-dataset", response_model=UploadResponse)
def upload_dataset(
    background_tasks: BackgroundTasks,
    file: UploadFile = File(...),
    user_id: str = Form(...),
    stage: str = Form("2"),
    mapping_config: Optional[str] = Form(None),
    title: Optional[str] = Form(None)
):
    task_id = str(uuid.uuid4())
    file_path = os.path.join(settings.UPLOAD_DIR, f"{task_id}_{file.filename}")

    with open(file_path, "wb") as buffer:
        shutil.copyfileobj(file.file, buffer)

    queue_pos = sum(1 for j in JOBS.values() if j["status"] in ("queued", "processing")) + 1
    JOBS[task_id] = {
        "status": "queued",
        "progress": 0,
        "message": "En cola para procesamiento",
        "error": None,
        "result_path": None,
        "user_id": user_id,
        "filename": file.filename,
        "queue_position": queue_pos
    }

    background_tasks.add_task(
        topic_pipeline_service.process_dataset,
        task_id=task_id,
        file_path=file_path,
        user_id=user_id,
        stage=stage,
        mapping_config=mapping_config,
        title=title
    )

    return UploadResponse(task_id=task_id, queue_position=queue_pos)

# Retorna el estado de procesamiento del arbol
@router.get("/status/{task_id}", response_model=StatusResponse)
def get_status(task_id: str):
    job = topic_pipeline_service.get_job_status(task_id)
    if job.get("status") == "not_found":
        raise HTTPException(status_code=404, detail="Tarea no encontrada.")
    return StatusResponse(
        status=job["status"],
        progress=job["progress"],
        message=job["message"],
        error=job["error"],
        result_path=job["result_path"],
        queue_position=job.get("queue_position") if job["status"] == "queued" else None
    )
