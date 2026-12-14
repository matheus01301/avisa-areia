# Caminhada, retorno após derrota e recuo com saída — 1.18.0

## Alterações

O caminho mantém seus pontos por mais tempo e não é invalidado só porque
a altura muda numa escada. Em piso livre, atalhos de até 3,5 metros verificam
colisão do corpo e piso intermediário. A câmera antecipa o trajeto a três
metros e usa limites próprios para caminhada, mantendo a resposta rápida do
combate. Na caminhada, prefere avançar; vira antes de seguir uma curva muito
fechada. A altura da descida prevista também é verificada enquanto os pés
ainda caem do degrau anterior, evitando frear a cada quina. Não usa sprint
nessa descida. O objetivo inicial avança sobre uma linha fixa, sem ser
recriado a partir da posição lateral do jogador a cada tick.

O campo de espaço do combate procura superfícies espaçosas numa vizinhança
de 23 × 23 blocos. Calcula a distância até elas pelas passagens reais, com
colisão do corpo. Examina três passos em oito direções, interrompendo cada
direção na primeira passagem bloqueada. Uma superfície espaçosa exige ao
menos 22 dos 24 passos. Chão atrás de paredes não conta como espaço livre.
O custo de ficar em locais estreitos ou longe de espaço
aberto participa da escolha do destino e do caminho de recuo. Isso evita
que um beco pareça bom apenas porque fica mais longe dos zumbis no momento.
Contra pelo menos três mobs, também rejeita pontos que aprofundem o trajeto
em relação à saída atual, tolerando apenas um bloco de margem em áreas abertas.
O limite de profundidade não aumenta durante o combate e a proteção também
é aplicada à direção concreta dos controles, evitando aprofundar o recuo por
desvios do movimento ou por uma mudança do ponto de origem.
Se os golpes empurrarem o jogador para dentro, permite um trajeto que reduza
a profundidade passo a passo. Perto de obstáculos, antecipa a movimentação
para o lado com um grupo a até 4,5 metros; ao chegar ao espaço aberto, volta
às distâncias normais de ataque e recuo.
O desvio é ativado quando a direção oposta ao grupo leva a uma passagem pior.
Rejeita destinos que avancem para a horda. Mantém um destino com pelo menos 23 passos livres entre os 24,
a três metros ou mais do jogador. Essa manobra amplia a busca local de seis
para oito blocos e mantém a direção até chegar à área aberta, em vez de
ficar parado comparando a segurança imediata com a do primeiro passo.
Mobs e movimentos previstos continuam participando do risco de combate.

Título, subtítulo, actionbar e chat reconhecem resultado explícito de derrota.
O ciclo libera os controles de combate e mantém a automação ligada durante
o retorno. A morte vanilla solicita renascimento; depois de estabilizar vivo,
executa `/spawn` e recomeça `/saque`, incluindo a dificuldade configurada.
Uma troca de protocolo no mesmo servidor pode começar a recuperação antes
do título. Desconexão real, Escape e controle manual continuam interrompendo.
Derrota não conta como baú nem recompensa.

## Validação

Passaram 46 testes Java e nove testes Python. O Minecraft integrado verificou:

- Cinco ondas com 28 mobs de IA ativa cada, 140 abates creditados e jogador
  vivo. As vidas mínimas foram 20, 18, 19, 10 e 20 de 20 pontos. As duas
  últimas ondas tinham um beco atrás do jogador, incluindo uma saída lateral
  fechada: nenhum tick no fundo do beco. O cenário de vida crítica começou
  e permaneceu com cinco pontos de vida durante o recuo de seis zumbis.
- Seis retornos ao baú entre trapdoors em quatro orientações, piso de
  trapdoors fechadas e bloqueio temporário de movimento. Preservou a
  decoração e abriu os seis baús.
- Escada descendente e caminho diagonal: 52/59 e 50/51 ticks com avanço,
  nenhum tick de ré ou salto. Pitch máximo abaixo de oito graus e desvio
  máximo de yaw abaixo de 18 graus nesses percursos.
- Quatro runs seguidas com três prêmios e um azar, preservando o histórico
  e selecionando Difícil a cada nova entrada. As outras dificuldades,
  retomada dos menus abertos e recusa de confirmação incorreta passaram.
- Três reinícios com a janela realmente minimizada: título de derrota,
  morte vanilla e troca de protocolo antes do título. Voltou a combater
  em Difícil sem abrir PauseScreen e sem contar derrota como recompensa.

O teste de fluxo `build runClientGameTest -PraidOnly -PcombatFrom=3` passou
em 5min28s. A regressão final de combate
`build runClientGameTest -PraidOnly -PcombatFrom=0 -PcombatOnly` passou em
2min39s. A última correção após o teste de fluxo foi limitada à escolha do
desvio contra grupos; os cinco combates finais usam essa correção.

Os testes locais usam o servidor integrado e simulam os sinais e menus;
não carregam o plugin original do servidor público. Dados completos no
[JSON](saque-1.18.0-results.json). Logs em `build/raid-test-1.18.0.log` e
`build/combat-regression-1.18.0.log`; imagens em `build/validation-1.18.0/`.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.17.0 e conferência de SHA-256. A dificuldade do perfil permanece
`dificil`. [Registro de instalação](install-1.18.0.json).
