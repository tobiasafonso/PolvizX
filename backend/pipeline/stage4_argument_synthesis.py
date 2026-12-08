import json
import re
from typing import List, Optional

from services.llm_service import LLMService
from pipeline.context import PipelineContext


_SHARED_RULES = (
    "Instructions:\n"
    "1. Identify the main concerns expressed in the opinions.\n"
    "2. Integrate these concerns into a single, unified global short argument (1-3 concise sentences).\n"
    "3. Write the global argument entirely in passive voice, using ONLY the information provided "
    "in the opinions without adding new facts.\n"
    "4. Return your output ONLY as valid JSON with this structure:\n"
    '{\n  "global_argument": "[Your global argument written in passive voice]",\n'
    '  "comments": "[Brief note on how the opinions were integrated]"\n}\n'
)

_FAVOR_EXAMPLE = (
    "Example Input:\n"
    '{"opinions": [\n'
    '  "Rising global temperatures are causing more frequent and severe wildfires.",\n'
    '  "Deforestation reduces the number of trees that absorb CO2.",\n'
    '  "Governments should invest in reforestation programs to combat climate change."\n'
    "]}\n"
    "Example Output:\n"
    '{"global_argument": "It is widely acknowledged that rising global temperatures are causing '
    "wildfires to become more frequent and severe, while deforestation is reducing the capacity "
    "to absorb CO2; consequently, government investment in reforestation programs is urged as a "
    'necessary measure.", "comments": "Integrates the supportive concerns in passive voice."}\n'
)

_AGAINST_EXAMPLE = (
    "Example Input:\n"
    '{"opinions": [\n'
    '  "Earth climate has undergone significant changes long before industrial society.",\n'
    '  "Recent temperature shifts could be explained by solar variability and ocean currents.",\n'
    '  "Current climate models rely too heavily on CO2 assumptions while neglecting natural drivers."\n'
    "]}\n"
    "Example Output:\n"
    '{"global_argument": "Recurring natural cycles, solar variability, and ocean currents are '
    "highlighted as primary explanations for long-term temperature shifts, while concern is raised "
    'that current models overemphasize CO2 and neglect natural climate drivers.", '
    '"comments": "Integrates the opposing perspective in passive voice."}\n'
)

_POLARIZED_EXAMPLE = (
    "Example Input:\n"
    '{"opinions": [\n'
    '  "Rising global temperatures are causing more frequent and severe wildfires.",\n'
    '  "Deforestation reduces the capacity to absorb CO2.",\n'
    '  "Current climate changes have been attributed primarily to natural cycles and solar activity."\n'
    "]}\n"
    "Example Output:\n"
    '{"global_argument": "Rising global temperatures have been linked to more frequent wildfires '
    "and deforestation has been recognized as reducing CO2 absorption; however, current changes "
    'have also been attributed primarily to natural cycles and solar activity.", '
    '"comments": "Preserves both supportive and opposing viewpoints in passive voice."}\n'
)


def parse_synthesized_argument(raw_response: str) -> str:
    """Extrae el campo global_argument del JSON devuelto por el LLM con fallback seguro."""
    text = (raw_response or "").strip()
    if not text:
        return ""

    # Removemos bloques markdown ```json ... ``` si el modelo los incluyo
    cleaned = re.sub(r"^```(?:json)?\s*", "", text, flags=re.IGNORECASE)
    cleaned = re.sub(r"\s*```$", "", cleaned).strip()

    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start != -1 and end > start:
        try:
            parsed = json.loads(cleaned[start:end + 1])
            arg = parsed.get("global_argument")
            if isinstance(arg, str) and arg.strip():
                return arg.strip()
        except (ValueError, TypeError):
            pass

    # Fallback regex ante JSON truncado o con comillas sueltas
    match = re.search(r'"global_argument"\s*:\s*"((?:\\.|[^"\\])+)"', cleaned, flags=re.DOTALL)
    if match:
        return match.group(1).replace('\\"', '"').replace("\\n", " ").strip()

    return cleaned


class Stage4ArgumentSynthesis:
    #-----------------------------------------------------------------------------------------------------------#
    #                                    Etapa 4: LLM-based argument synthesis                                  #
    #----Responsabilidad:---------------------------------------------------------------------------------------#
    #    - Ingenieria de prompts 1-shot por postura (favor, anti, polarizado) con salida JSON en voz pasiva     #
    #-----------------------------------------------------------------------------------------------------------#

    def __init__(self, llm_service: Optional[LLMService] = None):
        self.llm = llm_service or LLMService()

    def build_synthesis_prompt(self, opinions: List[str], stance: str, topic_title: str = "") -> str:
        stance_key = (stance or "").strip().lower()
        topic_clause = f' regarding "{topic_title}"' if topic_title else ""

        if stance_key in {"favor", "pro"}:
            role = (
                f"Task: Construct a compelling global short argument in passive voice supporting "
                f"the shared favorable perspective{topic_clause}, using only the given opinions."
            )
            example = _FAVOR_EXAMPLE
        elif stance_key in {"anti", "against"}:
            role = (
                f"Task: Construct a compelling global short argument in passive voice reflecting "
                f"the shared opposing or critical perspective{topic_clause}, using only the given opinions."
            )
            example = _AGAINST_EXAMPLE
        else:
            role = (
                f"Task: Construct a unified global short argument in passive voice capturing "
                f"the central tension and both perspectives{topic_clause}, using only the given opinions."
            )
            example = _POLARIZED_EXAMPLE

        valid_ops = [str(op).strip() for op in opinions if str(op).strip()]
        input_json = json.dumps({"opinions": valid_ops}, ensure_ascii=False)
        return (
            f"{role}\n{_SHARED_RULES}\n"
            f"{example}"
            "END OF EXAMPLE.\n-------------\n"
            f"Now construct the global argument for this input:\n{input_json}\n"
            "Output:"
        )

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        if not self.llm.is_available():
            ctx.update_status(88, "Stage 4: LLM no disponible localmente; se omitira la sintesis generativa.")
            return ctx

        if not ctx.args_rows:
            return ctx

        ctx.update_status(82, "Stage 4: Sintetizando argumentos locales con LLM...")

        topic_title = (ctx.title or "").strip()
        total_args = len(ctx.args_rows)
        for idx, row in enumerate(ctx.args_rows):
            opinions = [row.get("op1", ""), row.get("op2", ""), row.get("op3", "")]
            instruction = self.build_synthesis_prompt(
                opinions=opinions,
                stance=row.get("stance", "neutral"),
                topic_title=topic_title,
            )
            raw_output = self.llm.call(instruction, max_tokens=260, temperature=0.1)
            row["argument_gemma"] = parse_synthesized_argument(raw_output)

            if (idx + 1) % 5 == 0 or (idx + 1) == total_args:
                progress_step = 82 + int((idx + 1) / total_args * 7)
                ctx.update_status(progress_step, f"Stage 4: Argumentos sintetizados ({idx + 1}/{total_args})...")

        ctx.update_status(89, "Stage 4 completada: Coleccion de argumentos sintetizados exitosamente.")
        return ctx
