import datetime
import numpy as np
from typing import List, Tuple

class TimelineEngine:
    # Entra un arreglo con las fechas de los tweets, y este se divide en 21 cortes 
    # Retorna un arreglo que contiene tres arreglos, (las fechas de corte, nombres, y densidades)

    @staticmethod
    def compute_bins(
        valid_timestamps: np.ndarray,
        num_bins: int = 21,
        is_formatted_date: bool = True
    ) -> Tuple[List[float], List[str], List[float]]:
        if len(valid_timestamps) == 0:
            return [], [], []

        ts_arr = np.asarray(valid_timestamps, dtype=float)
        bin_thresholds = np.percentile(ts_arr, np.linspace(0, 100, num_bins)).tolist()

        # Densidad de actividad
        durations = [max(1.0, float(bin_thresholds[i + 1] - bin_thresholds[i])) for i in range(num_bins - 1)]
        raw_densities = [1.0 / dur for dur in durations]
        max_dens = max(raw_densities)
        densities = [d / max_dens for d in raw_densities]

        # Etiquetas
        timeline_labels = [
            f"Index {int(ts)}" if not is_formatted_date
            else datetime.datetime.fromtimestamp(ts / 1000.0, datetime.timezone.utc).strftime('%Y-%m-%d %H:%M')
            for ts in bin_thresholds
        ]

        return bin_thresholds, timeline_labels, densities

timeline_engine = TimelineEngine()
