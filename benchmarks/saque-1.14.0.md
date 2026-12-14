# Ciclo contínuo e histórico de recompensas — 1.14.0

H controla o ciclo completo: entrada por `/saque`, seleção de **Iniciar saque →
Ilha Kraken → Iniciar**, combate da primeira área, recompensa confirmada,
`/spawn`, espera da saída e nova entrada. Não há limite total de ciclos.

O coordenador fica separado do combate. Isso permite aceitar as trocas de
mundo, tela de carregamento e rotação esperadas na saída/entrada. O combate
continua com seus limites por rodada, busca, preservação de vida e controles
manuais. Qualquer interrupção inesperada do combate interrompe o ciclo.

## Menus e cancelamento

- Seleciona pelo nome do item, normalizando cores, acentos, decoração e
  letras pequenas usadas no nome da ilha.
- Exclui itens do inventário do jogador, exige um candidato único e não
  usa coordenadas da janela ou slots fixos.
- Espera estabilidade do menu e confirmação do servidor antes da etapa
  seguinte. Mudanças previstas apenas pelo cliente não confirmam a troca.
- Não repete cliques para tentar vencer atraso do servidor. Se a opção
  não aparecer em 15 segundos, registra os itens do menu e interrompe.
- H cancela inclusive no inventário do menu. Teclas ou cliques manuais,
  outros menus, morte, conexão alterada e transições sem resposta também
  interrompem. Uma transição de mundo pode levar até 45 segundos.
- Uma janela de recompensa que exija coleta manual não inicia outra rodada.
  O ciclo exige confirmação de recebimento da recompensa.

## Recompensas

O histórico é separado por endereço do servidor e salvo atomicamente em
`avisa-areia/recompensas-saque.json`. O painel agrupa descrições reais e suas
ocorrências, mostra o total e os ciclos desta ativação. Páginas alternam a cada
dez segundos quando necessário; `/saqueauto recompensas` mostra a lista completa.

O título confirma o prêmio; o subtítulo atualiza a descrição do mesmo registro.
Mensagens duplicadas não aumentam o total. Também aceita uma confirmação pelo
chat de sistema, enquanto o mod está aguardando a recompensa. Não aceita
conversas de outros jogadores ou frases de recompensa indisponível.

Se faltar a descrição, registra isso explicitamente. Uma busca nos logs antigos
do perfil não encontrou confirmações automáticas recuperáveis com descrições.
Não foram inventados totais anteriores; o histórico começa na nova versão.

## Cenário de teste

Um servidor integrado implementa os comandos e três menus do fluxo informado,
com opções mudando de slot, uma opção da etapa seguinte como distração no menu
anterior e atraso de um segundo na confirmação de cada clique.

O teste repete três recompensas e seus `/spawn`, volta a abrir `/saque` pela
quarta vez e interrompe com H dentro do menu. A primeira saída muda de dimensão
para exercitar a troca de mundo. Alterna confirmação por título/subtítulo e
por mensagem de sistema. Confere contagem única e as descrições no histórico.
Um menu sem a opção esperada deve parar sem clicar em outro item.

Os testes unitários verificam persistência, agregação, separação por servidor,
duplicatas e exclusão de mensagens que não confirmam um prêmio. O cenário local
reproduz os nomes e a sequência informados, sem o plugin original do servidor.

## Resultado final

`build runClientGameTest` passou em 7min04s. Passaram 32 testes Java e nove
testes Python, além dos cenários completos de avisos, mineração, coleta,
janela minimizada, borda, quatro casos de busca e recompensas.

O cenário do ciclo confirmou três prêmios, três `/spawn` e uma quarta abertura
de `/saque`, sem um limite automático de rodadas. Passou a sequência dos três
menus com atraso de um segundo entre cada clique e resposta. A saída pela
outra dimensão, confirmações pelo chat e título/subtítulo, histórico sem
duplicação, H no menu e rejeição do menu desconhecido também passaram.

As três ondas de combate tiveram 28 abates creditados cada, em 21,4, 24,4 e
26 segundos, com menor vida de 20, 20 e 19 pontos. O caso de vida crítica
continuou ativo e vivo. Os dados são locais, não uma medição do plugin real.

Dados: [JSON](saque-1.14.0-results.json). Log:
`build/full-test-1.14.0.log`. Captura do painel durante o teste:
`build/run/clientGameTest/screenshots/0019_saque-ciclo-recompensas.png`.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.13.0 e SHA-256 conferido. [Registro](install-1.14.0.json).
