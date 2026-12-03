import os
import shutil
from typing import List, Optional
from config import settings
from services.elasticsearch_service import es_service

class TreeRepository:
    #------------------------------------------------------#
    #                    TreeRepository                    #
    #----Responsabilidad:----------------------------------#
    #    - Abstraer el uso de las operaciones en el disco  #
    #------------------------------------------------------#


    def __init__(self, results_dir: Optional[str] = None, public_dir: Optional[str] = None):
        self.results_dir = results_dir or settings.RESULTS_DIR
        self.public_dir = public_dir or settings.PUBLIC_DIR

    def get_user_dir(self, user_id: str) -> str:
        actual_id = "public" if user_id == "community" else user_id
        path = os.path.join(self.results_dir, actual_id)
        os.makedirs(path, exist_ok=True)
        return path

    def get_tree_path(self, user_id: str, filename: str) -> str:
        user_dir = self.get_user_dir(user_id)
        return os.path.join(user_dir, filename)

    def tree_exists(self, user_id: str, filename: str) -> bool:
        return os.path.exists(self.get_tree_path(user_id, filename))

    def list_user_trees(self, user_id: str) -> List[str]:
        user_dir = self.get_user_dir(user_id)
        files = [f for f in os.listdir(user_dir) if f.endswith(".zip")]
        files.sort(key=lambda x: os.path.getmtime(os.path.join(user_dir, x)), reverse=True)
        return files

    def list_public_trees(self) -> List[str]:
        files = [f for f in os.listdir(self.public_dir) if f.endswith(".zip")]
        files.sort(key=lambda x: os.path.getmtime(os.path.join(self.public_dir, x)), reverse=True)
        return files

    def publish_tree(self, user_id: str, filename: str) -> str:
        src = self.get_tree_path(user_id, filename)
        if not os.path.exists(src):
            raise FileNotFoundError("Arbol no encontrado")
        dst = os.path.join(self.public_dir, filename)
        shutil.copy2(src, dst)
        es_service.copy_index(user_id, "public", filename)
        return dst

    def unpublish_tree(self, user_id: str, filename: str) -> bool:
        dst = os.path.join(self.public_dir, filename)
        if os.path.exists(dst):
            os.remove(dst)
            es_service.delete_index("public", filename)
            return True
        return False

    def rename_tree(self, user_id: str, old_name: str, new_name: str) -> str:
        user_dir = self.get_user_dir(user_id)
        if not old_name.endswith(".zip"):
            old_name += ".zip"
        if not new_name.endswith(".zip"):
            new_name += ".zip"

        old_path = os.path.join(user_dir, old_name)
        new_path = os.path.join(user_dir, new_name)

        if not os.path.exists(old_path):
            raise FileNotFoundError("El arbol original no existe.")
        if os.path.exists(new_path):
            raise FileExistsError("Ya existe un arbol con el nuevo nombre.")

        os.rename(old_path, new_path)
        es_service.rename_index(user_id, old_name, new_name)

        # Si estaba publicado, actualizar en la carpeta publica tambien
        pub_old = os.path.join(self.public_dir, old_name)
        pub_new = os.path.join(self.public_dir, new_name)
        if os.path.exists(pub_old):
            os.rename(pub_old, pub_new)
            es_service.rename_index("public", old_name, new_name)

        return new_name

tree_repository = TreeRepository()
