import ast
import collections
from typing import Dict, List, Any, Tuple, Optional
import pandas as pd
import networkx as nx

from models.archive import StanceTreeArchive
from models.dataset_wrapper import TweetDataset


def _clean_arg(val) -> str:
    if pd.isna(val):
        return ""
    text = str(val)
    return "" if text.lower() == "nan" else text


def _child_id(node: Dict[str, Any], key: str) -> Optional[int]:
    val = node.get(key)
    return int(val) if pd.notna(val) else None


def _leaf_opinions(leaf: Dict[str, Any]) -> Dict[str, Optional[str]]:
    return {
        key: str(leaf[key]) if pd.notna(leaf.get(key)) else None
        for key in ("op1", "op2", "op3")
    }


def _load_tree_tables(zip_path: str) -> Tuple[Dict[int, Dict[str, Any]], Dict[int, Dict[str, Any]]]:
    with StanceTreeArchive(zip_path) as archive:
        nodes_df = archive.get_hierarchy_df()
        leaves_df = archive.get_arguments_df()
    nodes_data = nodes_df.set_index("Parent_ID").to_dict(orient="index")
    leaves_data = leaves_df.set_index("topic").to_dict(orient="index")
    return nodes_data, leaves_data


def _build_node_names(nodes_data: Dict[int, Dict[str, Any]]) -> Dict[int, str]:
    names = {int(pid): str(node.get("Parent_Name", "")) for pid, node in nodes_data.items()}
    for node in nodes_data.values():
        for id_key, name_key in (("Child_Left_ID", "Child_Left_Name"), ("Child_Right_ID", "Child_Right_Name")):
            cid = _child_id(node, id_key)
            if cid is not None and pd.notna(node.get(name_key)):
                names[cid] = str(node[name_key])
    return names


class TreeLayoutService:
    #-----------------------------------------------------------------------#
    #                          Tree Layout Service                          #
    #----Responsabilidad:---------------------------------------------------#
    #    - Calcular coordenadas 2D del arbol y aristas para el frontend     #
    #    - Recorrer jerarquia de nodos (padres, hijos y hojas descendientes)#
    #    - Armar detalles y lista de opiniones de cada nodo                 #
    #-----------------------------------------------------------------------#

    @staticmethod
    def get_descendant_leaves(nodes_data: Dict, root_id: int, leaf_topics: Optional[set] = None) -> List[int]:
        """Recorre el árbol jerárquico con DFS y retorna todos los IDs de tópicos hoja descendientes."""
        descendants = []
        stack = [root_id]
        visited = set()

        while stack:
            current = stack.pop()
            if current in visited:
                continue
            visited.add(current)

            is_leaf = (leaf_topics is not None and current in leaf_topics) or current not in nodes_data
            if is_leaf:
                descendants.append(current)
                continue

            node = nodes_data[current]
            for key in ("Child_Right_ID", "Child_Left_ID"):
                cid = _child_id(node, key)
                if cid is not None:
                    stack.append(cid)

        return sorted(descendants)

    # Recorrido in-order para asignar posicion (x, y) a cada nodo sin superposiciones
    @staticmethod
    def get_tidy_layout(graph: nx.DiGraph, root_id: int, nodes_data: Dict) -> Dict[int, Tuple[float, float]]:
        positions: Dict[int, Tuple[float, float]] = {}
        next_x = 0.0

        def traverse(node_id: int, depth: int):
            nonlocal next_x
            node = nodes_data.get(node_id, {})
            child_left = _child_id(node, "Child_Left_ID")
            child_right = _child_id(node, "Child_Right_ID")

            if child_left is not None and child_left in graph:
                traverse(child_left, depth + 1)

            positions[node_id] = (next_x, depth)
            next_x += 1.0

            if child_right is not None and child_right in graph:
                traverse(child_right, depth + 1)

        traverse(root_id, 0)
        return positions

    # Genera el JSON completo para dibujar el arbol en pantalla (coordenadas, colores, aristas y timeline)
    def process_visual_data(self, zip_path: str) -> Dict[str, Any]:
        with StanceTreeArchive(zip_path) as archive:
            nodes_data = archive.get_hierarchy_df().set_index("Parent_ID").to_dict(orient="index")
            leaves_data = archive.get_arguments_df().set_index("topic").to_dict(orient="index")
            meta = archive.get_metadata()
            timeline = archive.get_timeline()

        graph = nx.DiGraph()
        for parent_id, node in nodes_data.items():
            graph.add_node(int(parent_id), color=node.get("Color", 0.5))
            for key in ("Child_Left_ID", "Child_Right_ID"):
                cid = _child_id(node, key)
                if cid is not None:
                    graph.add_edge(int(parent_id), cid)

        for topic_id, leaf in leaves_data.items():
            if int(topic_id) in graph.nodes:
                graph.nodes[int(topic_id)]["color"] = leaf.get("color", 0.5)

        roots = [n for n, deg in graph.in_degree() if deg == 0]
        positions = self.get_tidy_layout(graph, roots[0], nodes_data) if roots else nx.spring_layout(graph)

        ids, x_coords, y_coords, colors, edges = [], [], [], [], []
        index_by_id = {}

        for idx, (node_id, (px, py)) in enumerate(positions.items()):
            index_by_id[node_id] = idx
            ids.append(int(node_id))
            x_coords.append(float(px * 150))
            y_coords.append(float(py * 300))
            colors.append(float(graph.nodes[node_id].get("color", 0.5)))

        for u, v in graph.edges():
            if u in index_by_id and v in index_by_id:
                edges.extend([index_by_id[u], index_by_id[v]])

        timeline_nodes = timeline.get("nodes", {})
        return {
            "count": len(ids),
            "ids": ids,
            "x": x_coords,
            "y": y_coords,
            "c": colors,
            "s": [],
            "l": edges,
            "title": meta.get("title", ""),
            "timelineLabels": timeline.get("timelineLabels", []),
            "sizesOverTime": [timeline_nodes.get(str(nid), {}).get("sizes", []) for nid in ids],
            "colorsOverTime": [timeline_nodes.get(str(nid), {}).get("colors", []) for nid in ids],
            "densities": timeline.get("densities", []),
        }

    # Devuelve un nodo y sus descendientes hasta la profundidad indicada en levels
    def process_hierarchy(self, zip_path: str, node_id: int, levels: int = 1) -> Dict[str, Any]:
        nodes_data, leaves_data = _load_tree_tables(zip_path)

        def build_node(nid: int) -> Optional[Dict[str, Any]]:
            if nid in nodes_data:
                node = nodes_data[nid]
                return {
                    "id": int(nid),
                    "type": "internal",
                    "name": str(node.get("Parent_Name")),
                    "color": float(node.get("Color", 0.5)),
                    "topics": ast.literal_eval(str(node["Topics"])),
                    "child_left": _child_id(node, "Child_Left_ID"),
                    "child_right": _child_id(node, "Child_Right_ID"),
                    "child_left_name": str(node.get("Child_Left_Name", "")),
                    "child_right_name": str(node.get("Child_Right_Name", "")),
                }
            if nid in leaves_data:
                leaf = leaves_data[nid]
                return {
                    "id": int(nid),
                    "type": "leaf",
                    "name": f"Topic {nid}",
                    "color": float(leaf.get("color", 0.5)),
                    "argument": _clean_arg(leaf.get("argument_gemma")),
                    "stance": str(leaf.get("stance", "")),
                    "op1": str(leaf.get("op1", "")),
                    "op2": str(leaf.get("op2", "")),
                    "op3": str(leaf.get("op3", "")),
                }
            return None

        root = build_node(node_id)
        if not root:
            raise LookupError(f"Nodo {node_id} no encontrado")

        descendants = []
        queue = collections.deque([(node_id, 0)])
        while queue:
            current_id, level = queue.popleft()
            if level >= levels or current_id not in nodes_data:
                continue

            node = nodes_data[current_id]
            for key in ("Child_Left_ID", "Child_Right_ID"):
                cid = _child_id(node, key)
                if cid is not None:
                    child_node = build_node(cid)
                    if child_node:
                        descendants.append(child_node)
                        queue.append((cid, level + 1))

        return {"root": root, "descendants": descendants}

    # Devuelve todos los tweets u opiniones que pertenecen a un nodo (rama u hoja)
    def process_node_items(self, zip_path: str, node_id: int) -> Dict[str, Any]:
        with StanceTreeArchive(zip_path) as archive:
            is_twitter = archive.get_metadata().get("is_twitter", False)
            df = archive.get_dataset_df()
            if df is None:
                raise FileNotFoundError("dataset_processed.csv no encontrado en el ZIP")

            nodes_df = archive.get_hierarchy_df()
            match = nodes_df[nodes_df["Parent_ID"] == node_id]
            topics_list = ast.literal_eval(str(match.iloc[0]["Topics"])) if not match.empty else [node_id]

        dataset = TweetDataset(df)
        if not dataset.topic_col:
            return {"is_twitter": is_twitter, "items": []}

        filtered = df[df[dataset.topic_col].isin(topics_list)]
        texts = filtered[dataset.text_col].astype(str).tolist() if dataset.text_col else [""] * len(filtered)
        stances = filtered[dataset.stance_col].tolist() if dataset.stance_col else [None] * len(filtered)
        tid_col = dataset.tweet_id_col if is_twitter else None
        tweet_ids = filtered[tid_col].tolist() if tid_col else [None] * len(filtered)

        items = [
            {
                "text": text,
                "stance": float(stance) if pd.notna(stance) else None,
                "tweet_id": str(tid).split(".")[0].strip() if pd.notna(tid) else None,
            }
            for text, stance, tid in zip(texts, stances, tweet_ids)
            if len(text.strip()) >= 5
        ]
        return {"is_twitter": is_twitter, "items": items}

    # Devuelve el detalle de un nodo (argumento sintetizado, postura y sub-topicos si es una rama)
    def process_node_details(self, zip_path: str, node_id: int) -> Dict[str, Any]:
        nodes_data, leaves_data = _load_tree_tables(zip_path)

        if node_id in nodes_data:
            node = nodes_data[node_id]
            leaf_ids = self.get_descendant_leaves(nodes_data, node_id, set(leaves_data.keys()))
            node_names = _build_node_names(nodes_data)

            counts = {"favor": 0, "anti": 0, "neutral": 0}
            sub_topics = []

            for leaf_id in leaf_ids:
                if leaf_id not in leaves_data:
                    continue
                leaf = leaves_data[leaf_id]
                stance = str(leaf.get("stance", "neutral")).strip().lower()
                counts[stance if stance in ("favor", "anti") else "neutral"] += 1

                sub_topics.append({
                    "id": int(leaf_id),
                    "name": node_names.get(leaf_id, f"Topic {leaf_id}"),
                    "stance": str(leaf.get("stance", "neutral")),
                    "argument": _clean_arg(leaf.get("argument_gemma")),
                    **_leaf_opinions(leaf),
                })

            total = sum(counts.values())
            if total > 0:
                stance_text = (
                    f"{int(counts['favor'] / total * 100)}% Pro, "
                    f"{int(counts['anti'] / total * 100)}% Anti, "
                    f"{int(counts['neutral'] / total * 100)}% Neutral"
                )
            else:
                stance_text = "Neutral / Mixed"

            return {
                "id": int(node_id),
                "type": "internal",
                "name": str(node.get("Parent_Name", f"Branch {node_id}")),
                "stance": stance_text,
                "argument": _clean_arg(node.get("argument_gemma")),
                "sub_topics": sub_topics,
            }

        if node_id in leaves_data:
            leaf = leaves_data[node_id]
            return {
                "id": int(node_id),
                "type": "leaf",
                "name": f"Topic {node_id}",
                "stance": str(leaf.get("stance", "neutral")),
                "argument": _clean_arg(leaf.get("argument_gemma")),
                **_leaf_opinions(leaf),
                "sub_topics": None,
            }

        raise LookupError(f"Nodo {node_id} no encontrado")


tree_layout_service = TreeLayoutService()
