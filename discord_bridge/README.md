# Avisa Areia no Discord

Um bot atende os perfis `modrinth` e `sklauncher`. O token fica em
`%APPDATA%\AvisaAreiaDiscord\config.json`, fora do código e dos perfis Minecraft.
O acesso exige simultaneamente usuário, servidor e canal configurados.
Não usa o intent privilegiado de conteúdo de mensagens nem abre portas locais.

Comandos no canal configurado:

- `/ganhos [instancia]`: histórico dos baús e areia registrada.
- `/saque status [instancia]`: estado das contas.
- `/saque iniciar instancia`: inicia o ciclo na instância escolhida.
- `/saque parar instancia`: para o ciclo naquela instância.
- `/saque ilha instancia nome`: salva a ilha para as próximas entradas, por exemplo `Pantanal` ou `Kraken`; interrompe o ciclo atual e não inicia outro automaticamente.
- `/servidor rejoin instancia`: reconecta, faz login, usa a bússola, escolhe RankUP e retoma o Saque.
- `/servidor desconectar instancia`: para as automações e sai do servidor, mantendo o jogo aberto.
- `/servidor status [instancia]`: conexão e etapa do rejoin.
- `/controle status [instancia]`: mostra pausas por contato e o estado da conta.
- `/controle retomar instancia`: libera a pausa após você revisar o alerta e tenta retomar o modo anterior.

Na versão 1.24.0, o nick monitorado é sempre o da conta conectada, sem nome fixo
no código. Menções completas (sem diferenciar maiúsculas), possíveis mensagens
privadas e pedidos com prefixo de staff pausam as automações. O relatório
estruturado do Saque, avisos nativos de conquista, entrada e morte, mensagens
assinadas do próprio jogador e actionbar não
acionam essa pausa. Um prefixo de staff é apenas um sinal; não comprova a função.

A pausa é salva em `avisa-areia/attention.json` e bloqueia G/H, comandos de início
e rejoin até `/controle retomar`. O bot envia a mensagem recebida e uma captura
do renderizador do Minecraft, incluindo quando o jogo está sem foco. Não captura
a área de trabalho. O bot precisa da permissão **Anexar arquivos** no canal.
Notificações e som do Windows respeitam as opções já configuradas.

Teletransportes recebidos do servidor com salto horizontal de pelo menos seis
blocos ou vertical de quatorze blocos também pausam durante automação. São
ignorados carregamento inicial, transições esperadas do Saque/rejoin e impulsos
verticais menores dos zumbis. Esses sinais não identificam todo contato possível.

O bot avisa ganhos novos, baús vazios, derrotas e alertas do vigia. Aguarda a
descrição final do baú antes de reportar, evitando contar título e subtítulo
como recompensas diferentes. Menções do Discord ficam desativadas.

Na versão 1.25.0, `/saqueauto ilha Pantanal` (no Minecraft) e `/saque ilha`
(no Discord) usam o nome visível no menu. A ilha e a dificuldade ficam em
`config/saqueauto.properties` e são preservadas ao alterar uma delas. Arquivos
antigos continuam usando Kraken. O menu é pesquisado pelo nome, sem coordenadas
fixas ou fallback para outra ilha. A tela de confirmação recusa uma cidade
diferente. Ao iniciar em outra ilha, o ciclo retorna ao spawn antes de entrar
na ilha escolhida.

Na versão 1.25.1, o planejamento aceita escadarias longas em trechos, mantendo
o limite de queda por passo. Slimes invisíveis sem nome não são tratados como
inimigos e podem servir de hitbox do baú. A confirmação do Pantanal
`Colete em /saque na seção de Recompensas.` encerra a área e reinicia o ciclo.
O registro indica recompensa armazenada quando o servidor não descreve o item.
Entradas retomadas já na onda 2 ou posterior voltam ao spawn para uma nova run.
Interrupções por caminho bloqueado também salvam terreno e posição para análise.

Pantanal recebe detecção de outros monstros hostis, prioridade a alvos feridos
ao alcance e desvio de teias, incluindo saída de uma teia já ocupada. As
coordenadas fixas do baú do Kraken não são usadas no Pantanal. Os testes cobrem
seleção, troca de ilha e combate/rota simples; não comprovam vitória nas 13
ondas do servidor. Relatórios estruturados de outras ilhas também são excluídos
da pausa por menção ao nick.

## Sem reiniciar o Minecraft

O modo de compatibilidade lê os logs e o histórico da versão 1.21.0 que já
está rodando. Permite monitorar e consultar pelo celular sem enviar teclas,
mover janelas ou alterar a automação. Iniciar/parar são recusados nesse modo.
A identificação do processo combina PID e horário de criação para não
confundir um processo reutilizado. As associações da sessão ficam em
`legacy-processes.json`, no diretório do bot.

## Controle no próximo reinício

A versão 1.22.0 do mod acrescenta a ponte local. Os comandos usam IDs únicos,
expiração de dez segundos e identificação da inicialização do cliente.
Pedidos atrasados ou de uma inicialização antiga são recusados. O Minecraft
executa a ação na própria thread e grava uma confirmação; falta de resposta
nunca é anunciada como sucesso. Não aceita comandos de chat arbitrários.

O Minecraft precisa estar aberto; rejoin também funciona na tela de desconexão.
O bot não inicia o launcher e não pode controlar uma instância fechada.
G/H, intervenções manuais e `/saque parar` cancelam o rejoin.

Na versão 1.23.0, `%APPDATA%\AvisaAreiaDiscord\rejoin.json` guarda apenas
localmente `server`, `password` e `selector` (`RankUP`). A senha não é enviada ao
Discord, aos arquivos de pedidos nem aos logs do mod. O servidor de destino é
configurado nesse arquivo; não pode ser trocado por texto livre no Discord.
São tentativas limitadas, com prazo por etapa, sem repetição de senhas recusadas.
Somente menus com título de seleção de servidor e opção RankUP são clicados.
A confirmação final exige o combate do Saque ativo, preservando a dificuldade.
Pacotes de recursos respeitam a preferência já salva para o servidor.

Os programas instalados ficam em `%APPDATA%\AvisaAreiaDiscord`. Use
`iniciar-bot.cmd` e `parar-bot.cmd`; a parada ocorre pelo próprio loop do bot.
Um bloqueio do Windows impede bots duplicados. Após a primeira conexão,
a versão nova do mod pode iniciar esse bot ao abrir o Minecraft, sem criar
uma tarefa de inicialização do Windows. Para trocar o token, edite o arquivo
local e pare/inicie o bot. Nunca cole o token no chat ou no repositório.

Testes: `python -m unittest discord_bridge.test_core` e
`./gradlew build runClientGameTest -PdiscordTest`.
Rejoin: `./gradlew runClientGameTest -PrejoinTest` abre um servidor TCP local,
testa login fictício, bússola, menus, dificuldade, retomada, desconexão,
senha recusada, menu inesperado e cancelamento.
Contato: `./gradlew runClientGameTest -PattentionTest` verifica chat recebido,
captura PNG, pausa persistente, bloqueios, retomada e teletransportes.
Ilhas: `./gradlew runClientGameTest -PislandTest` verifica menus, RPC, troca de
mapa, recusa de ilha incorreta, esqueleto e barreira de teias.
Correção do Pantanal: `./gradlew runClientGameTest -PpantanalFixTest` reproduz
descida de 11 blocos, slime invisível, confirmação por chat e reinício da rodada.
Entrada do Pantanal: `./gradlew runClientGameTest -PentryReplay` reproduz a
parada real registrada na borda, com piso de chegada reconstruído em Y=46.
A versão 1.25.2 permite queda de até seis blocos apenas nessa aproximação,
com piso e coluna livres verificados, sem encerrar o ciclo durante a descida.
Desde 1.25.3, a primeira entrada em combate no Pantanal exporta a geometria
carregada em `avisa-areia/saque/mapas/ilha-pantanal.json.gz`: região de 97×97
blocos, entre Y=34 e Y=70, estados completos e lista de chunks ausentes.
O baú dessa primeira área fica em `-2 46 -31`.
O diagnóstico registra a quantidade de ataques e quantos estavam carregados.

`./gradlew runClientGameTest -PpantanalCombatTest -ParenaMap=benchmarks/pantanal-arena.json.gz -PcombatRounds=8`
reconstrói esse mapa sem completar lacunas com piso artificial, confere os
estados reconstruídos e repete quatro grupos de mobs registrados em derrotas.
O teste exige captura sem chunks ausentes. IA, mitigação de dano e habilidade
usam uma aproximação vanilla; os desafios do plugin precisam de validação no servidor.
Na 1.25.4, `mobs-<rodada>.json.gz` registra variantes, equipamentos completos,
atributos e modificadores, nomes/textos de vida, golpes, telas de desafio,
velocidade do jogador e `frozenTicks`. A vida exibida pelo plugin pode diferir
da vida vanilla da entidade; essa diferença precisa ser calibrada pelos golpes observados.
`-PmobCatalog=<arquivo.json.gz>` reaplica um catálogo ao teste com nomes,
equipamentos, efeitos e atributos capturados. `-PcombatEffects` executa modelos
de Frenesi e Congelamento: velocidade +25% de Frenesi foi observada; dano extra
e progressão de congelamento são parâmetros de estresse estimados.

Referências: [comandos do Discord](https://docs.discord.com/developers/interactions/application-commands)
e [API de interações do discord.py](https://discordpy.readthedocs.io/en/stable/interactions/api.html).
