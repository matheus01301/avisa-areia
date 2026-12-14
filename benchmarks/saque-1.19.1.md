# Saque 1.19.1 — validação de 28/10/2026

Correções: nova tentativa de Shift após a espera informada pelo servidor; antecipação da mira limitada a 0,35 bloco; coordenadas explícitas e versão nos diagnósticos.

Antes da atualização, a 1.19.0 registrou 28 conclusões, 9 derrotas e 1 interrupção. Cada episódio conta uma vez. Interrupções não entram na taxa de derrota.

O modelo local de 48 inimigos teve 12/12 conclusões, 0 mortes e 0 rodadas vivas no limite de 70 segundos. Mínimo de vida médio: 10.77/20. Tempo médio das conclusões: 51.21s.

49 testes unitários Java passaram. O teste de ciclo confirmou dificuldade, recompensas, baú vazio, retorno ao spawn e reinício após derrota, inclusive com troca de conexão.

| Réplica de incidentes capturados | Rodadas | Mortes | Conclusões | Abates |
|---|---:|---:|---:|---:|
| without-lead | 6 | 5 | 0 | 88 |
| with-lead | 6 | 5 | 1 | 126 |
| sprint-rejected | 6 | 6 | 0 | 6 |

O teste de correr virando a câmera foi descartado. Sem antecipação, uma réplica parou viva por segurança; ela não conta como morte nem vitória. Os dois incidentes foram repetidos três vezes por variante: isso não equivale a seis mapas independentes.

A mitigação, a habilidade, a cura e o combate do plugin são aproximados ou ausentes no mundo local. As réplicas importadas ainda têm mortes; não comprovam redução da taxa real. A comparação no servidor após instalar 1.19.1 continua pendente.

[Dados de validação](saque-1.19.1-validation.json) · [Amostra real anterior](saque-1.19.0-live.json)
