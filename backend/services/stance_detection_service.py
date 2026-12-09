import gc
import random
import re
from collections import Counter
from typing import Callable, Dict, List, Optional, Tuple

from config import settings
from services.llm_service import LLMService

STANCE_ANTI = 0.0
STANCE_NEUTRAL = 1.0
STANCE_PRO = 2.0

LABEL_TO_STANCE = {0: STANCE_ANTI, 1: STANCE_NEUTRAL, 2: STANCE_PRO}
STANCE_TO_LABEL = {STANCE_ANTI: 0, STANCE_NEUTRAL: 1, STANCE_PRO: 2}

MIN_CLASS_EXAMPLES = 8


class StanceDetectionService:
    #--------------------------------------------------------------------------------------------------#
    #                                    Stance Detection Service                                      #
    #----Responsabilidad:------------------------------------------------------------------------------#
    #    - Clasificar muestras con el LLM (Teacher) hasta juntar al menos 150 Pro y 150 Anti           #
    #      (con tope de seguridad)                                                                     #
    #    - Entrenar un modelo SetFit (Student) con un set balanceado de hasta 150 ejemplos por clase   #
    #      y predecir el resto de las opiniones no vistas por el LLM                                   #
    #--------------------------------------------------------------------------------------------------#

    def __init__(
        self,
        llm_service: Optional[LLMService] = None,
        target_per_class: Optional[int] = None,
        max_llm_samples: Optional[int] = None,
        setfit_model_name: Optional[str] = None,
        num_iterations: int = 10,
        num_epochs: int = 1,
        batch_size: int = 16,
        seed: int = 42,
    ):
        self.llm = llm_service or LLMService()
        self.target_per_class = target_per_class or settings.STANCE_TARGET_PER_CLASS
        self.max_llm_samples = max_llm_samples or settings.STANCE_MAX_LLM_SAMPLES
        self.setfit_model_name = setfit_model_name or settings.STANCE_SETFIT_MODEL
        self.num_iterations = num_iterations
        self.num_epochs = num_epochs
        self.batch_size = batch_size
        self.seed = seed

    def build_prompt(self, text: str, target: str) -> str:
        clean_text = str(text).strip().replace("\n", " ")[:600]
        return (
            f"Determine the author's stance toward the topic or claim: \"{target}\".\n"
            "Rules:\n"
            "- PRO: supports, agrees with, affirms the reality of, or advocates action on the topic "
            "(even if using worried, urgent, or angry language about the problem).\n"
            "- ANTI: opposes, denies, mocks, rejects, or argues against the topic or claim.\n"
            "- NEUTRAL: takes no clear side, is undecided, or is unrelated to the topic.\n"
            "Do not confuse negative emotion or concern about a problem with ANTI.\n"
            f"Opinion: \"{clean_text}\"\n"
            "Respond with ONLY one word (PRO, ANTI, or NEUTRAL).\n"
            "Stance:"
        )

    def parse_llm_label(self, raw_response: str) -> float:
        cleaned = (raw_response or "").strip().upper()
        if not cleaned:
            return STANCE_NEUTRAL

        # Priorizamos la primera palabra devuelta por el LLM
        tokens = re.findall(r"[A-Z0-9]+", cleaned)
        first = tokens[0] if tokens else ""

        if first in {"PRO", "FAVOR", "SUPPORT", "2"}:
            return STANCE_PRO
        if first in {"ANTI", "AGAINST", "CONTRA", "OPPOSE", "0"}:
            return STANCE_ANTI
        if first in {"NEUTRAL", "NONE", "1"}:
            return STANCE_NEUTRAL

        # Busqueda secundaria si el modelo antepuso una frase corta ("The stance is ANTI")
        if re.search(r"\b(ANTI|AGAINST|CONTRA|EN CONTRA)\b", cleaned):
            return STANCE_ANTI
        if re.search(r"\b(PRO|A FAVOR|IN FAVOR|FAVOR)\b", cleaned):
            return STANCE_PRO
        return STANCE_NEUTRAL

    def collect_teacher_labels(
        self,
        texts: List[str],
        target: str,
        status_cb: Optional[Callable[[int, str], None]] = None,
    ) -> Dict[int, float]:
        # Recorremos las opiniones en orden aleatorio para evitar sesgos de fecha o archivo
        rng = random.Random(self.seed)
        indices = list(range(len(texts)))
        rng.shuffle(indices)

        cap = min(len(texts), self.max_llm_samples)
        teacher_labels: Dict[int, float] = {}
        counts = {STANCE_PRO: 0, STANCE_ANTI: 0, STANCE_NEUTRAL: 0}
        consecutive_errors = 0

        for step, idx in enumerate(indices[:cap], start=1):
            prompt = self.build_prompt(texts[idx], target)
            try:
                raw = self.llm.call(prompt, max_tokens=8, temperature=0.0)
                label = self.parse_llm_label(raw)
                consecutive_errors = 0
            except Exception:
                consecutive_errors += 1
                if consecutive_errors >= 5:
                    raise
                label = STANCE_NEUTRAL

            teacher_labels[idx] = label
            counts[label] += 1

            pro_n = counts[STANCE_PRO]
            anti_n = counts[STANCE_ANTI]
            neu_n = counts[STANCE_NEUTRAL]
            reached_quota = pro_n >= self.target_per_class and anti_n >= self.target_per_class

            if status_cb and (step % 20 == 0 or reached_quota or step == cap):
                ratio = min(pro_n, self.target_per_class) + min(anti_n, self.target_per_class)
                quota_pct = ratio / max(1, 2 * self.target_per_class)
                progress = 17 + int(quota_pct * 4)  # Rango 17% -> 21%
                status_cb(
                    progress,
                    f"Stage 2: LLM clasificando muestras ({step}/{cap} | "
                    f"Pro: {pro_n}/{self.target_per_class}, "
                    f"Anti: {anti_n}/{self.target_per_class}, Neutral: {neu_n})...",
                )

            if reached_quota:
                break

        return teacher_labels

    def build_balanced_training_set(
        self,
        texts: List[str],
        teacher_labels: Dict[int, float],
    ) -> Tuple[List[str], List[int]]:
        rng = random.Random(self.seed)
        by_class: Dict[int, List[int]] = {0: [], 1: [], 2: []}
        for idx, stance in teacher_labels.items():
            by_class[STANCE_TO_LABEL[stance]].append(idx)

        # Incluimos clases con suficientes ejemplos; si no hay 2 clases con >= MIN_CLASS_EXAMPLES,
        # aceptamos cualquier clase con al menos 2 ejemplos para poder formar pares contrastivos
        eligible = {cls: idxs for cls, idxs in by_class.items() if len(idxs) >= MIN_CLASS_EXAMPLES}
        if len(eligible) < 2:
            eligible = {cls: idxs for cls, idxs in by_class.items() if len(idxs) >= 2}

        selected_pairs: List[Tuple[str, int]] = []
        for cls, idxs in eligible.items():
            # Recortamos a un maximo de target_per_class (150) por clase para entrenar sin sesgo
            chosen = rng.sample(idxs, self.target_per_class) if len(idxs) > self.target_per_class else list(idxs)
            for idx in chosen:
                selected_pairs.append((texts[idx], cls))

        rng.shuffle(selected_pairs)
        train_texts = [t for t, _ in selected_pairs]
        train_labels = [lbl for _, lbl in selected_pairs]
        return train_texts, train_labels

    def _train_and_predict_student(
        self,
        train_texts: List[str],
        train_labels: List[int],
        remaining_texts: List[str],
    ) -> List[float]:
        import torch
        from datasets import Dataset
        from setfit import SetFitModel, Trainer, TrainingArguments

        device = "cuda" if torch.cuda.is_available() else "cpu"
        model = None
        trainer = None
        try:
            train_ds = Dataset.from_dict({"text": train_texts, "label": train_labels})
            model = SetFitModel.from_pretrained(self.setfit_model_name, device=device)

            try:
                args = TrainingArguments(
                    batch_size=self.batch_size,
                    num_epochs=self.num_epochs,
                    num_iterations=self.num_iterations,
                    eval_strategy="no",
                    save_strategy="no",
                    report_to="none",
                    seed=self.seed,
                )
            except TypeError:
                args = TrainingArguments(
                    batch_size=self.batch_size,
                    num_epochs=self.num_epochs,
                    num_iterations=self.num_iterations,
                    evaluation_strategy="no",
                    save_strategy="no",
                )

            trainer = Trainer(model=model, args=args, train_dataset=train_ds)
            trainer.train()

            # Inferencia por lotes sobre las opiniones que el LLM no clasifico
            predicted_stances: List[float] = []
            batch_size = 256
            for start in range(0, len(remaining_texts), batch_size):
                batch = remaining_texts[start:start + batch_size]
                preds = model.predict(batch)
                for pred in preds:
                    predicted_stances.append(LABEL_TO_STANCE.get(int(pred), STANCE_NEUTRAL))
            return predicted_stances
        finally:
            del trainer
            del model
            gc.collect()
            if torch.cuda.is_available():
                torch.cuda.empty_cache()

    def predict_stances(
        self,
        texts: List[str],
        target: str,
        status_cb: Optional[Callable[[int, str], None]] = None,
    ) -> List[float]:
        if not texts:
            return []
        if not self.llm.is_available():
            raise RuntimeError(
                "No se puede detectar postura automaticamente: el servidor LLM (Ollama) no esta disponible."
            )

        if status_cb:
            status_cb(17, f"Stage 2: Iniciando clasificacion de muestras con LLM para '{target}'...")

        teacher_labels = self.collect_teacher_labels(texts, target, status_cb=status_cb)

        # Conservamos todas las etiquetas directas que ya genero el LLM
        final_stances = [STANCE_NEUTRAL] * len(texts)
        for idx, stance in teacher_labels.items():
            final_stances[idx] = stance

        remaining_indices = [i for i in range(len(texts)) if i not in teacher_labels]
        if not remaining_indices:
            return final_stances

        train_texts, train_labels = self.build_balanced_training_set(texts, teacher_labels)
        distinct_classes = set(train_labels)
        if len(distinct_classes) < 2:
            # Si solo aparecio una clase en las muestras, asignamos la clase mayoritaria al resto
            dominant = Counter(teacher_labels.values()).most_common(1)[0][0] if teacher_labels else STANCE_NEUTRAL
            for idx in remaining_indices:
                final_stances[idx] = dominant
            return final_stances

        if status_cb:
            dist = Counter(train_labels)
            status_cb(
                22,
                f"Stage 2: Entrenando SetFit con {len(train_texts)} muestras balanceadas "
                f"(Pro: {dist[2]}, Anti: {dist[0]}, Neutral: {dist[1]})...",
            )

        remaining_texts = [texts[i] for i in remaining_indices]
        student_preds = self._train_and_predict_student(train_texts, train_labels, remaining_texts)

        for idx, stance in zip(remaining_indices, student_preds):
            final_stances[idx] = stance

        if status_cb:
            status_cb(24, f"Stage 2: {len(remaining_indices)} opiniones restantes clasificadas con SetFit.")

        return final_stances
