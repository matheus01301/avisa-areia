# Recuo e obstáculos no Saque — 1.11.0

O log real do perfil 1.21 mostrou: primeira luta às 16:19:16 de 28/10/2026,
com 28 alvos carregados; parada por vida baixa às 16:19:27; relatório da
partida às 16:19:29 com 15 abates e nenhuma onda concluída. O controle antigo
soltava as teclas aos 30% de vida. O recuo só começava a 1,35 bloco do alvo,
considerava apenas o alvo mais próximo e podia ficar bloqueado ao tentar
andar para trás.

## Alterações

- Retirada antecipada: aproximadamente três blocos para zumbis e distância
  ajustada para conseguir alcançar os silverfish menores. Uma margem evita
  inverter o movimento a cada tick.
- O planejamento considera a proximidade de todos os mobs, suas posições
  previstas, custo do trajeto, piso, altura e obstáculos.
- A busca local explora rotas em oito direções, evita cortar cantos e
  penaliza trajetos entre inimigos. Prefere recuar para um espaço aberto e
  usa saídas laterais quando há parede atrás.
- O controle escolhe W/A/S/D conforme a câmera atual e testa a direção real
  que essas teclas produzirão, com o corpo inteiro. Isso permite deslizar
  por um obstáculo em vez de insistir na direção bloqueada.
- Colisão dos mobs não transforma o piso em um caminho inexistente; o
  risco de atravessar inimigos é calculado no planejamento de combate.
- Dano recebido aumenta temporariamente a margem de retirada. Aos 35% de
  vida, avisa e prioriza recuar, mantendo movimento e combate ativos.
  H e controles manuais continuam interrompendo imediatamente.
- A mira procura uma altura alcançável no corpo do alvo. Ataques continuam
  dependentes da mira, alcance normal e linha de visão.
- O log registra a cada dois segundos vida, quantidade de mobs, distância,
  posição, estado de recuo e teclas de movimento para diagnóstico.

O modo continua limitado à primeira área e à sua recompensa. Não usa cura,
não sai do Saque e não escolhe ondas posteriores automaticamente. A retirada
não garante sobrevivência se não houver saída ou se os mobs forem mais rápidos.

## Ensaio de combate ativo

O teste anterior usava mobs sem IA e com vida reduzida. Ele verificava os
ataques e as transições, mas não verificava sobrevivência ou fuga. Essa
limitação permitiu que o recuo insuficiente chegasse ao servidor.

O novo ensaio usa três disposições de obstáculos: uma parede atrás do jogador,
duas colunas, caixas baixas e paredes adicionais que mudam a saída lateral.
Cada rodada começa com 20 zumbis e oito silverfish vivos, com IA, vida e dano
normais. O jogador fica em sobrevivência, sem armadura, com espada de netherite
Afiada V. Sem força, sem regeneração natural e sem curas durante a rodada.
A velocidade de ataque do jogador no mundo de teste é aumentada para que
os cinco cliques por segundo usem golpes completos, aproximando o ritmo do
combate mostrado no servidor. Os mobs ainda têm a invulnerabilidade normal
entre golpes do Minecraft.

São medidos abates, duração, menor vida, ticks de recuo/lateral e maior período
sem deslocamento. As verificações exigem terminar cada onda vivo com pelo
menos metade da vida e usar tanto recuo quanto movimento lateral. O cenário
começa com 28 mobs vivos para evitar contar perdas no próprio preparo.

Um caso separado começa com cinco pontos de vida, seis zumbis ativos e uma
parede atrás. Verifica que a vida crítica mantém a fuga ativa e o jogador vivo.
Também permanecem os casos de caminho com degrau, baú comum, recompensa por
entidade, cancelamento manual e recusa de atravessar vala.

O ensaio não reproduz atributos, efeitos aleatórios ou plugin de combate
específicos do servidor. Seus tempos não são uma comparação direta com os
15 abates da partida real.

## Resultado final

`build runClientGameTest` passou em 6min11s, incluindo os cenários anteriores
de mineração, coleta, avisos, janela minimizada e borda, além do Saque.
Passaram 23 testes Java e nove testes Python.

| Rodada | Abates | Tempo | Menor vida / 20 | Ticks recuando | Ticks laterais | Maior parada |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Parede, pilares e caixa | 28 | 32,6 s | 19 | 340 | 432 | 2 ticks |
| Parede lateral adicional | 28 | 50,6 s | 14,5 | 458 | 770 | 0 ticks |
| Saída lateral diferente | 28 | 62,8 s | 17 | 686 | 858 | 2 ticks |

As três rodadas começaram com 28 mobs vivos e terminaram com todos derrotados:
84 no total. O caso de vida crítica durou oito segundos, começou com 5/20 de
vida e terminou vivo com os mesmos cinco pontos, somando 98 ticks de recuo.
Não desligou por vida baixa. As medições usam amostras a cada dois ticks.

Dados: [JSON](saque-1.11.0-results.json). O log completo fica em
`build/full-test-1.11.0.log` e as capturas em
`build/run/clientGameTest/screenshots/`.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.10.0 e hash SHA-256 conferido. [Registro](install-1.11.0.json).
