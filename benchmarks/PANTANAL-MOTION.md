# Velocidade dos mobs do Pantanal

A réplica usa o mapa completo capturado, com 91.080 blocos e nenhum chunk
desconhecido. Os atributos e equipamentos vêm dos catálogos reais. A velocidade
da navegação foi corrigida usando o deslocamento observado, pois copiar somente
o atributo de movimento deixava a perseguição dos inimigos corpo a corpo cerca
de 20% mais lenta.

Comparação do percentil 90 da velocidade de perseguição no chão, em blocos/s:

| Variante | Servidor normal | Réplica normal | Servidor Frenesi | Réplica Frenesi |
|---|---:|---:|---:|---:|
| Marujo | 3,73 | 3,73 | 5,82 | 5,72 |
| Devorador | 4,06 | 4,06 | 6,30 | 5,97 |
| Corsário | 3,29 | 3,33 | 5,14 | 5,11 |
| Praga | 6,07 | 5,98 | 8,90 | 8,53 |
| Grumete | 4,42 | 4,40 | 7,27 | 5,72 |
| Arpoador | 3,97 | 3,99 | 5,28 | 5,54 |

Foram consideradas perseguições a 4–22 blocos, diferença vertical de até 0,15 e
cosseno da direção de avanço de pelo menos 0,8. Impulsos muito grandes foram
excluídos. Esses números representam perseguições rápidas, não médias gerais
de toda a partida. O Grumete em Frenesi teve apenas oito amostras locais e
continua subestimado; não foi aplicado um ajuste adicional baseado só nelas.

Os fatores reproduzíveis ficam em `pantanal-motion-profile.json`. O aumento de
atributo durante Frenesi permanece em 25%, conforme observado. Alterar o fator
do objetivo da IA afeta o deslocamento aproximadamente ao quadrado; o calibrador
usa a raiz da razão de velocidades para sugerir correções. Executar
`python scripts/calibrate_pantanal_motion.py --verify-only` apenas compara os
registros atuais. Alterar as entradas exige `--apply`.

O teste agora remove os cadáveres antes de reutilizar as tags. Reaplicar
atributos em cadáveres de uma rodada anterior podia ressuscitá-los e duplicar
inimigos. Cada rodada confere a quantidade exata de mobs do catálogo.

Dano recebido, cura, habilidade de dano do jogador e IA de ataques à distância
do plugin ainda são aproximações. As quatro réplicas de combate terminaram em
derrota; isso não estima a taxa de vitória no servidor. A calibração de movimento
não comprova redução nas mortes.

Dados completos: `pantanal-speed-validation.json`,
`pantanal-motion-verification.json` e
`pantanal-combat-1.25.5-native-results.json`.
