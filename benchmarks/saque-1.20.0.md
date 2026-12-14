# Saque 1.20.0 — 29/10/2026

Correção principal: um lançamento do zumbi deixou de ser tratado como ordem de encerrar a automação. A recuperação procura chão seguro com os controles de caminhada e recalcula a rota ao aterrissar.

O incidente real foi capturado às 08:33:38, na versão 1.19.1: Y≈51, 30 inimigos vivos e cancelamento por “água, fogo ou queda”. A versão nova passou por impulso de velocidade, levitação e deslocamento vertical de seis blocos. Nos três casos, caiu mais de cinco blocos, pousou, coletou a recompensa e iniciou outra partida.

| Modelo local | Rodadas | Conclusões | Mortes | Abates |
|---|---:|---:|---:|---:|
| Reação anterior | 6 | 2 | 4 | 126 |
| Candidata | 6 | 2 | 4 | 148 |

A redução das mortes por Frenesi/Congelamento NÃO foi demonstrada. Os critérios de instalação validam a correção do lançamento e a ausência de regressão nas contagens do ensaio; não significam que o combate ficou resolvido.

O teste usa a velocidade de ataque observada (3,2), 48 inimigos, Frenesi com velocidade/dano aumentados e Congelamento progressivo. O dano, a cura e a habilidade do plugin não são reproduzidos fielmente. Há apenas duas repetições por efeito.

A candidata reconhece o modificador, antecipa o avanço da horda, prioriza alvos frágeis alcançáveis e espera a recarga completa nos dois efeitos perigosos. Continua tentando vencer, conforme a preferência do usuário. Os diagnósticos agora registram o efeito da onda e os efeitos ativos no personagem, inclusive interrupções por queda, água ou fogo.

51 testes unitários Java passaram. [Dados completos](saque-1.20.0-validation.json).
