from services.llm_service import LLMService
from pipeline.context import PipelineContext

class Stage4ArgumentSynthesis:
    #-----------------------------------------------------------------------------------------------------------#
    #                                    Etapa 4: LLM-based argument synthesis                                  #
    #----Responsabilidad:---------------------------------------------------------------------------------------#
    #    - Ingenieria de prompts para generar los argumentos mediante LLMs                                      #
    #-----------------------------------------------------------------------------------------------------------#

    def __init__(self):
        self.llm = LLMService()

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        if not self.llm.is_available():
            ctx.update_status(88, "Stage 4: LLM no disponible localmente; se omitira la sintesis generativa.")
            return ctx

        if not ctx.args_rows:
            return ctx

        ctx.update_status(82, "Stage 4: Sintetizando argumentos locales con LLM (Gemma)...")

        total_args = len(ctx.args_rows)
        for idx, row in enumerate(ctx.args_rows):
            ops_text = f"1: {row['op1']}\n2: {row['op2']}\n3: {row['op3']}"
            instruction = f"Summarize the central argument in 1-2 concise sentences for these tweets:\n{ops_text}"
            row['argument_gemma'] = self.llm.call(instruction, max_tokens=150)

            if (idx + 1) % 5 == 0 or (idx + 1) == total_args:
                progress_step = 82 + int((idx + 1) / total_args * 7)
                ctx.update_status(progress_step, f"Stage 4: Argumentos sintetizados ({idx + 1}/{total_args})...")

        ctx.update_status(89, "Stage 4 completada: Coleccion de argumentos sintetizados exitosamente.")
        return ctx
