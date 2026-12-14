# Busca dos mobs restantes — 1.13.0

O usuário relatou que às vezes sobra um mob na primeira área. A versão anterior
observava apenas 28 blocos ao redor do jogador e excluía entidades além de
40 blocos do início da luta. Quando não via inimigos, aguardava o fim da onda
parada. O planejamento tático local também podia não encontrar uma saída
para alcançar um inimigo atrás de uma parede comprida.

## Alteração

- Depois do primeiro contato, considera entidades já recebidas dentro de
  uma janela de até 48 blocos em X e Z a partir do início da luta, com limite
  vertical de quatro blocos abaixo e cinco acima.
- Alvos distantes ou encobertos, quando não há ameaça visível próxima, usam
  navegação pelo piso com desvio de obstáculos. Ao se aproximar, volta ao
  combate com recuo e câmera da 1.12.
- Um contador positivo impede avançar à recompensa, mesmo se existir um
  marcador de baú. O HUD mostra `procurando o último mob` quando resta um.
- Sem entidades carregadas, revisita as últimas posições recebidas. Depois
  percorre uma malha de pontos seguros da área inicial, levando em conta a
  posição conhecida do baú na Ilha Kraken. A exploração é limitada a essa
  área estimada, não percorre as seis ondas.
- Marca os pontos verificados e abandona destinos sem progresso para não
  insistir no mesmo obstáculo. Entidades mortas saem da memória.
- A busca sem alvo carregado tem limite acumulado de dois minutos. O limite
  geral de quatro minutos e os controles manuais continuam valendo. Ao
  esgotar a busca, registra diagnóstico sem tratar a onda como concluída.

## Cenários locais

Os testes novos usam um inimigo próximo para iniciar a luta e depois deixam
um restante. Mantêm `Mobs restantes: 1` e um marcador de recompensa ativo
para verificar que o modo não coleta o baú antes da conclusão.

1. Silverfish a 44 blocos do início da luta e uma parede de 21 blocos entre
   o jogador e o alvo, fora dos limites antigos de observação.
2. Zumbi atrás de uma parede próxima de 17 blocos, além da janela curta do
   planejador de combate.
3. Nenhum inimigo carregado com contador um: precisa patrulhar antes de o
   servidor integrado disponibilizar o alvo.
4. Um alvo visto e depois removido somente do cliente com motivo de
   descarregamento: precisa ir à última posição conhecida antes da nova
   disponibilização da entidade pelo servidor de teste.

Em todos os casos, os abates são conferidos nas estatísticas do servidor
integrado. Só após mudar o contador para zero o teste cria a recompensa e
exige que o mod volte e abra o baú. Os casos anteriores do baú fixo da Ilha
Kraken, controles, vida crítica e três ondas de 28 mobs ativos permanecem.

O ensaio é local, sem o plugin original do servidor. O mod só usa entidades
e posições já recebidas e movimento pela área para localizar novos alvos.

## Resultado final

`build runClientGameTest -PraidOnly` passou em 3min35s. Passaram 27 testes Java
e nove testes Python. Os quatro cenários de mob restante terminaram com dois
abates creditados ao jogador em cada cenário e com abertura do baú somente
depois de o teste zerar o contador. A patrulha sem alvo carregado e a visita à
última posição conhecida foram verificadas explicitamente.

As três ondas de regressão com IA tiveram 28 abates creditados cada, em
23,5, 19,6 e 26,1 segundos. A menor vida permaneceu em 20/20 nos três casos,
sem cura ou regeneração. O caso crítico permaneceu vivo e ativo com 5/20 de
vida por oito segundos. Os casos de degrau, vala, controles e baú fixo da
Ilha Kraken também passaram.

Dados: [JSON](saque-1.13.0-results.json). Log:
`build/raid-test-1.13.0.log`. Capturas:
`build/run/clientGameTest/screenshots/*saque-ultimo-mob*`.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.12.0 e verificação SHA-256. [Registro](install-1.13.0.json).
