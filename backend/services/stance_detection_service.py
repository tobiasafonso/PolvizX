import gc
import json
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


def parse_stance_definitions(raw_response: str) -> Tuple[str, str]:
    """Extrae (pro_definition, anti_definition) del JSON generado por el LLM con fallback seguro."""
    text = (raw_response or "").strip()
    if not text:
        return "", ""

    cleaned = re.sub(r"^```(?:json)?\s*", "", text, flags=re.IGNORECASE)
    cleaned = re.sub(r"\s*```$", "", cleaned).strip()

    pro_def, anti_def = "", ""
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start != -1 and end > start:
        try:
            parsed = json.loads(cleaned[start:end + 1])
            if isinstance(parsed, dict):
                pro_val = parsed.get("pro_definition")
                anti_val = parsed.get("anti_definition")
                if isinstance(pro_val, str):
                    pro_def = pro_val
                if isinstance(anti_val, str):
                    anti_def = anti_val
        except (ValueError, TypeError):
            pass

    if not pro_def:
        match = re.search(r'"pro_definition"\s*:\s*"((?:\\.|[^"\\])+)"', cleaned, flags=re.DOTALL)
        if match:
            pro_def = match.group(1).replace('\\"', '"').replace("\\n", " ")
    if not anti_def:
        match = re.search(r'"anti_definition"\s*:\s*"((?:\\.|[^"\\])+)"', cleaned, flags=re.DOTALL)
        if match:
            anti_def = match.group(1).replace('\\"', '"').replace("\\n", " ")

    pro_def = re.sub(r"\s+", " ", pro_def).strip()[:200]
    anti_def = re.sub(r"\s+", " ", anti_def).strip()[:200]

    # Solo aceptamos la rubrica si ambas definiciones tienen contenido util
    if len(pro_def) < 5 or len(anti_def) < 5:
        return "", ""
    return pro_def, anti_def


class StanceDetectionService:
    #--------------------------------------------------------------------------------------------------#
    #                                    Stance Detection Service                                      #
    #----Responsabilidad:------------------------------------------------------------------------------#
    #    - Inferir automaticamente definiciones PRO/ANTI del debate mirando una muestra del dataset    #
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
        auto_define_stances: bool = True,
        rubric_sample_size: int = 10,
    ):
        self.llm = llm_service or LLMService()
        self.target_per_class = target_per_class or settings.STANCE_TARGET_PER_CLASS
        self.max_llm_samples = max_llm_samples or settings.STANCE_MAX_LLM_SAMPLES
        self.setfit_model_name = setfit_model_name or settings.STANCE_SETFIT_MODEL
        self.num_iterations = num_iterations
        self.num_epochs = num_epochs
        self.batch_size = batch_size
        self.seed = seed
        self.auto_define_stances = auto_define_stances
        self.rubric_sample_size = rubric_sample_size
        self.last_stance_definitions: Tuple[str, str] = ("", "")

    def build_rubric_prompt(self, sample_texts: List[str], target: str) -> str:
        cleaned_samples = [
            str(t).strip().replace("\n", " ")[:220]
            for t in sample_texts
            if str(t).strip()
        ]
        snippets = "\n".join(f"- {s}" for s in cleaned_samples)
        return (
            f'You are preparing a stance classification guide for a dataset about: "{target}".\n'
            "Read these sample opinions from the dataset:\n"
            f"{snippets}\n\n"
            "Define in one short phrase each what PRO and ANTI mean in this debate:\n"
            "- pro_definition: what opinions taking the supportive, affirmative, or pro-action side argue.\n"
            "- anti_definition: what opinions taking the opposing, skeptical, or denial side argue.\n"
            "Important: if the topic is a problem or phenomenon (such as climate change or a disease), "
            "expressing worry or anger about its harm belongs to PRO (acknowledging it or demanding action), "
            "NOT ANTI.\n"
            'Return ONLY valid JSON: {"pro_definition": "...", "anti_definition": "..."}\n'
            "Output:"
        )

    def infer_stance_definitions(self, texts: List[str], target: str) -> Tuple[str, str]:
        if not texts or not target:
            return "", ""
        rng = random.Random(self.seed)
        k = min(len(texts), self.rubric_sample_size)
        sample_texts = rng.sample(texts, k) if len(texts) > k else list(texts)
        prompt = self.build_rubric_prompt(sample_texts, target)
        try:
            raw = self.llm.call(prompt, max_tokens=160, temperature=0.1)
            return parse_stance_definitions(raw)
        except Exception:
            return "", ""

    def build_prompt(
        self,
        text: str,
        target: str,
        pro_definition: str = "",
        anti_definition: str = "",
    ) -> str:
        clean_text = str(text).strip().replace("\n", " ")[:600]
        pro_rule = (
            pro_definition.strip()
            if pro_definition and pro_definition.strip()
            else (
                "supports, agrees with, affirms the reality of, or advocates action on the topic "
                "(even if using worried, urgent, or angry language about the problem)."
            )
        )
        anti_rule = (
            anti_definition.strip()
            if anti_definition and anti_definition.strip()
            else "opposes, denies, mocks, rejects, or argues against the topic or claim."
        )
        return (
            f"Determine the author's stance toward the topic or claim: \"{target}\".\n"
            "Rules:\n"
            f"- PRO: {pro_rule}\n"
            f"- ANTI: {anti_rule}\n"
            "- NEUTRAL: strictly off-topic or completely undecided with zero leaning.\n"
            "Do not confuse negative emotion or concern about a problem with ANTI. "
            "Use NEUTRAL ONLY if there is zero leaning; if the opinion leans even slightly toward PRO or ANTI, choose PRO or ANTI.\n"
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
        pro_def, anti_def = ("", "")
        if self.auto_define_stances:
            pro_def, anti_def = self.infer_stance_definitions(texts, target)
            if status_cb and pro_def and anti_def:
                status_cb(
                    17,
                    f"Stage 2: Rubrica inferida para '{target}' | PRO: {pro_def} | ANTI: {anti_def}",
                )
        self.last_stance_definitions = (pro_def, anti_def)

        # Recorremos las opiniones en orden aleatorio para evitar sesgos de fecha o archivo
        rng = random.Random(self.seed)
        indices = list(range(len(texts)))
        rng.shuffle(indices)

        cap = min(len(texts), self.max_llm_samples)
        teacher_labels: Dict[int, float] = {}
        counts = {STANCE_PRO: 0, STANCE_ANTI: 0, STANCE_NEUTRAL: 0}
        consecutive_errors = 0

        for step, idx in enumerate(indices[:cap], start=1):
            prompt = self.build_prompt(
                texts[idx],
                target,
                pro_definition=pro_def,
                anti_definition=anti_def,
            )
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

    def build_head_calibration_set(
        self,
        texts: List[str],
        teacher_labels: Dict[int, float],
        allowed_classes: Optional[set] = None,
    ) -> Tuple[List[str], List[int]]:
        """Conserva todas las muestras aleatorias del Teacher para calibrar la cabeza lineal al prior real."""
        rng = random.Random(self.seed)
        pairs: List[Tuple[str, int]] = []
        for idx, stance in teacher_labels.items():
            cls = STANCE_TO_LABEL[stance]
            if allowed_classes is None or cls in allowed_classes:
                pairs.append((texts[idx], cls))
        rng.shuffle(pairs)
        return [t for t, _ in pairs], [lbl for _, lbl in pairs]

    def _train_and_predict_student(
        self,
        train_texts: List[str],
        train_labels: List[int],
        remaining_texts: List[str],
        head_texts: Optional[List[str]] = None,
        head_labels: Optional[List[int]] = None,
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

            # Reajustamos solo la cabeza lineal con todas las muestras aleatorias del Teacher
            # para no desperdiciar ejemplos y respetar la proporcion real de clases del dataset
            if (
                head_texts
                and head_labels
                and len(head_texts) > len(train_texts)
                and len(set(head_labels)) >= 2
                and hasattr(model, "model_body")
                and hasattr(model, "model_head")
            ):
                head_embeddings = model.model_body.encode(
                    head_texts,
                    normalize_embeddings=getattr(model, "normalize_embeddings", False),
                    batch_size=256,
                    show_progress_bar=False,
                )
                model.model_head.fit(head_embeddings, head_labels)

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

        head_texts, head_labels = self.build_head_calibration_set(
            texts, teacher_labels, allowed_classes=distinct_classes
        )

        if status_cb:
            dist = Counter(train_labels)
            status_cb(
                22,
                f"Stage 2: Entrenando SetFit con {len(train_texts)} muestras balanceadas "
                f"(Pro: {dist[2]}, Anti: {dist[0]}, Neutral: {dist[1]}) y calibrando cabeza con {len(head_texts)}...",
            )

        remaining_texts = [texts[i] for i in remaining_indices]
        student_preds = self._train_and_predict_student(
            train_texts,
            train_labels,
            remaining_texts,
            head_texts=head_texts,
            head_labels=head_labels,
        )

        for idx, stance in zip(remaining_indices, student_preds):
            final_stances[idx] = stance

        if status_cb:
            status_cb(24, f"Stage 2: {len(remaining_indices)} opiniones restantes clasificadas con SetFit.")

        return final_stances
