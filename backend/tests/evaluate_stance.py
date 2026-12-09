import argparse
import json
import os
import random
import sys
import time
import zipfile
from collections import Counter
from typing import Any, Dict, List, Optional, Sequence, Tuple

import numpy as np
import pandas as pd

BACKEND_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if BACKEND_DIR not in sys.path:
    sys.path.insert(0, BACKEND_DIR)

from config import settings
from models.dataset_wrapper import TweetDataset
from services.llm_service import LLMService
from services.stance_detection_service import (
    STANCE_ANTI,
    STANCE_NEUTRAL,
    STANCE_PRO,
    StanceDetectionService,
)

#--------------------------------------------------------------------------------------------------#
#                                      Evaluate Stance (CLI)                                       #
#----Responsabilidad:------------------------------------------------------------------------------#
#    - Evaluar Accuracy, Macro-F1, F1 por clase y matriz de confusion de Stage 2                   #
#      (Teacher LLM, Student SetFit sobre no vistos y rendimiento global) contra un dataset real   #
#--------------------------------------------------------------------------------------------------#

CLASS_VALUES = [STANCE_ANTI, STANCE_NEUTRAL, STANCE_PRO]
CLASS_NAMES = {STANCE_ANTI: "Anti (0.0)", STANCE_NEUTRAL: "Neutral (1.0)", STANCE_PRO: "Pro (2.0)"}


def normalize_ground_truth(
    series: pd.Series,
    pro_values: Optional[Sequence[str]] = None,
    anti_values: Optional[Sequence[str]] = None,
) -> pd.Series:
    """Convierte etiquetas del CSV a escala canonica 2.0 (Pro), 1.0 (Neutral), 0.0 (Anti)."""
    if pro_values or anti_values:
        pro_set = {v.strip().lower() for v in (pro_values or [])}
        anti_set = {v.strip().lower() for v in (anti_values or [])}
        cleaned = series.astype(str).str.strip().str.lower()
        return pd.Series(
            np.select([cleaned.isin(pro_set), cleaned.isin(anti_set)], [STANCE_PRO, STANCE_ANTI], default=STANCE_NEUTRAL),
            index=series.index,
        )

    numeric = pd.to_numeric(series, errors="coerce")
    if numeric.notna().all():
        return pd.Series(
            np.select([numeric >= 1.5, numeric <= 0.5], [STANCE_PRO, STANCE_ANTI], default=STANCE_NEUTRAL),
            index=series.index,
        )

    cleaned = series.astype(str).str.strip().str.lower()
    is_pro = cleaned.isin({"2", "2.0", "pro", "favor", "in favor", "a favor", "believer", "support"})
    is_anti = cleaned.isin({"0", "0.0", "anti", "against", "contra", "en contra", "denier", "oppose"})
    return pd.Series(
        np.select([is_pro, is_anti], [STANCE_PRO, STANCE_ANTI], default=STANCE_NEUTRAL),
        index=series.index,
    )


def load_labeled_dataset(
    input_path: str,
    text_col: Optional[str] = None,
    stance_col: Optional[str] = None,
    pro_values: Optional[Sequence[str]] = None,
    anti_values: Optional[Sequence[str]] = None,
    binary_only: bool = False,
    deduplicate: bool = False,
    max_rows: Optional[int] = None,
    seed: int = 42,
) -> Tuple[List[str], List[float]]:
    """Carga un CSV o StanceTree_*.zip y devuelve listas limpias de (textos, posturas_reales)."""
    if input_path.lower().endswith(".zip"):
        with zipfile.ZipFile(input_path, "r") as zf:
            with zf.open("dataset_processed.csv") as f:
                df = pd.read_csv(f)
    else:
        df = pd.read_csv(input_path)

    wrapper = TweetDataset(df)
    resolved_text = text_col or wrapper.text_col
    resolved_stance = stance_col or wrapper.stance_col

    if not resolved_text or resolved_text not in df.columns:
        raise ValueError(f"Columna de texto no encontrada. Disponibles: {list(df.columns)}")
    if not resolved_stance or resolved_stance not in df.columns:
        raise ValueError(f"Columna de postura no encontrada. Disponibles: {list(df.columns)}")

    df = df.dropna(subset=[resolved_text, resolved_stance]).copy()
    df["full_text"] = df[resolved_text].astype(str).str.strip()
    df = df[df["full_text"].str.len() > 10].copy()
    df["true_stance"] = normalize_ground_truth(df[resolved_stance], pro_values, anti_values)

    if binary_only:
        df = df[df["true_stance"].isin([STANCE_PRO, STANCE_ANTI])].copy()

    df = df.reset_index(drop=True)

    if deduplicate:
        from services.deduplication_service import MinHashDeduplicator

        dedup = MinHashDeduplicator()
        df, _, _ = dedup.deduplicate(df, text_col="full_text")
        df = df.reset_index(drop=True)

    if max_rows and len(df) > max_rows:
        df = df.sample(n=max_rows, random_state=seed).reset_index(drop=True)

    return df["full_text"].tolist(), df["true_stance"].astype(float).tolist()


def compute_classification_metrics(y_true: Sequence[float], y_pred: Sequence[float]) -> Dict[str, Any]:
    """Calcula Accuracy, Precision/Recall/F1 por clase, Macro-F1 y matriz de confusion."""
    total = len(y_true)
    if total == 0:
        return {"count": 0, "accuracy": 0.0, "macro_f1": 0.0, "per_class": {}, "confusion_matrix": {}}

    correct = sum(1 for t, p in zip(y_true, y_pred) if t == p)
    accuracy = correct / total

    present_classes = [c for c in CLASS_VALUES if (c in y_true or c in y_pred)]
    per_class: Dict[str, Dict[str, Any]] = {}
    f1_scores: List[float] = []

    for cls in present_classes:
        tp = sum(1 for t, p in zip(y_true, y_pred) if t == cls and p == cls)
        fp = sum(1 for t, p in zip(y_true, y_pred) if t != cls and p == cls)
        fn = sum(1 for t, p in zip(y_true, y_pred) if t == cls and p != cls)
        support = sum(1 for t in y_true if t == cls)

        precision = tp / (tp + fp) if (tp + fp) > 0 else 0.0
        recall = tp / (tp + fn) if (tp + fn) > 0 else 0.0
        f1 = (2 * precision * recall / (precision + recall)) if (precision + recall) > 0 else 0.0

        per_class[CLASS_NAMES[cls]] = {
            "precision": round(precision, 4),
            "recall": round(recall, 4),
            "f1": round(f1, 4),
            "support": support,
        }
        if support > 0:
            f1_scores.append(f1)

    macro_f1 = sum(f1_scores) / len(f1_scores) if f1_scores else 0.0

    confusion: Dict[str, Dict[str, int]] = {}
    for true_cls in CLASS_VALUES:
        row_label = CLASS_NAMES[true_cls]
        confusion[row_label] = {
            CLASS_NAMES[pred_cls]: sum(1 for t, p in zip(y_true, y_pred) if t == true_cls and p == pred_cls)
            for pred_cls in CLASS_VALUES
        }

    return {
        "count": total,
        "accuracy": round(accuracy, 4),
        "macro_f1": round(macro_f1, 4),
        "per_class": per_class,
        "confusion_matrix": confusion,
    }


def collect_oracle_labels(
    true_stances: Sequence[float],
    target_per_class: int,
    max_samples: int,
    seed: int = 42,
) -> Dict[int, float]:
    """Simula un Teacher perfecto tomando etiquetas reales en orden aleatorio hasta la cuota."""
    rng = random.Random(seed)
    indices = list(range(len(true_stances)))
    rng.shuffle(indices)

    cap = min(len(true_stances), max_samples)
    oracle_labels: Dict[int, float] = {}
    counts = {STANCE_PRO: 0, STANCE_ANTI: 0, STANCE_NEUTRAL: 0}

    for idx in indices[:cap]:
        lbl = float(true_stances[idx])
        oracle_labels[idx] = lbl
        counts[lbl] = counts.get(lbl, 0) + 1
        if counts[STANCE_PRO] >= target_per_class and counts[STANCE_ANTI] >= target_per_class:
            break

    return oracle_labels


def evaluate_stance_pipeline(
    texts: List[str],
    true_stances: List[float],
    target: str,
    service: StanceDetectionService,
    oracle_teacher: bool = False,
    verbose: bool = True,
) -> Tuple[Dict[str, Any], pd.DataFrame]:
    """Ejecuta Teacher + Student midiendo metricas y tiempos por separado."""
    def log_progress(progress: int, msg: str):
        if verbose:
            print(f"[{progress}%] {msg}")

    t0 = time.perf_counter()
    if oracle_teacher:
        teacher_labels = collect_oracle_labels(
            true_stances,
            target_per_class=service.target_per_class,
            max_samples=service.max_llm_samples,
            seed=service.seed,
        )
    else:
        if not service.llm.is_available():
            raise RuntimeError("Ollama/LLM no disponible. Usa --oracle-teacher o levanta Ollama.")
        teacher_labels = service.collect_teacher_labels(texts, target=target, status_cb=log_progress)
    teacher_seconds = time.perf_counter() - t0

    teacher_indices = sorted(teacher_labels.keys())
    teacher_true = [true_stances[i] for i in teacher_indices]
    teacher_pred = [teacher_labels[i] for i in teacher_indices]
    teacher_metrics = compute_classification_metrics(teacher_true, teacher_pred)

    final_preds = [STANCE_NEUTRAL] * len(texts)
    sources = ["teacher"] * len(texts)
    for idx, stance in teacher_labels.items():
        final_preds[idx] = stance

    remaining_indices = [i for i in range(len(texts)) if i not in teacher_labels]
    student_seconds = 0.0
    train_size = 0
    head_size = 0
    student_metrics: Dict[str, Any] = {"count": 0, "accuracy": None, "macro_f1": None, "per_class": {}, "confusion_matrix": {}}

    if remaining_indices:
        t1 = time.perf_counter()
        train_texts, train_labels = service.build_balanced_training_set(texts, teacher_labels)
        train_size = len(train_texts)
        distinct_classes = set(train_labels)
        if len(distinct_classes) < 2:
            dominant = Counter(teacher_labels.values()).most_common(1)[0][0]
            student_preds = [dominant] * len(remaining_indices)
        else:
            head_texts, head_labels = service.build_head_calibration_set(
                texts, teacher_labels, allowed_classes=distinct_classes
            )
            head_size = len(head_texts)
            if verbose:
                dist = Counter(train_labels)
                print(
                    f"[SetFit] Entrenando encoder con {train_size} muestras balanceadas "
                    f"(Pro: {dist[2]}, Anti: {dist[0]}, Neutral: {dist[1]}), "
                    f"calibrando cabeza con {head_size}..."
                )
            remaining_texts = [texts[i] for i in remaining_indices]
            student_preds = service._train_and_predict_student(
                train_texts,
                train_labels,
                remaining_texts,
                head_texts=head_texts,
                head_labels=head_labels,
            )
        student_seconds = time.perf_counter() - t1

        for idx, pred in zip(remaining_indices, student_preds):
            final_preds[idx] = pred
            sources[idx] = "student"

        student_true = [true_stances[i] for i in remaining_indices]
        student_metrics = compute_classification_metrics(student_true, student_preds)

    overall_metrics = compute_classification_metrics(true_stances, final_preds)

    pro_def, anti_def = getattr(service, "last_stance_definitions", ("", ""))
    report = {
        "config": {
            "target": target,
            "oracle_teacher": oracle_teacher,
            "ollama_model": None if oracle_teacher else service.llm.ollama_model,
            "auto_define_stances": False if oracle_teacher else service.auto_define_stances,
            "inferred_rubric": {"pro": pro_def, "anti": anti_def} if (pro_def and anti_def) else None,
            "setfit_model": service.setfit_model_name,
            "target_per_class": service.target_per_class,
            "max_llm_samples": service.max_llm_samples,
            "num_iterations": service.num_iterations,
            "num_epochs": service.num_epochs,
            "batch_size": service.batch_size,
            "seed": service.seed,
            "total_opinions": len(texts),
            "teacher_labeled_count": len(teacher_labels),
            "balanced_train_count": train_size,
            "head_calibration_count": head_size,
            "student_predicted_count": len(remaining_indices),
        },
        "timing_seconds": {
            "teacher": round(teacher_seconds, 2),
            "student_train_and_predict": round(student_seconds, 2),
            "total": round(teacher_seconds + student_seconds, 2),
        },
        "teacher_metrics": teacher_metrics,
        "student_unseen_metrics": student_metrics,
        "overall_metrics": overall_metrics,
    }

    predictions_df = pd.DataFrame({
        "text": texts,
        "true_stance": true_stances,
        "pred_stance": final_preds,
        "correct": [t == p for t, p in zip(true_stances, final_preds)],
        "source": sources,
    })
    return report, predictions_df


def print_report(report: Dict[str, Any]):
    cfg = report["config"]
    tm = report["timing_seconds"]

    print("\n" + "=" * 72)
    print("EVALUACION DE DETECCION AUTOMATICA DE POSTURA (STAGE 2)")
    print("=" * 72)
    teacher_desc = "ORACLE (etiquetas reales)" if cfg["oracle_teacher"] else f"LLM ({cfg['ollama_model']})"
    print(f"Tema: {cfg['target']} | Total opiniones: {cfg['total_opinions']}")
    rubric = cfg.get("inferred_rubric")
    if rubric:
        print(f"Rubrica inferida -> PRO: {rubric['pro']} | ANTI: {rubric['anti']}")
    print(f"Teacher: {teacher_desc} -> {cfg['teacher_labeled_count']} clasificadas ({tm['teacher']}s)")
    print(
        f"Student: {cfg['setfit_model']} -> encoder balanceado con {cfg['balanced_train_count']}, "
        f"cabeza calibrada con {cfg.get('head_calibration_count', cfg['balanced_train_count'])}, "
        f"predijo {cfg['student_predicted_count']} ({tm['student_train_and_predict']}s)"
    )

    for title, block in [
        ("1. TEACHER (muestras clasificadas por el LLM)", report["teacher_metrics"]),
        ("2. STUDENT / SETFIT (opiniones NO vistas por el LLM)", report["student_unseen_metrics"]),
        ("3. SISTEMA COMPLETO (Teacher + Student)", report["overall_metrics"]),
    ]:
        print("\n" + "-" * 72)
        print(title)
        if not block or block.get("count", 0) == 0:
            print("  (Sin muestras en este bloque)")
            continue
        print(f"  Muestras: {block['count']} | Accuracy: {block['accuracy']:.2%} | Macro-F1: {block['macro_f1']:.4f}")
        for cls_name, stats in block["per_class"].items():
            print(
                f"    - {cls_name:<14} P={stats['precision']:.3f}  R={stats['recall']:.3f}  "
                f"F1={stats['f1']:.3f}  (n={stats['support']})"
            )

    cm = report["overall_metrics"].get("confusion_matrix", {})
    if cm:
        print("\nMatriz de confusion global (filas = Real, columnas = Predicho):")
        cols = [CLASS_NAMES[c] for c in CLASS_VALUES]
        header = "Real \\ Pred"
        print(f"  {header:<16}" + "".join(f"{c:>15}" for c in cols))
        for r in cols:
            vals = "".join(f"{cm[r][c]:>15}" for c in cols)
            print(f"  {r:<16}{vals}")
    print("=" * 72 + "\n")


def parse_args(argv: Optional[Sequence[str]] = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Evalua la accuracy y F1 de la deteccion automatica de postura (Teacher LLM + Student SetFit)."
    )
    parser.add_argument("--input", required=True, help="Ruta a un archivo .csv o StanceTree_*.zip con etiquetas reales.")
    parser.add_argument("--target", required=True, help="Tema de debate para el prompt del LLM (ej. 'Climate change').")
    parser.add_argument("--text-col", default=None, help="Columna de texto (por defecto autodetecta).")
    parser.add_argument("--stance-col", default=None, help="Columna de postura real (por defecto autodetecta).")
    parser.add_argument("--pro-values", default=None, help="Valores Pro separados por coma (ej. '2.0,Pro,favor').")
    parser.add_argument("--anti-values", default=None, help="Valores Anti separados por coma (ej. '0.0,Anti,against').")
    parser.add_argument("--binary-only", action="store_true", help="Descarta filas Neutral del dataset de prueba.")
    parser.add_argument("--deduplicate", action="store_true", help="Aplica deduplicacion MinHash antes de evaluar.")
    parser.add_argument("--max-rows", type=int, default=None, help="Limita el dataset a N filas aleatorias.")

    # Parametros del Teacher (LLM)
    parser.add_argument("--ollama-model", default=settings.OLLAMA_MODEL, help="Modelo en Ollama (ej. gemma:2b, gemma4:e4b).")
    parser.add_argument("--ollama-host", default=settings.OLLAMA_HOST, help="URL de Ollama.")
    parser.add_argument("--target-per-class", type=int, default=settings.STANCE_TARGET_PER_CLASS, help="Cuota minima Pro/Anti y tope balanceado por clase (default: 150).")
    parser.add_argument("--max-llm-samples", type=int, default=settings.STANCE_MAX_LLM_SAMPLES, help="Tope maximo de opiniones revisadas por el LLM (default: 1500).")
    parser.add_argument("--no-auto-rubric", action="store_true", help="Desactiva la inferencia automatica de definiciones PRO/ANTI antes de clasificar.")
    parser.add_argument("--oracle-teacher", action="store_true", help="Usa etiquetas reales como Teacher para medir el techo de SetFit.")

    # Parametros del Student (SetFit)
    parser.add_argument("--setfit-model", default=settings.STANCE_SETFIT_MODEL, help="Modelo base de embeddings para SetFit.")
    parser.add_argument("--num-iterations", type=int, default=10, help="Iteraciones de pares contrastivos en SetFit (default: 10).")
    parser.add_argument("--num-epochs", type=int, default=1, help="Epocas de entrenamiento de SetFit (default: 1).")
    parser.add_argument("--batch-size", type=int, default=16, help="Tamano de batch en SetFit (default: 16).")

    # Reproducibilidad y exportacion
    parser.add_argument("--seed", type=int, default=42, help="Semilla aleatoria (default: 42).")
    parser.add_argument("--output-json", default=None, help="Guarda el reporte completo en JSON.")
    parser.add_argument("--save-predictions", default=None, help="Guarda CSV con predicciones y aciertos fila por fila.")
    return parser.parse_args(argv)


def main(argv: Optional[Sequence[str]] = None):
    args = parse_args(argv)
    pro_vals = [v.strip() for v in args.pro_values.split(",")] if args.pro_values else None
    anti_vals = [v.strip() for v in args.anti_values.split(",")] if args.anti_values else None

    texts, true_stances = load_labeled_dataset(
        input_path=args.input,
        text_col=args.text_col,
        stance_col=args.stance_col,
        pro_values=pro_vals,
        anti_values=anti_vals,
        binary_only=args.binary_only,
        deduplicate=args.deduplicate,
        max_rows=args.max_rows,
        seed=args.seed,
    )

    llm = LLMService(ollama_host=args.ollama_host, ollama_model=args.ollama_model)
    service = StanceDetectionService(
        llm_service=llm,
        target_per_class=args.target_per_class,
        max_llm_samples=args.max_llm_samples,
        setfit_model_name=args.setfit_model,
        num_iterations=args.num_iterations,
        num_epochs=args.num_epochs,
        batch_size=args.batch_size,
        seed=args.seed,
        auto_define_stances=not args.no_auto_rubric,
    )

    report, predictions_df = evaluate_stance_pipeline(
        texts=texts,
        true_stances=true_stances,
        target=args.target,
        service=service,
        oracle_teacher=args.oracle_teacher,
        verbose=True,
    )
    print_report(report)

    if args.output_json:
        with open(args.output_json, "w", encoding="utf-8") as f:
            json.dump(report, f, indent=2, ensure_ascii=False)
        print(f"Reporte guardado en: {args.output_json}")

    if args.save_predictions:
        predictions_df.to_csv(args.save_predictions, index=False)
        print(f"Predicciones guardadas en: {args.save_predictions}")


if __name__ == "__main__":
    main()
