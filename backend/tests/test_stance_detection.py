import importlib.util
import json
import os
import sys
import types
import unittest
from collections import Counter

import pandas as pd

# Agregamos backend/ al path para importar los modulos igual que uvicorn
BACKEND_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if BACKEND_DIR not in sys.path:
    sys.path.insert(0, BACKEND_DIR)


def _install_local_stubs_if_missing():
    """Permite correr los tests unitarios localmente sin dependencias del servidor GPU/ES."""
    if importlib.util.find_spec("pydantic_settings") is None:
        from pydantic import BaseModel

        stub = types.ModuleType("pydantic_settings")
        stub.BaseSettings = BaseModel
        sys.modules["pydantic_settings"] = stub

    for mod_name, attrs in [
        ("datasketch", {"MinHash": object, "MinHashLSH": object}),
        ("tqdm", {"tqdm": lambda it, **kwargs: it}),
        ("elasticsearch", {"Elasticsearch": object, "__path__": []}),
        ("elasticsearch.helpers", {"bulk": lambda *args, **kwargs: None}),
    ]:
        if mod_name in sys.modules:
            continue
        try:
            exists = importlib.util.find_spec(mod_name) is not None
        except ModuleNotFoundError:
            exists = False
        if not exists:
            stub = types.ModuleType(mod_name)
            for k, v in attrs.items():
                setattr(stub, k, v)
            sys.modules[mod_name] = stub


_install_local_stubs_if_missing()

from pipeline.context import PipelineContext
from pipeline.stage2_stance_detection import Stage2StanceDetection
from services.stance_detection_service import (
    STANCE_ANTI,
    STANCE_NEUTRAL,
    STANCE_PRO,
    StanceDetectionService,
    parse_stance_definitions,
)


class FakeLLMService:
    """Simula respuestas del LLM segun palabras clave en la opinion."""

    def __init__(self, available: bool = True):
        self.available = available
        self.calls = 0

    def is_available(self) -> bool:
        return self.available

    def call(self, instruction: str, max_tokens: int = 8, temperature: float = 0.0) -> str:
        self.calls += 1
        # Extraemos la linea de Opinion para evitar coincidir con el texto del prompt
        opinion_line = ""
        for line in instruction.splitlines():
            if line.startswith("Opinion:"):
                opinion_line = line.lower()
                break
        if "tag_pro" in opinion_line:
            return "PRO"
        if "tag_anti" in opinion_line:
            return "ANTI"
        return "NEUTRAL"


class TestStanceDetectionService(unittest.TestCase):

    def test_parse_llm_label_variants(self):
        svc = StanceDetectionService(llm_service=FakeLLMService())
        self.assertEqual(svc.parse_llm_label("PRO"), STANCE_PRO)
        self.assertEqual(svc.parse_llm_label("  pro. "), STANCE_PRO)
        self.assertEqual(svc.parse_llm_label("The stance is in favor"), STANCE_PRO)
        self.assertEqual(svc.parse_llm_label("ANTI"), STANCE_ANTI)
        self.assertEqual(svc.parse_llm_label("en contra del tema"), STANCE_ANTI)
        self.assertEqual(svc.parse_llm_label("NEUTRAL"), STANCE_NEUTRAL)
        self.assertEqual(svc.parse_llm_label(""), STANCE_NEUTRAL)

    def test_build_prompt_disambiguates_stance_from_negative_sentiment(self):
        svc = StanceDetectionService(llm_service=FakeLLMService())
        prompt = svc.build_prompt("Rising seas threaten coastal cities!", "climate change")
        self.assertIn("Do not confuse negative emotion or concern", prompt)
        self.assertIn('Opinion: "Rising seas threaten coastal cities!"', prompt)
        self.assertNotIn("factual", prompt.lower())

    def test_auto_stance_rubric_parsing_and_injection(self):
        # 1. Parser de JSON limpio, con markdown, truncado y fallback invalido
        self.assertEqual(
            parse_stance_definitions(
                '```json\n{"pro_definition": "Affirms climate change is real", "anti_definition": "Denies climate change"}\n```'
            ),
            ("Affirms climate change is real", "Denies climate change"),
        )
        self.assertEqual(
            parse_stance_definitions(
                '{"pro_definition": "Supports vaccination campaigns", "anti_definition": "Opposes vaccine mandates"'
            ),
            ("Supports vaccination campaigns", "Opposes vaccine mandates"),
        )
        self.assertEqual(parse_stance_definitions("not valid json"), ("", ""))

        # 2. Integracion en collect_teacher_labels: 1 llamada para rubrica + inyeccion en cada prompt
        class RubricAndStanceLLM:
            def __init__(self):
                self.rubric_calls = 0
                self.classify_prompts = []

            def is_available(self):
                return True

            def call(self, instruction, max_tokens=8, temperature=0.0):
                if "pro_definition" in instruction:
                    self.rubric_calls += 1
                    return '{"pro_definition": "Believes climate change is real and urgent", "anti_definition": "Denies climate change or calls it a hoax"}'
                self.classify_prompts.append(instruction)
                return "PRO" if "tag_pro" in instruction.lower() else "ANTI"

        llm = RubricAndStanceLLM()
        svc = StanceDetectionService(
            llm_service=llm,
            target_per_class=2,
            max_llm_samples=10,
            seed=42,
            auto_define_stances=True,
        )
        texts = ["Ice melts tag_pro", "Act now tag_pro", "Total hoax tag_anti", "Fake crisis tag_anti"]
        labels = svc.collect_teacher_labels(texts, target="climate change")

        self.assertEqual(llm.rubric_calls, 1)
        self.assertEqual(
            svc.last_stance_definitions,
            ("Believes climate change is real and urgent", "Denies climate change or calls it a hoax"),
        )
        self.assertEqual(len(labels), 4)
        self.assertTrue(all("Believes climate change is real and urgent" in p for p in llm.classify_prompts))
        self.assertTrue(all("Denies climate change or calls it a hoax" in p for p in llm.classify_prompts))

    def test_stops_once_150_pro_and_150_anti_reached_ignoring_neutral_quota(self):
        # Dataset desbalanceado en neutrales: 400 Pro, 400 Anti, solo 20 Neutral
        texts = (
            [f"Opinion {i} tag_pro" for i in range(400)]
            + [f"Opinion {i} tag_anti" for i in range(400)]
            + [f"Opinion {i} neutral_info" for i in range(20)]
        )
        llm = FakeLLMService()
        svc = StanceDetectionService(
            llm_service=llm,
            target_per_class=150,
            max_llm_samples=1500,
            seed=42,
        )

        labels = svc.collect_teacher_labels(texts, target="Nuclear energy")
        counts = Counter(labels.values())

        self.assertGreaterEqual(counts[STANCE_PRO], 150)
        self.assertGreaterEqual(counts[STANCE_ANTI], 150)
        # No debio recorrer los 820 textos buscando 150 neutrales
        self.assertLess(llm.calls, 450)

    def test_respects_max_llm_samples_safety_cap_on_skewed_dataset(self):
        # 99% Pro y solo 10 Anti en 2000 textos: debe frenar en max_llm_samples=1500
        texts = [f"Opinion {i} tag_pro" for i in range(1990)] + [f"Opinion {i} tag_anti" for i in range(10)]
        llm = FakeLLMService()
        svc = StanceDetectionService(
            llm_service=llm,
            target_per_class=150,
            max_llm_samples=1500,
            seed=42,
            auto_define_stances=False,
        )

        labels = svc.collect_teacher_labels(texts, target="Climate change")
        self.assertEqual(llm.calls, 1500)
        self.assertEqual(len(labels), 1500)

    def test_balanced_training_set_caps_every_class_at_target(self):
        # Simulamos 420 Pro, 150 Anti y 190 Neutral etiquetados por el Teacher
        texts = [f"text_{i}" for i in range(760)]
        teacher_labels = {}
        for i in range(420):
            teacher_labels[i] = STANCE_PRO
        for i in range(420, 570):
            teacher_labels[i] = STANCE_ANTI
        for i in range(570, 760):
            teacher_labels[i] = STANCE_NEUTRAL

        svc = StanceDetectionService(llm_service=FakeLLMService(), target_per_class=150, seed=42)
        train_texts, train_labels = svc.build_balanced_training_set(texts, teacher_labels)
        dist = Counter(train_labels)

        self.assertEqual(dist[2], 150)  # Pro recortado a 150
        self.assertEqual(dist[0], 150)  # Anti en 150
        self.assertEqual(dist[1], 150)  # Neutral recortado a 150
        self.assertEqual(len(train_texts), 450)

    def test_head_calibration_set_preserves_empirical_prior_and_excludes_rare_classes(self):
        # Dataset desbalanceado: 420 Pro, 150 Anti y solo 3 Neutral (< MIN_CLASS_EXAMPLES)
        texts = [f"text_{i}" for i in range(573)]
        teacher_labels = {}
        for i in range(420):
            teacher_labels[i] = STANCE_PRO
        for i in range(420, 570):
            teacher_labels[i] = STANCE_ANTI
        for i in range(570, 573):
            teacher_labels[i] = STANCE_NEUTRAL

        svc = StanceDetectionService(llm_service=FakeLLMService(), target_per_class=150, seed=42)
        train_texts, train_labels = svc.build_balanced_training_set(texts, teacher_labels)
        head_texts, head_labels = svc.build_head_calibration_set(
            texts, teacher_labels, allowed_classes=set(train_labels)
        )

        # Encoder balanceado (150 Pro + 150 Anti), cabeza calibrada con todas las muestras validas (420 Pro + 150 Anti)
        self.assertEqual(len(train_texts), 300)
        head_dist = Counter(head_labels)
        self.assertEqual(head_dist[2], 420)
        self.assertEqual(head_dist[0], 150)
        self.assertEqual(head_dist[1], 0)
        self.assertEqual(len(head_texts), 570)

    def test_predict_stances_preserves_teacher_labels_and_runs_student_only_on_unseen(self):
        texts = [f"Opinion {i} tag_pro" for i in range(25)] + [f"Opinion {i} tag_anti" for i in range(25)]
        llm = FakeLLMService()
        svc = StanceDetectionService(
            llm_service=llm,
            target_per_class=10,
            max_llm_samples=40,
            seed=7,
            auto_define_stances=False,
        )

        captured = {}

        def fake_student(train_texts, train_labels, remaining_texts, head_texts=None, head_labels=None):
            captured["train_count"] = len(train_texts)
            captured["head_count"] = len(head_texts or [])
            captured["remaining_count"] = len(remaining_texts)
            return [STANCE_PRO if "tag_pro" in t else STANCE_ANTI for t in remaining_texts]

        svc._train_and_predict_student = fake_student
        result = svc.predict_stances(texts, target="Solar power")

        self.assertEqual(len(result), 50)
        # El entrenamiento balanceado tiene exactamente 10 Pro + 10 Anti = 20
        self.assertEqual(captured["train_count"], 20)
        # La calibracion de cabeza recibe todas las muestras etiquetadas por el Teacher
        self.assertEqual(captured["head_count"], llm.calls)
        # Solo se predijeron las opiniones no vistas por el LLM
        self.assertEqual(captured["remaining_count"], 50 - llm.calls)
        self.assertEqual(result[:25], [STANCE_PRO] * 25)
        self.assertEqual(result[25:], [STANCE_ANTI] * 25)

    def test_small_dataset_skips_student_when_fully_labeled_by_llm(self):
        texts = [f"Opinion {i} tag_pro" for i in range(15)] + [f"Opinion {i} tag_anti" for i in range(15)]
        llm = FakeLLMService()
        svc = StanceDetectionService(
            llm_service=llm,
            target_per_class=150,
            max_llm_samples=1500,
            seed=1,
            auto_define_stances=False,
        )

        def fail_if_called(*args, **kwargs):
            raise AssertionError("No deberia entrenar SetFit si el LLM ya etiqueto todo el dataset")

        svc._train_and_predict_student = fail_if_called
        result = svc.predict_stances(texts, target="AI regulation")

        self.assertEqual(llm.calls, 30)
        self.assertEqual(result[:15], [STANCE_PRO] * 15)
        self.assertEqual(result[15:], [STANCE_ANTI] * 15)

    def test_stage2_expands_predicted_stances_and_injects_tokens(self):
        # 4 filas totales, 2 unicas (idx 0 representa [0, 2] y idx 1 representa [1, 3])
        df = pd.DataFrame({
            "full_text": [
                "Me encanta esta politica tag_pro",
                "Estoy totalmente en contra tag_anti",
                "Me encanta esta politica tag_pro (duplicado)",
                "Estoy totalmente en contra tag_anti (duplicado)",
            ]
        })
        df_unique = df.loc[[0, 1]].copy()
        expand_map = {0: [0, 2], 1: [1, 3]}

        ctx = PipelineContext(
            task_id="test-123",
            user_id="u1",
            file_path="dummy.csv",
            mapping_config=json.dumps({"textColumn": "full_text", "stanceColumn": None, "stanceTarget": "Reforma"}),
            df=df,
            df_unique=df_unique,
            expand_map=expand_map,
        )

        detector = StanceDetectionService(llm_service=FakeLLMService(), target_per_class=10, max_llm_samples=50)
        stage2 = Stage2StanceDetection(stance_detector=detector)
        out = stage2.execute(ctx)

        self.assertTrue(out.has_stance)
        self.assertEqual(out.stance_col, "stance_t")
        # Verifica propagacion a los duplicados en ctx.df
        self.assertEqual(out.df["stance_t"].tolist(), [STANCE_PRO, STANCE_ANTI, STANCE_PRO, STANCE_ANTI])
        # Verifica inyeccion semantica solo en ctx.df_unique
        self.assertTrue(out.df_unique.loc[0, "full_text"].endswith(" Stance_Pro"))
        self.assertTrue(out.df_unique.loc[1, "full_text"].endswith(" Stance_Anti"))
        self.assertFalse(out.df.loc[0, "full_text"].endswith(" Stance_Pro"))

    def test_evaluate_stance_script_metrics_and_oracle_mode(self):
        import tempfile
        from tests.evaluate_stance import (
            compute_classification_metrics,
            evaluate_stance_pipeline,
            load_labeled_dataset,
        )

        # Creamos un CSV temporal con etiquetas reales de texto ("favor" / "contra")
        rows = (
            [("Opinion positiva numero " + str(i) + " tag_pro", "favor") for i in range(25)]
            + [("Opinion negativa numero " + str(i) + " tag_anti", "contra") for i in range(25)]
        )
        with tempfile.NamedTemporaryFile("w", suffix=".csv", delete=False) as tmp:
            pd.DataFrame(rows, columns=["comentario", "postura"]).to_csv(tmp.name, index=False)
            tmp_path = tmp.name

        try:
            texts, y_true = load_labeled_dataset(
                tmp_path,
                text_col="comentario",
                stance_col="postura",
                pro_values=["favor"],
                anti_values=["contra"],
            )
            self.assertEqual(len(texts), 50)
            self.assertEqual(y_true[:25], [STANCE_PRO] * 25)
            self.assertEqual(y_true[25:], [STANCE_ANTI] * 25)

            svc = StanceDetectionService(llm_service=FakeLLMService(), target_per_class=10, max_llm_samples=35, seed=42)
            svc._train_and_predict_student = lambda tr_x, tr_y, rem_x, **kwargs: [
                STANCE_PRO if "tag_pro" in t else STANCE_ANTI for t in rem_x
            ]

            report, preds_df = evaluate_stance_pipeline(
                texts=texts,
                true_stances=y_true,
                target="Energia",
                service=svc,
                oracle_teacher=True,
                verbose=False,
            )

            self.assertEqual(report["overall_metrics"]["accuracy"], 1.0)
            self.assertEqual(report["overall_metrics"]["macro_f1"], 1.0)
            self.assertEqual(report["student_unseen_metrics"]["accuracy"], 1.0)
            self.assertGreater(report["config"]["student_predicted_count"], 0)
            self.assertEqual(len(preds_df), 50)

            # Verificamos calculo de metricas con un error deliberado
            m = compute_classification_metrics([STANCE_PRO, STANCE_ANTI], [STANCE_PRO, STANCE_PRO])
            self.assertEqual(m["accuracy"], 0.5)
        finally:
            os.remove(tmp_path)

    def test_stage4_prompts_json_parsing_and_llm_options(self):
        from pipeline.stage4_argument_synthesis import Stage4ArgumentSynthesis, parse_synthesized_argument
        from services.llm_service import LLMService

        # 1. Opciones afinadas de Ollama para Gemma
        llm_gemma = LLMService(provider="ollama", ollama_model="gemma3:4b")
        opts = llm_gemma.build_ollama_options(max_tokens=260, temperature=0.1, stop=["<end_of_turn>"])
        self.assertEqual(opts["temperature"], 0.1)
        self.assertEqual(opts["top_p"], 0.9)
        self.assertEqual(opts["repeat_penalty"], 1.2)
        self.assertEqual(opts["seed"], 42)

        # 2. Parser JSON limpio, con bloques markdown, truncado y texto plano
        self.assertEqual(
            parse_synthesized_argument('```json\n{"global_argument": "Clean passive arg.", "comments": "ok"}\n```'),
            "Clean passive arg.",
        )
        self.assertEqual(
            parse_synthesized_argument('{"global_argument": "Truncated JSON arg.", "comments": "cut'),
            "Truncated JSON arg.",
        )
        self.assertEqual(parse_synthesized_argument("Plain fallback summary."), "Plain fallback summary.")

        # 3. Prompts diferenciados por postura en Stage 4
        class FakeSynthLLM:
            def __init__(self):
                self.prompts = []

            def is_available(self):
                return True

            def call(self, instruction, max_tokens=260, temperature=0.1):
                self.prompts.append(instruction)
                return '{"global_argument": "Synthesized passive argument.", "comments": "ok"}'

        fake_llm = FakeSynthLLM()
        stage4 = Stage4ArgumentSynthesis(llm_service=fake_llm)
        ctx = PipelineContext(
            task_id="t1",
            user_id="u1",
            file_path="dummy.csv",
            title="Energy Policy",
            args_rows=[
                {"topic": 0, "op1": "A", "op2": "B", "op3": "C", "stance": "favor", "argument_gemma": ""},
                {"topic": 1, "op1": "D", "op2": "E", "op3": "F", "stance": "anti", "argument_gemma": ""},
                {"topic": 2, "op1": "G", "op2": "H", "op3": "I", "stance": "neutral", "argument_gemma": ""},
            ],
        )
        stage4.execute(ctx)

        self.assertEqual(len(fake_llm.prompts), 3)
        self.assertIn("favorable perspective", fake_llm.prompts[0])
        self.assertIn("opposing or critical perspective", fake_llm.prompts[1])
        self.assertIn("central tension and both perspectives", fake_llm.prompts[2])
        self.assertTrue(all(r["argument_gemma"] == "Synthesized passive argument." for r in ctx.args_rows))

    def test_stage3_diverse_opinions_and_adaptive_min_df(self):
        import numpy as np
        from pipeline.stage3_topic_modeling import compute_adaptive_min_df, select_diverse_opinions

        # 1. min_df adaptativo segun tamano del dataset
        self.assertEqual(compute_adaptive_min_df(40), 2)
        self.assertEqual(compute_adaptive_min_df(500), 5)
        self.assertEqual(compute_adaptive_min_df(50000), 10)

        # 2. Seleccion diversa descarta casi duplicados y limpia Stance_Pro / Stance_Anti
        docs = [
            "Solar power reduces carbon emissions rapidly Stance_Pro",
            "Solar power reduces carbon emissions quickly Stance_Pro",  # Muy similar al 0 -> debe saltearse
            "Wind turbines generate affordable rural jobs Stance_Pro",
            "Battery storage stabilizes clean energy grids Stance_Pro",
        ]
        embs = np.array([
            [1.0, 0.0],
            [0.99, 0.05],
            [0.90, 0.10],
            [0.85, 0.20],
        ], dtype=float)
        topic_emb = np.array([1.0, 0.0], dtype=float)

        selected = select_diverse_opinions(docs, embs, topic_emb, n_docs=3, max_similarity=0.3)
        self.assertEqual(len(selected), 3)
        self.assertEqual(selected[0], "Solar power reduces carbon emissions rapidly")
        self.assertEqual(selected[1], "Wind turbines generate affordable rural jobs")
        self.assertEqual(selected[2], "Battery storage stabilizes clean energy grids")


if __name__ == "__main__":
    unittest.main()
