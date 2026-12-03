from models.dataset_wrapper import TweetDataset
from pipeline.context import PipelineContext

class Stage2StanceDetection:
    #-----------------------------------------------------------------------------------------------------------#
    #                                           Etapa 2: Stance detection                                       #
    #----Responsabilidad:---------------------------------------------------------------------------------------#
    #    - Deteccion, validacion y normalizacion de etiquetas de postura (Pro, Anti, Neutral).                  #
    #    - Inyeccion semantica de polaridad ('Stance_Pro' / 'Stance_Anti') en el texto de las opiniones unicas. #  
    #      Esto permite que los embeddings de la siguiente etapa capturen la polarizacion.                      #
    #-----------------------------------------------------------------------------------------------------------#

    def execute(self, ctx: PipelineContext) -> PipelineContext:
        ctx.update_status(18, "Stage 2: Verificando etiquetas de postura y polaridad...")

        stance_col = TweetDataset(ctx.df).stance_col
        ctx.stance_col = stance_col

        if stance_col:
            ctx.has_stance = True
            ctx.update_status(22, "Stage 2: Inyectando polaridad semantica en las opiniones...")

            # Inyeccion semantica de tokens de postura en el espacio de texto
            # 2.0 = Pro / a favor, 0.0 = Anti / en contra
            ctx.df_unique.loc[ctx.df_unique[stance_col] == 2.0, 'full_text'] = (
                ctx.df_unique['full_text'].astype(str) + ' Stance_Pro'
            )
            ctx.df_unique.loc[ctx.df_unique[stance_col] == 0.0, 'full_text'] = (
                ctx.df_unique['full_text'].astype(str) + ' Stance_Anti'
            )
            ctx.update_status(25, "Stage 2 completada: Posturas detectadas e inyectadas semanticamente.")
        else:
            ctx.has_stance = False
            ctx.update_status(25, "Stage 2 completada: Sin columna explicita de postura (Implementacion futura de deteccion de posturas).")

        return ctx
