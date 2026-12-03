from typing import Tuple, Dict, Set, List
import pandas as pd
from tqdm import tqdm
from datasketch import MinHash, MinHashLSH

# Entra un arreglo que contiene todas las opiniones, y sale un arreglo con las opiniones unicas y los minhash id para cada opinion
class MinHashDeduplicator:
    def __init__(self, threshold: float = 0.8, num_perm: int = 128, k_shingles: int = 5):
        self.threshold = threshold
        self.num_perm = num_perm
        self.k = k_shingles

    def get_shingles(self, text: str) -> Set[str]:
        text = text.lower().strip()
        if len(text) < self.k:
            return {text}
        return {text[i:i + self.k] for i in range(len(text) - self.k + 1)}

    def deduplicate(self, df: pd.DataFrame, text_col: str = 'full_text') -> Tuple[pd.DataFrame, Dict[int, List[int]], Dict]:
        lsh = MinHashLSH(threshold=self.threshold, num_perm=self.num_perm)
        minhashes = {}
        expand_map = {}

        print(f"\n[MinHash 1/2] Generando firmas matematicas para {len(df)} tweets...")
        for idx, text in tqdm(zip(df.index, df[text_col].astype(str)), total=len(df), desc="Firmas MinHash", unit="tweet"):
            m = MinHash(num_perm=self.num_perm)
            for s in self.get_shingles(text):
                m.update(s.encode('utf8'))
            minhashes[idx] = m

        print(f"\n[MinHash 2/2] Evaluando similitudes e insertando en LSH...")
        for idx, mh in tqdm(minhashes.items(), desc="Evaluando duplicados", unit="tweet"):
            result = lsh.query(mh)
            if result:
                expand_map[result[0]].append(idx)
            else:
                lsh.insert(idx, mh)
                expand_map[idx] = [idx]

        representative_indices = list(expand_map.keys())
        df_unique = df.loc[representative_indices].copy()

        total = len(df)
        unique = len(df_unique)
        removed = total - unique
        print(f" MinHash Finalizado: {total} tweets → {unique} uinicos ({removed} agrupados, threshold={self.threshold})\n")

        return df_unique, expand_map, minhashes
