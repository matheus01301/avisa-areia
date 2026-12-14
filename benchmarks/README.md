# Busca de areia no Minecraft local

O ensaio roda o controlador real em um cliente Minecraft 1.21.11 com servidor
integrado, em sobrevivência, a 20 ticks por segundo. Não é uma reprodução do
plugin do servidor: é um cenário controlado para comparar estratégias antes de
validá-las na sessão real.

## Ambiente

- Piso e teto de bedrock, quatro camadas entre eles, pedra com minérios e uma
  frente parcialmente minerada.
- Picareta de netherita com eficiência V, pressa suficiente para quebra
  instantânea e durabilidade ilimitada durante o ensaio.
- Veios de `minecraft:sand` gerados por semente, em alturas variadas. O cliente
  recebe pedra até uma quebra a um ou dois blocos de distância. Só então o
  simulador coloca areia e envia a atualização normal do mundo.
- Densidades de uma coluna com areia a cada 192, 320 ou 512 colunas, em média.
  Algumas rodadas incluem remoção ocasional de uma área 3 × 3 × 3 para representar
  uma habilidade. Esses valores são hipóteses, não medições do plugin original.
- As posições ocultas ficam no simulador do servidor. O autominer só usa o
  mundo que chegou ao cliente, a mira normal do jogo e os controles de movimento.

Cada estratégia recebe a mesma mina para uma determinada semente. A mina é
reconstruída, a posição inicial é restaurada e a ordem das estratégias alterna
entre rodadas. O ensaio verifica que nenhuma areia foi informada antes da
partida e que o jogador e o piso continuam preservados.

## Comparação

Primeiro há uma triagem com seis sementes e cinco estratégias. Os parâmetros
comparados são amplitude e período do movimento suave da câmera e uma opção
com leve zigue-zague do deslocamento. A referência é a configuração da versão
1.5.0: amplitude 42°, período 1,8 s, direção de avanço constante.

Uma candidata escolhida na triagem precisa ser comparada novamente com a
referência em sementes novas. Os resultados da triagem não entram na estimativa
de ganho dessa confirmação.

O score principal é o número de achados dividido pelo tempo de busca. Uma
rodada sem achado custa o orçamento completo, mesmo quando o controlador
interrompe antes. Também são registrados taxa de sucesso, tempo de cada rodada,
mediana e P90 dos achados, motivo da parada e avanço. Isso evita favorecer uma
configuração que acha rápido poucas vezes e desiste nas outras.

O analisador faz a comparação pareada por semente e fornece intervalos
bootstrap descritivos das diferenças de score e de custo médio a partir de 20 pares. Um
resultado local favorável ainda precisa ser confirmado no servidor, pois a
distribuição da areia, o atraso da rede e as habilidades reais podem mudar a
melhor estratégia.

## Reproduzir

```powershell
$env:JAVA_HOME = "$env:APPDATA\PrismLauncher\java\java-runtime-delta"
.\gradlew.bat runClientGameTest -PsandBenchmark -PbenchRounds=6 -PbenchStage=screening '-PbenchProfiles=baseline,narrow,balanced,wide,weave' -PbenchCap=400
python scripts/analyze_benchmark.py benchmarks/screening.csv --output benchmarks/screening-summary.json
```

`benchCap` usa ticks (400 = 20 segundos). `benchSeed` escolhe a primeira
semente. `benchOffset` permite continuar os índices de uma execução anterior,
preservando a combinação de densidade, raio e habilidade de cada semente.
Cada execução escreve `benchmarks/<benchStage>.csv`; use outro nome de
etapa para preservar um ensaio anterior. Os screenshots da última rodada ficam
em `build/run/clientGameTest/screenshots/` e são substituídos pela próxima
execução dos testes do jogo.

O ambiente de teste fixa 60 FPS e desativa a limitação por inatividade. O CSV
registra também o tempo real; o analisador rejeita rodadas com divergência
superior a 25% mais um segundo em relação aos ticks. Existe ainda um limite de
tempo real no próprio ensaio para interromper problemas de execução.

Na validação de 24/10/2026, a primeira execução atingiu a limitação automática
de 10 FPS aos dez minutos sem entrada física. Foram preservados os 15 pares
completos anteriores ao problema (`validation-initial.csv`, sementes
82000–82014). O par da semente 82015 foi inteiramente descartado e repetido
com os seguintes, após corrigir o ambiente de teste
(`validation-continuation.csv`, sementes 82015–82032). O arquivo bruto
`validation-interrupted.csv` foi mantido para auditoria e não entra no resumo.

Na preparação do segundo perfil da semente 82033, uma entidade de areia em
queda da rodada anterior colocou areia depois da reconstrução da mina. A
verificação de ausência de areia antes da partida interrompeu o ensaio. Esse
par foi repetido após incluir a limpeza de `falling_block`
(`validation-final.csv`, sementes 82033–82039). O arquivo bruto dessa segunda
interrupção é `validation-continuation-interrupted.csv` e também não entra no
resumo. Todos os achados preservados foram auditados contra as colunas de
veios geradas pela semente atual, além de exigir uma revelação nessa rodada:

```powershell
python scripts/audit_benchmark.py benchmarks/validation-initial.csv benchmarks/validation-continuation.csv benchmarks/validation-final.csv
```

Após observar a variabilidade dos primeiros 25 pares da passada estreita,
foi definida uma segunda candidata: amplitude configurada de 42° e período de
1,2 s (`fast`). Essa comparação usa 24 pares novos, sementes 93000–93023, limite
de 600 ticks e ordem alternada. A configuração foi definida antes de gerar
essas minas. As duas validações têm resumos separados; não se misturam as
amostras para escolher uma conclusão favorável.

Uma terceira hipótese, definida durante a revisão da câmera, amplia a passada
vertical de 8° para 16° e permite que o centro alcance 65° para baixo (antes,
50°). A amplitude lateral continua 42° e o período, 1,8 s (`vertical`). O
controle de ataque continua impedindo a quebra do piso e do teto. O objetivo
é alcançar sobras baixas perto da colisão, sem precisar estreitar ou acelerar
a passada lateral. Serão usados 24 pares novos, sementes 104000–104023, com
600 ticks e ordem alternada. Essa comparação também tem arquivos separados.

Uma mudança do padrão exige vantagem no score que também apareça no intervalo
bootstrap pareado, além da aprovação das verificações de funcionamento do mod.
Se a comparação permanecer inconclusiva, o padrão instalado é preservado.
