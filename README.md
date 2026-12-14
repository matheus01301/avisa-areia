# Avisa Areia

Mod de cliente (Fabric, Minecraft 1.21.11) que avisa quando aparece areia perto
de você enquanto minera e anota onde ela aparece, para descobrir as melhores
alturas e biomas para minerar.

Ele **não** mostra areia escondida pelo anti-xray: o servidor não manda essa
informação, e o mod não tenta arrancá-la dele. Só usa o que você já recebe:

- **revelada**: o anti-xray manda o bloco de verdade quando você minera perto;
  areia que aparece assim a até 16 blocos de você conta;
- **visível**: areia encostada em ar ou água (parede de túnel, caverna) a até
  8 blocos de você.

Areia enterrada que veio junto com o chunk é ignorada, porque o anti-xray
costuma mandar minério falso justamente nesses lugares.

## Instalar

Precisa de Fabric Loader 0.18.4+ e Fabric API. Copie
`build/libs/avisa-areia-1.25.5.jar` para a pasta `mods` do perfil, substituindo a versão anterior.

## Usar

Quando aparece areia: um som, a mensagem `Areia a 3 blocos (x, y, z)`, um
contorno magenta no bloco por 15 segundos (através das paredes) e o HUD
`Avisa Areia: ligado · highlight ligado · perto: N`. Quebrar a areia tira o
contorno. **N liga/desliga o Avisa Areia inteiro: avisos, som e highlight.**
O HUD mostra o estado atual. Ao religar, o highlight das areias conhecidas por
perto volta a aparecer, inclusive das que foram reveladas enquanto estava
desligado. A escolha fica salva entre as sessões.

Use `/areia highlight` para alternar apenas os contornos. Também existem
`/areia highlight ligar` e `/areia highlight desligar`. Ligar o highlight com
os avisos desativados ativa o Avisa Areia junto.

**G continua controlando a automina separadamente.** Desligar os avisos com N
não desativa a coleta automática de areia.

Cada areia nova vai para `avisa-areia/achados.csv`, na pasta do perfil (data,
servidor, mundo, x, y, z, bloco, bioma e se foi revelada ou visível).

### Mineração automática

Segure uma picareta, fique no piso da mina e aperte **G** para iniciar. Aperte
**G** novamente para parar. A tecla pode ser alterada em Opções → Controles.

O modo é feito para a picareta que quebra instantaneamente. Mantém o ataque e
o avanço e usa A/D para acompanhar a parede. A câmera faz uma passada contínua
de um lado para o outro; os grupos de pedra apenas orientam lentamente o centro
do movimento. Durante a busca, não corrige a mira para o centro dos blocos. O movimento é
atualizado a cada quadro, com aceleração limitada e inversões suaves, e a
inclinação também varia gradualmente. Quando a frente acaba, procura
outra borda acessível pelo piso aberto. Só permite atacar pedra natural,
minérios, terra, cascalho, argila e calcita nas duas camadas acima do piso inicial.

Na versão 1.6, a passada vertical alcança melhor as sobras baixas próximas ao
jogador. O movimento lateral mantém a amplitude e o período anteriores. O
ensaio pareado local encontrou aumento de 9,4% no score, com os dados e as
limitações registrados em [benchmarks/RESULTS.md](benchmarks/RESULTS.md).

A direção em que você olha ao apertar G define o avanço principal. A câmera
varre em torno dela, e A/D compensam a varredura para manter o trajeto para a
frente. Durante a busca, pedra atrás do jogador é ignorada. Se ficar sem avançar por dois
segundos, encurta a passada para abrir a passagem; com seis segundos sem
avanço, para. Quebrar blocos ao redor não reinicia esse contador.

**Ao detectar areia, vai até ela, quebra, recolhe os drops e retoma a busca
na direção principal atual.** Coleta também os outros alvos já revelados, inclusive
areia acima da cabeça que possa alcançar do mesmo piso. O acesso pode exigir
remover pedra natural acima da cabeça; o piso continua protegido. A mira
aproxima-se dos alvos suavemente durante a coleta.

Receber areia diretamente por uma habilidade também permite continuar. G,
movimento manual com o jogo em foco e menus interrompem inclusive durante a
coleta. Sem caminho seguro, com inventário cheio ou sem conseguir concluir
a coleta, a automina para e informa o motivo. A revelação da areia continua
dependendo do servidor.

Mover a mira, usar os controles de movimento, atacar, usar um item ou trocar
a ferramenta interrompe o modo. Ele também para ao abrir menus,
receber dano, mudar de mundo/altura, encontrar piso inseguro ou ficar sem
progresso. Evita líquidos e blocos perigosos conhecidos e interrompe com 5% de
durabilidade restante (mínimo de 10 usos). Não pula nem atravessa valas.
Habilidades do servidor podem remover blocos além do alvo, inclusive piso ou
areia; o modo interrompe se o piso deixar de ser seguro, mas não controla a área
de efeito da habilidade. O ataque alternado das opções de acessibilidade deve
estar desativado.

### Saque: ciclo contínuo da primeira área

Na versão 1.14, **H inicia ou interrompe o ciclo contínuo**, no spawn ou no
início da Ilha Kraken. Também aceita `/saqueauto`, `/saqueauto iniciar`,
`/saqueauto parar` e `/saqueauto status`. A tecla pode ser alterada nos controles.
Na entrada, usa uma espada ou machado da barra rápida. O ciclo é:

1. `/saque` → **Iniciar saque** → **Ilha Kraken** → **Dificuldade** → opção configurada → **Iniciar**.
2. Espera entrar e caminha até a primeira área.
3. Elimina os mobs, procura os que faltarem e abre o primeiro baú.
4. Registra o resultado (prêmio ou azar), executa `/spawn`, aguarda a saída e repete desde `/saque`.

Não há limite de rodadas. H também cancela durante os menus. Controles manuais
ou cliques manuais nesses menus interrompem o ciclo para permitir assumir o
controle. Opções são escolhidas pelo nome, somente no inventário do menu.
O modo espera a resposta do servidor entre cliques. Um menu desconhecido,
uma entrada sem resposta ou uma desconexão interrompem com o motivo.

Na 1.18, **Derrota** mantém o ciclo ligado: aguarda o retorno do servidor,
solicita renascimento se houver a tela de morte, executa `/spawn` e inicia
outra run na dificuldade configurada. Aceita a troca de conexão no mesmo
servidor mesmo quando ela começa antes do título. Derrotas não contam como
baús nem recompensas. O jogo continua sem pausa automática enquanto recupera
em segundo plano; Escape e os controles manuais continuam interrompendo.

O deslocamento usa trechos livres mais longos, antecipa curvas com a câmera
e prioriza andar para a frente. Na descida de escadas, anda sem sprint e
confere o piso na altura do degrau seguinte durante a queda. O combate
considera a distância até áreas espaçosas para evitar recuar ao fundo de
becos e cantos cercados por obstáculos.

Na 1.19, aciona o aumento de dano com um toque de **Shift** quando o placar
mostrar as almas completas e houver um inimigo próximo. Espera o servidor
consumir a carga antes de rearmar. Não mantém o personagem agachado.

Na 1.19.1, se o servidor responder `Aguarde '1s' para utilizar a habilidade
novamente.`, espera esse prazo antes de tentar outra vez. A mira antecipa
até 0,35 bloco do movimento horizontal do alvo para compensar parte do atraso
da câmera. Mantém os limites de velocidade da câmera.

Na 1.20.0, lançamentos durante o combate não desligam mais o modo nem o ciclo.
Mantém a mira e os ataques alcançáveis, usa os controles normais para procurar
um pouso em chão seguro e recalcula a rota ao aterrissar. Água, lava, fogo,
intervenção manual e mudanças inesperadas de mundo continuam sendo tratados
separadamente do impulso vertical.

Reconhece `EFEITO: FRENESI` e `EFEITO: CONGELAMENTO` no chat. No Frenesi,
antecipa mais o avanço da horda e procura contornar os obstáculos antes de
chegar a um canto. Com lentidão, evita tentar manter uma distância de ataque
que o personagem já não consegue sustentar. Continua tentando vencer esses
efeitos. O bônus `FRENESI DA TRIPULAÇÃO` não é tratado como Frenesi dos inimigos.
Nesses dois efeitos, prioriza inimigos frágeis que já estão ao alcance, mantém
o foco para finalizá-los e espera a recarga completa da arma para golpear.

Recalcula um desvio que ficou perigoso com o movimento da horda, evita dar o
primeiro passo para dentro de um mob e prioriza contornar blocos inteiros
quando o grupo está perto. Ao restarem poucos inimigos, volta à distância
de ataque para finalizar o combate.

Os resultados das rodadas são registrados em `avisa-areia/saque/resultados.jsonl`.
Nas derrotas, salva `derrota-<instante>.json` com vinte segundos de posições,
vida, controles, alvos e os últimos mapas de blocos próximos. Esses dados
permitem reproduzir os pontos ruins em um mundo de teste. Mantém até cem
registros completos de derrota por abertura do cliente; os resumos continuam.
Os novos registros incluem a versão do mod e os atributos de ataque do
personagem. As coordenadas são gravadas explicitamente como `x`, `y`, `z`,
inclusive no arquivo instalado. O campo `abilities` conta tentativas de
acionamento; uma rejeição pelo tempo de espera também entra nesse contador.
Esses registros continuam funcionando com a janela minimizada. O coletor de
imagens só captura a janela quando ela está visível.
Na 1.20.0, o diagnóstico também inclui o modificador da onda e os efeitos
ativos no personagem. Interrupções por queda, água ou fogo geram um arquivo
`interrupcao-<instante>.json`, sem contar como vitória nem derrota.

Comparar combate local com os 3,2 de velocidade de ataque observados no perfil,
Frenesi com velocidade e dano aumentados e Congelamento com lentidão progressiva:
`./gradlew runClientGameTest -PraidReplay -PwaveReplay -PreplayRounds=6`.
Para incluir ciclo, três tipos de lançamento, queda, pouso e outra partida:
acrescente `-PincludeRaidRegression -PloopOnly`. O dano e os efeitos ainda são
modelos locais, sem o plugin original do servidor.

Para reconstruir os blocos e as posições iniciais de incidentes exportados:
`./gradlew runClientGameTest -PraidReplay '-PincidentDir=benchmarks/saque-real-incidents-1.19.0' -PreplayRounds=6`.
O cenário usa combate vanilla e aproxima a mitigação de dano com armadura;
não reproduz o plugin de combate, a cura nem as áreas fora do terreno capturado.
Arquivos antigos com coordenadas `field_1352`, `field_1351`, `field_1350`
precisam ser convertidos para `x`, `y`, `z` antes da importação.

Na 1.17, escolha a dificuldade com `/saqueauto dificuldade facil`,
`/saqueauto dificuldade normal`, `/saqueauto dificuldade dificil` ou
`/saqueauto dificuldade impossivel`. Sem argumento, `/saqueauto dificuldade`
mostra a seleção atual e as opções. **Difícil é a configuração inicial.**
A escolha fica salva em `config/saqueauto.properties` e aparece no status.
Configure antes de ligar H; a seleção vale para as próximas entradas.

Antes de cada run, confere a dificuldade na descrição do botão da Tripulação.
Se precisar mudar, abre **Dificuldade**, escolhe a opção e espera voltar à
Tripulação. Só clica em **Iniciar** quando o servidor mostrar a seleção correta.
Se a seleção estiver bloqueada ou não for confirmada, interrompe com diagnóstico
em vez de iniciar automaticamente em outra dificuldade. H também retoma o menu
de dificuldade já aberto.

Na 1.15, reconhece o ícone grande da Ilha Kraken como uma única opção formada
por nove slots contíguos de nome e descrição iguais. Seleciona o centro desse
grupo; opções separadas ou descrições diferentes continuam sendo rejeitadas
como ambíguas. H pode retomar diretamente a seleção de cidade ou a tela de
tripulação já aberta. O ciclo aceita a renovação da conexão de jogo durante
`/spawn` e a entrada da próxima run, sem interpretar a reconfiguração como
uma desconexão definitiva. Uma tela de desconexão real continua interrompendo.

Na 1.16, a rota verifica apoio real para os pés e a passagem do corpo entre
os pontos. Uma trapdoor aberta não é usada como um piso imaginário; folhas
verticais, cercas e passagens estreitas são consideradas no caminho. Se não
avançar por cerca de um segundo, recalcula, tenta recuar ou sair para o lado
e evita temporariamente o trecho que travou. Durante o trajeto, acompanha a
próxima curva com a câmera; ao se aproximar, mira no baú para interagir.

O modo anda na direção inicial, sobe degraus e procura piso seguro. Ao encontrar
zumbis ou silverfish, aproxima-se e ataca usando a mira e o alcance normais do
jogo. Reconhece o fim da onda pelo placar/barra, procura o marcador
`Colete a recompensa!` ou um baú que apareceu após o combate, aproxima-se e
interage. **Ao confirmar o resultado do baú, volta ao spawn e reinicia a primeira
área.** Não avança à segunda área. Uma janela de baú que ainda precise de
coleta manual interrompe o ciclo; não transfere itens de uma janela de inventário.

O painel mostra as **recompensas registradas**, agrupadas por descrição e
quantidade de ocorrências, e quantos ciclos foram concluídos nesta ativação.
Se houver muitos tipos, alterna as páginas a cada dez segundos.
`/saqueauto recompensas` mostra a lista completa no chat local.
O histórico fica em `avisa-areia/recompensas-saque.json`, separado por servidor,
e continua disponível depois de reiniciar o jogo. Título, subtítulo e mensagem
repetida do mesmo prêmio contam uma vez. Se só chegar a confirmação, registra
`Recompensa confirmada (sem descrição)`. Os logs antigos não continham as
descrições das recompensas; o registro começa nesta versão.

Mensagens explícitas de azar ou baú vazio, como `Azar!`, `Você não encontrou nada`
ou `Não foi dessa vez`, também encerram a rodada e iniciam outra. O painel
registra esses baús em **Baús sem prêmio**, separados das recompensas. Se um
título genérico de recompensa for seguido por uma mensagem de vazio, remove
o prêmio provisório e registra apenas o resultado sem prêmio.

Na versão 1.12, a câmera do Saque acompanha os alvos mais rapidamente, com
aceleração limitada, e mantém o alvo próximo para evitar trocar de direção
por pequenas diferenças de distância. A câmera da mineração mantém seus ajustes.
Na Ilha Kraken, o destino da primeira recompensa é **X=32, Y=48, Z=-3**, informado
pelo usuário. Segue até lá por trechos, contornando obstáculos, mesmo sem
marcador visível. O desaparecimento do contador ao terminar a onda não impede
a coleta. Também reconhece a recompensa já disponível ao ligar H perto do
marcador. Essa coordenada só é usada quando o placar indica Ilha Kraken e o
jogador está perto da área e altura esperadas. Sem confirmar a recompensa
em um minuto, interrompe e registra diagnóstico.

Na versão 1.13, um contador positivo mantém a busca ativa. Um mob distante
ou atrás de parede é alcançado por uma rota pelo piso. Se não houver alvo
carregado, revisita as últimas posições recebidas e percorre pontos da área,
sem ficar repetindo o mesmo ponto bloqueado. Ao localizar o inimigo, retoma
o combate; depois da conclusão da onda segue para o baú. O HUD informa quando
está procurando o último mob. A busca sem alvo tem limite acumulado de dois
minutos e permanece dentro da primeira área estimada; cada rodada tem limite
de quatro minutos para detectar uma busca travada.

Na versão 1.11 o recuo começa antes do contato, considera o grupo inteiro e
procura rotas laterais em torno de paredes, pilares e blocos baixos. Depois de
receber dano, aumenta temporariamente a distância. Com 35% de vida, avisa e
prioriza a retirada, mantendo os controles ativos. Não para no meio dos mobs
por vida baixa. Isso não garante sobrevivência nem recupera vida.
Movimento ou mira manuais, menus, troca/desgaste da arma, água, fogo, queda,
teletransporte inesperado e desconexão interrompem. O limite por rodada é quatro
minutos; as saídas e entradas comandadas pelo próprio ciclo aceitam a troca de
mundo e a rotação enviadas pelo servidor. Não usa cura ou comida automaticamente. H e G são modos exclusivos:
ligar um interrompe o outro. Também funciona sem capturar o cursor em segundo
plano enquanto o mundo continua carregado.

O comportamento foi adaptado à demonstração na Ilha Kraken. O teste local
reproduz caminho, degrau, zumbis, silverfish, baú comum e recompensa por
entidade com título de confirmação. O plugin e o modelo personalizado do baú
no servidor ainda precisam ser confirmados em uma rodada real com esta versão.
Se não reconhecer a recompensa, registra as entidades próximas e o placar em
`logs/latest.log`, com o prefixo `[saque diagnóstico]`.

### Rodar minimizado ou em outro aplicativo

Na versão 1.8, ligue a automina com **G** e depois minimize o Minecraft ou use
Alt+Tab. Ela continua procurando, quebrando e coletando areia. A mira e o ataque
são controlados dentro do jogo, sem precisar capturar o mouse: seu cursor fica
livre para usar outros programas.

Enquanto a automina está ativa, a perda de foco não abre o menu automático e
o jogo mantém 60 FPS em segundo plano para preservar o ritmo dos ticks e da
câmera. As opções salvas de pausa e de FPS não são alteradas. Ao desligar,
volta a valer o comportamento normal do Minecraft.

Para parar, volte ao jogo e aperte **G**, use os controles manuais ou abra um
menu. Teclas e cliques em outros aplicativos não são tratados como controles
manuais do Minecraft. As proteções de dano, ferramenta, piso e desconexão
continuam funcionando em segundo plano.

### Aviso do Windows quando a automação fica presa

Na 1.21.0, um vigia usa as coordenadas horizontais para avisar quando a
automina ou o Saque passam cerca de 20 segundos numa área menor que dois
blocos. Pequenos solavancos, saltos e movimentos da câmera não contam como
avanço. O aviso também cobre paradas inesperadas e inclui o nome do jogador,
o modo, a instância e, quando disponível, a causa da parada.

Exibe uma notificação nativa do Windows e toca um som do sistema,
independente do volume do Minecraft. Não repete enquanto continuar preso;
rearma depois de deslocamento real ou de uma nova ativação. Paradas manuais
por G/H, controles e menus manuais não geram aviso. Transições normais do
ciclo de Saque suspendem a contagem. O relógio do vigia funciona em outra
thread para continuar observando se o tick do cliente travar.

Comandos: `/areia notificacoes`, `/areia notificacoes ligar`,
`/areia notificacoes desligar` e `/areia notificacoes testar`.
No arquivo `config/avisaareia.properties`, as opções são
`notificacoesWindows=true`, `somNotificacoesWindows=true` e
`paradoSegundos=20` (mínimo 15). Cada instalação possui sua configuração.

A notificação usa [NotifyIcon do Windows](https://learn.microsoft.com/en-us/dotnet/api/system.windows.forms.notifyicon.showballoontip)
em um processo PowerShell oculto e temporário, iniciado só quando há um aviso.
O vigia não altera os 60 FPS usados pela automação em segundo plano.
Teste no Minecraft: `./gradlew build runClientGameTest -PnotificationTest`.

### Monitoramento pelo Discord

A integração do Discord está documentada em [discord_bridge/README.md](discord_bridge/README.md).
O monitoramento por logs funciona com o jogo atual aberto. O controle remoto
requer carregar a versão 1.22.0 do mod em um próximo reinício; a instalação em
uso não foi substituída durante a sessão de 29/10.

### Contornar a borda da mina

Na versão 1.9, a automina lê a borda real enviada pelo servidor. Quando o
trajeto se aproxima dela, interrompe o avanço durante um giro suave, sai
diagonalmente para outra faixa e retoma a mineração em direção ao interior.
Isso também funciona se G for ligado com o jogador já encostado na borda.

A antecipação é de aproximadamente seis blocos. O deslocamento para a nova
faixa é de até dez blocos; em minas menores, as distâncias são reduzidas.
O planejamento considera os cantos, o piso e os obstáculos conhecidos e
prefere pedra ainda não minerada. Não depende de a borda ser Z=1500 nem de
a mina estar centrada na origem. Se não houver saída segura, para e informa
o motivo. Alvos de areia fora da borda não iniciam uma coleta inacessível.

| Comando | O que faz |
| --- | --- |
| `/areia` | situação atual e onde está o arquivo |
| `/areia ligar` | liga os avisos e o highlight |
| `/areia desligar` | desliga avisos, som e highlight |
| `/areia highlight` | alterna apenas o highlight |
| `/areia highlight ligar` / `/areia highlight desligar` | define o estado do highlight |
| `/areia resumo` | alturas e biomas com mais areia neste servidor (todas as sessões) |
| `/areia resumo todos` | o mesmo, somando todos os servidores |
| `/areia som` | liga/desliga o som |
| `/areia limpar` | apaga os contornos (o arquivo continua) |
| `/areia auto` | inicia/interrompe a mineração automática |
| `/areia auto iniciar` | inicia a mineração automática |
| `/areia auto parar` | interrompe a mineração automática |

Em `config/avisaareia.properties` dá para mudar os blocos procurados
(`blocos=sand` por padrão; também aceita `minecraft:sand`), o raio da areia
visível e por quantos segundos o contorno fica. Para incluir outros tipos,
use por exemplo `blocos=sand,red_sand,suspicious_sand`.

## Compilar e testar

```powershell
$env:JAVA_HOME = "$env:APPDATA\PrismLauncher\java\java-runtime-delta"
.\gradlew build              # gera build/libs/avisa-areia-1.17.0.jar e roda os testes
.\gradlew runClientGameTest  # abre o Minecraft e simula uma mina com anti-xray
```

O teste dentro do jogo monta uma mina de pedra com um túnel enquanto o jogador
está longe (tudo chega junto com o chunk, como no servidor) e confere: areia na
parede do túnel avisa, areia enterrada não, areia revelada perto avisa e longe
não, andar pelo túnel acha a próxima, quebrar com clique tira o contorno e o
resumo lê o arquivo.

Também confere N e os comandos de ligar/desligar, o estado salvo, o controle
separado do highlight e a restauração de areia revelada enquanto estava desligado.

O segundo teste exercita a automina em sobrevivência: quebra e desgaste da
picareta, avanço até a próxima borda, coleta e retomada ao detectar areia, preservação do
piso e teto, teclas liberadas ao parar, interrupção por controles/menu,
proteção da ferramenta e respeito a uma vala. Os testes são locais e não
simulam o plugin nem as habilidades específicas do servidor.

Um cenário com frente larga e sobras em alturas diferentes mede o ritmo por
320 ticks: avanço em pelo menos 75% dos ticks, correções laterais, mira na
pedra, blocos quebrados e progresso na direção inicial. Verifica o limite de
giro e de recuos mesmo com pedra atrás do jogador. Também verifica que piso e teto
continuam intactos após minerar com A/D.

O teste de coleta também cobre múltiplas colunas laterais, areia alta, drops
recolhidos, retomada na direção inicial, cancelamento por G, inventário cheio
e recusa de uma rota através de uma vala.

O teste de segundo plano minimiza a janela real do Minecraft de teste e
verifica avanço, quebra, coleta e retomada sem mouse capturado, com a pausa
por perda de foco habilitada. Também verifica a restauração do limite de FPS
ao parar e o cancelamento por controles e menus depois de restaurar a janela.

O teste da borda usa uma mina com piso Y=0 e limite real em Z=1500. Verifica
os quatro lados, um canto e uma partida já encostada na borda, com giro
suave, corpo dentro da mina, mudança de faixa e coleta depois do desvio.

O teste de Saque percorre um caminho com degrau, derrota zumbis e silverfish,
abre um baú e repete o combate com uma recompensa de entidade e confirmação
por título. Também verifica controle manual, dano normal, vida baixa e vala.
Na versão 1.11, também enfrenta três ondas de 28 mobs com IA entre paredes,
pilares e caixas, sem armadura, força, cura ou regeneração. Mede vida perdida,
recuo e deslocamento lateral. Um caso começa com cinco pontos de vida e seis
zumbis, para verificar a retirada em estado crítico. O ataque nesse mundo de
teste tem velocidade aumentada para aproximar o ritmo do combate no servidor.
Para rodar somente esse cenário: `./gradlew runClientGameTest -PraidOnly`.
Na 1.12, os testes também fazem o caminho até 32,48,-3 com o contador removido,
contornam uma parede e confirmam um baú comum ou uma entidade recebida durante
a aproximação. Os abates do combate ativo são conferidos nas estatísticas
do servidor integrado.
Na 1.13, verifica um último mob distante, um encoberto por parede, patrulha
sem entidade carregada e retomada pela última posição conhecida. Cada caso
exige derrotar o alvo e só abrir o baú depois do contador zero.
O teste de ciclo da 1.14 simula os comandos e os três menus, com confirmação
atrasada dos cliques, três recompensas, retorno ao spawn em outra dimensão,
nova entrada e cancelamento por H dentro do menu. Também verifica histórico
sem duplicação e interrupção ao receber um menu desconhecido.
Para rodar só o ciclo: `./gradlew runClientGameTest -PloopOnly`.

Os testes da câmera verificam a passada nos dois sentidos, limites de
velocidade/aceleração, mudanças de direção e consistência entre 30 e 144 FPS.

## Medir a velocidade para encontrar areia

O coletor externo acompanha as mensagens da automina nos logs do perfil, sem
alterar o jogo nem exigir reinício:

```powershell
python scripts/sand_score.py --watch-seconds 3600
```

O score é **achados por minuto com automina ativa**. O denominador inclui o
tempo em que ela ficou procurando sem achar, inclusive rodadas interrompidas.
Na versão 1.7, o tempo de coleta automática também entra no denominador.
Pausas com o modo desligado ficam fora. A média efetiva é o total de tempo ativo
dividido pelos achados; mediana e P90 descrevem as rodadas bem-sucedidas.

Um ciclo de coleta conta como um achado; vários blocos no mesmo ciclo não
inflam o contador. Nas versões anteriores, a parada por areia contava como
um achado e a coleta manual ficava fora. Os scores dessas versões têm,
portanto, escopos diferentes. Mensagens repetidas no chat e
reinícios imediatos sobre a mesma areia não aumentam o contador. A comparação
inicial exige 30 achados e pelo menos cinco minutos ativos por versão. As
últimas 30 rodadas também ficam registradas para acompanhar a média recente.

Os resultados ficam em `avisa-areia/score/`, dentro do perfil: `relatorio.md`,
`resumo.json` e `rodadas.csv`. Os tempos atuais têm resolução de um segundo.
Versões, regiões e picaretas diferentes precisam de amostras comparáveis antes
de concluir que uma estratégia é melhor.

Testar o coletor: `python -m unittest discover -s scripts -p test_sand_score.py`.

## Comparar estratégias no Minecraft local

O ensaio de desempenho reconstrói a mesma mina para cada estratégia, com
quebra instantânea, veios ocultos revelados por proximidade e variações de
densidade e de remoção em área. Ele mede tempo até aparecer areia e inclui
as tentativas que terminam sem achado, em vez de avaliar só o avanço.

```powershell
$env:JAVA_HOME = "$env:APPDATA\PrismLauncher\java\java-runtime-delta"
.\gradlew.bat runClientGameTest -PsandBenchmark -PbenchRounds=24 -PbenchStage=meu-teste -PbenchSeed=104000 '-PbenchProfiles=baseline,vertical' -PbenchCap=600
python scripts/analyze_benchmark.py benchmarks/meu-teste.csv --output benchmarks/meu-teste-summary.json
python scripts/audit_benchmark.py benchmarks/meu-teste.csv
```

O cenário é uma aproximação do ambiente, sem o plugin original do servidor.
O método completo está em [benchmarks/README.md](benchmarks/README.md) e os
resultados comparativos em [benchmarks/RESULTS.md](benchmarks/RESULTS.md).
