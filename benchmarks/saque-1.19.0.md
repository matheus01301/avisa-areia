# Observação de derrotas e combate com 48 mobs — 1.19.0

## Sessão observada

Foram gravadas somente as imagens da janela do Minecraft do perfil em uso,
sem enviar controles, e cruzadas com os logs do mod. Duas janelas de dez
minutos produziram 1.200 imagens, 19 rodadas completas: 15 concluíram a
primeira área e quatro terminaram em derrota. Rodadas iniciadas antes da
captura, terminadas depois dela ou interrompidas manualmente não entram na taxa.
São dados da versão 1.18.0; não são uma medição da versão nova no servidor.

Fontes em `build/raid-observation/20261028-210925/` e
`build/raid-observation/20261028-212505/`, com `frames.jsonl`, `events.log`,
imagens e `analysis.json`. O analisador usa resultados de partida. O campo
“Mortes totais” dos relatórios do servidor é preservado separadamente.

O grupo observado tem 48 mobs, incluindo tipos e modelos diferentes dos
28 mobs usados na regressão anterior. Duas derrotas ocorreram perto de
`(-3, 48, 9)` e `(0, 48, -21)`, entre plataformas, árvores e passagens laterais.
Outro caso mostrou o jogador em `(16, 48, -3)` ainda seguindo um desvio
antigo para `(12.5, 48, 1.5)`, com um mob a 1,29 bloco. As imagens também
mostraram a habilidade de Shift carregada; o usuário confirmou o aumento de dano.

## Alterações

- Um toque virtual de Shift por carga completa, próximo dos inimigos. A leitura
  aceita o contador real `Almas: ☠5/5`. Aguarda uma carga incompleta para
  rearmar e libera Shift no tick seguinte ou ao encerrar a automação.
- Cancela destinos de desvio alcançados pela horda, que passaram a apontar
  para ela ou ficaram distantes demais. Reavalia antes de seguir o trajeto.
- Com pelo menos três mobs, não escolhe um passo que entre a menos de 1,4 bloco
  de um inimigo; se já estiver dentro, permite sair. Evita saltar um bloco
  inteiro com o grupo a menos de quatro metros.
- Com um ou dois inimigos, usa a distância de ataque e uma margem menor para
  sair do recuo. A regressão detectou e corrigiu o caso de um único mob parado
  fora do alcance, atrás de uma parede.
- Restringe o deslocamento de combate ao alcance da área pesquisada e sempre
  inclui os inimigos próximos do jogador, mesmo depois de empurrões. Um desvio
  curto pode atravessar uma quina estreita lateralmente, sem aprofundar o recuo
  no beco, quando ainda não há caminho até um destino espaçoso mais distante.
- Registra os últimos vinte segundos de combate a 2 Hz, alvos, direção de
  movimento e mapas locais de 17 × 17 × 6 blocos. Exporta nas derrotas e
  mantém resumos de resultados. Aceita a derrota recebida após uma troca de mundo.

## Comparação no servidor integrado

Três layouts reproduzem os padrões observados: mercado com lajes e trapdoors,
corredor de borda com plataformas e variante com obstáculo central. São 48
mobs com IA ativa, misturando zumbis, afogados, husks e silverfish, com
velocidades variadas. O jogador usa armadura de ferro, espada de netherite e
não regenera vida. O modelo da habilidade adiciona três de dano durante três
segundos. Isso testa a mecânica de carga e o combate; não reproduz o plugin,
seus atributos personalizados, efeitos aleatórios ou o dano exato da habilidade.

| Medida | Anterior | Ajustada |
| --- | ---: | ---: |
| Rodadas | 6 | 12 |
| Mortes | 2 | 0 |
| Rodadas concluídas | 4 | 11 |
| Viva ao limite de 70 s, ainda com mobs | 0 | 1 |
| Média da vida mínima, de 20 | 4,26 | 9,36 |
| Tempo médio nas rodadas concluídas | 59,93 s | 48,50 s |
| Acionamentos da habilidade | 0 | 106 |

A rodada incompleta da versão ajustada ficou viva com sete mobs restantes;
não foi contada como vitória. As amostras são pequenas e os mobs têm variação
de comportamento: o resultado local não estabelece uma taxa real de mortes
depois da atualização no servidor público.

Dados: [anterior](saque-1.19.0-baseline.json),
[ajustada](saque-1.19.0-candidate.json),
[comparação](saque-1.19.0-comparison.json). Logs em
`build/replay-baseline-1.18.0.log` e `build/final-validation-1.19.0.log`.
A série final usa todas as correções e também verifica a liberação de Shift
e que o número de ativações não ultrapasse as cargas geradas pelas mortes.
O ensaio preliminar foi preservado em `saque-1.19.0-candidate-exploratory.json`.

## Validação final

Passaram 48 testes Java e dez testes Python. A validação conjunta no jogo
passou em 18min45s, incluindo a série de doze réplicas e a regressão completa:
ciclo, dificuldades, reinício após derrota, exportação dos diagnósticos,
baú, quatro buscas de mobs, seis retornos com trapdoors e dois percursos suaves.
Os três reinícios com janela minimizada exportaram frames e mapas do terreno.
As cinco ondas da regressão somaram 140 abates, com vida mínima de
20, 14, 16,5, 20 e 20; os dois becos não tiveram entrada em seu fundo.
O detector do interior do beco usa os dois limites de X da parede: a versão
anterior do teste também contava o lado externo atrás da parede como interior.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.18.0, SHA-256 conferido e dificuldade `dificil` preservada.
[Registro de instalação](install-1.19.0.json). Medição posterior no servidor
aguardando a retomada do cliente pelo usuário.
