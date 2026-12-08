import os
import requests
from typing import Any, Dict, List, Optional
from config import settings


class LLMService:
    def __init__(
        self,
        provider: Optional[str] = None,
        ollama_host: Optional[str] = None,
        ollama_model: Optional[str] = None,
        llama_model_path: Optional[str] = None,
    ):
        self.provider = provider or settings.LLM_PROVIDER
        self.ollama_host = ollama_host or settings.OLLAMA_HOST
        self.ollama_model = ollama_model or settings.OLLAMA_MODEL
        self.llama_model_path = llama_model_path or settings.LLAMA_CPP_MODEL_PATH
        self.llm = None

        model_name = (self.ollama_model if self.provider == "ollama" else self.llama_model_path).lower()
        if "gemma" in model_name:
            self.format_type = "gemma"
        elif "deepseek" in model_name:
            self.format_type = "deepseek"
        else:
            self.format_type = "llama"

    def is_available(self) -> bool:
        if self.provider == "ollama":
            try:
                res = requests.get(f"{self.ollama_host}/api/tags", timeout=3)
                return res.status_code == 200
            except Exception:
                return False
        return os.path.exists(self.llama_model_path)

    def load(self):
        if self.provider == "llama-cpp" and self.llm is None:
            import gc
            gc.collect()
            import torch
            if torch.cuda.is_available():
                torch.cuda.empty_cache()

            from llama_cpp import Llama
            self.llm = Llama(
                model_path=self.llama_model_path,
                n_ctx=2048,
                n_gpu_layers=-1,
                n_batch=512,
                flash_attn=True,
                verbose=False,
            )

    def format_prompt(self, instruction: str) -> str:
        if self.format_type == "gemma":
            return f"<start_of_turn>user\n{instruction}<end_of_turn>\n<start_of_turn>model\n"
        return f"[INST] {instruction} [/INST]"

    def get_stop_tokens(self) -> List[str]:
        if self.format_type == "gemma":
            return ["<end_of_turn>"]
        return ["[/INST]"]

    def build_ollama_options(self, max_tokens: int, temperature: float, stop: List[str]) -> Dict[str, Any]:
        options: Dict[str, Any] = {
            "num_predict": max_tokens,
            "stop": stop,
            "temperature": temperature,
            "top_p": 0.9,
            "seed": 42,
            "repeat_penalty": 1.2 if self.format_type == "gemma" else 1.1,
        }
        if self.format_type == "llama":
            options["top_k"] = 40
        elif self.format_type == "deepseek":
            options["top_k"] = 50
        return options

    # Para hacer consultas al LLM, le pasamos el prompt (Stage 2, Stage 4 o Stage 5) y obtenemos la respuesta
    def call(self, instruction: str, max_tokens: int = 200, temperature: float = 0.1) -> str:
        stop = self.get_stop_tokens()

        if self.provider == "ollama":
            url = f"{self.ollama_host}/api/generate"
            payload = {
                "model": self.ollama_model,
                "prompt": instruction,
                "options": self.build_ollama_options(max_tokens, temperature, stop),
                "stream": False,
            }
            try:
                response = requests.post(url, json=payload, timeout=60)
                response.raise_for_status()
                return response.json().get("response", "").strip()
            except Exception as e:
                print(f" Error llamando a Ollama API: {e}")
                raise
        else:
            self.load()
            prompt = self.format_prompt(instruction)
            repeat_penalty = 1.2 if self.format_type == "gemma" else 1.1
            res = self.llm(
                prompt,
                max_tokens=max_tokens,
                temperature=temperature,
                top_p=0.9,
                repeat_penalty=repeat_penalty,
                stop=stop,
                echo=False,
            )
            return res["choices"][0]["text"].strip()
