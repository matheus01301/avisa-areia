# Trapdoors no retorno e baú sem prêmio — 1.16.0

O usuário relatou ficar preso em uma trapdoor no retorno ao baú e parar quando
o resultado era azar, sem prêmio.

## Navegação

A rota anterior verificava apenas os centros das células e tratava a altura
máxima da colisão como piso. Uma folha vertical podia virar um degrau fictício
e uma transição entre centros podia atravessar uma parede fina. O controle
também podia continuar tentando o mesmo trecho até o limite da recompensa.

A nova verificação exige apoio no centro e em parte da área dos pés. Testa a
passagem do corpo ao longo de cada ligação da rota, com amostras de até 0,2
bloco. Mantém degraus, lajes e trapdoors horizontais como pisos válidos, mas
rejeita folhas verticais e apoios estreitos como pisos artificiais. O combate
usa a mesma verificação de terreno.

Sem progresso horizontal por cerca de um segundo, bloqueia temporariamente
a ligação tentada, recalcula e procura uma saída para trás ou lateral. Saltar
sem sair do lugar não reinicia esse contador. O controle usa uma projeção
compatível com o movimento por tick e acompanha a próxima curva antes de
focar o baú próximo.

## Baú vazio

Retornos explícitos como `Azar!`, `Você não encontrou nada` e `Não foi dessa vez`
encerram a primeira área sem prêmio. O ciclo aceita esse resultado como rodada
concluída e continua com `/spawn` e os menus da próxima entrada.

O histórico persiste a contagem de baús sem prêmio por servidor em um campo
separado, mantendo compatibilidade com o arquivo anterior. Não soma esses
casos ao total de recompensas. Se o servidor envia primeiro um título genérico
e depois confirma o vazio, cancela o registro provisório. Mensagens duplicadas
não aumentam a contagem. O painel mostra a contagem separada de baús sem prêmio.

## Cenários de teste

O teste da rota usa o destino real 32,48,-3, piso decorado, um barril, cerca,
trapdoors fechadas e folhas abertas nos quatro sentidos. Em seis partidas,
exige retornar ao baú e abrir a janela preservando a decoração. Na última,
retira temporariamente a velocidade do jogador para verificar recalculação
e retomada depois de restaurar o movimento.

O ciclo passa a testar quatro runs: três prêmios e um azar, com quatro
`/spawn` e uma quinta abertura de `/saque`. O azar não pode aumentar o total
de prêmios e precisa iniciar a próxima run. Os testes de menus reais,
reconfiguração da conexão, busca e combate continuam na regressão.

## Resultado final

`build runClientGameTest -PraidOnly` passou em 5min37s, com seis retornos ao
baú em piso decorado e recuperação após ausência de progresso. As três ondas
de 28 mobs tiveram menor vida de 17,5, 17,5 e 20 pontos; os casos anteriores
de busca, menus reais, reconfiguração e controles também passaram.

O usuário confirmou o texto real do resultado vazio: **Azar! / Você não
encontrou nada.** O teste foi repetido com esse título e subtítulo exatos:
`build runClientGameTest -PloopOnly` passou em 1min35s. Completou quatro runs,
sendo três prêmios e um vazio, enviou quatro `/spawn` e abriu `/saque` pela
quinta vez. O vazio não aumentou o total de recompensas e contou uma vez
na categoria separada.

Passaram 40 testes Java e nove testes Python. Dados:
[JSON](saque-1.16.0-results.json). Logs: `build/raid-test-1.16.0.log` e
`build/loop-empty-test-1.16.0.log`. As capturas da navegação foram preservadas
em `build/navigation-validation-1.16.0/` antes da repetição do teste do ciclo.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.15.0 e SHA-256 conferido. [Registro](install-1.16.0.json).
