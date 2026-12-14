# Menus reais e nova run após `/spawn` — 1.15.0

O usuário mostrou os menus **Selecione uma cidade** e **Saque — Tripulação**.
O log real registrou dois problemas:

- Após clicar em `Iniciar saque`, o menu da cidade trazia nove slots com nome
  `Ilha Kraken` e descrições iguais. Eles formam o ícone grande de 3×3. O
  seletor anterior exigia um único item e recusava essa opção.
- Às 18:01:43 de 28/10/2026, confirmou a recompensa. Às 18:01:44 enviou `/spawn`
  e interrompeu por `conexão alterada ou desconectada`. A conexão de jogo foi
  renovada durante a transição prevista.

## Correção

O seletor agrupa apenas itens contíguos com o mesmo nome e a mesma descrição,
e escolhe o centro do grupo. Não agrupa botões separados ou condições/preços
diferentes. No cartão real de nove slots, o centro é o slot 10. As decisões
continuam baseadas no conteúdo e na geometria dos slots, sem depender de uma
coordenada fixa da janela.

Reconhece os títulos decorados do servidor, inclusive letras pequenas e o
`ѕ` usado no título. H pode retomar a sequência a partir do menu de cidade
ou da tripulação. Uma tela antiga que ainda aguarda resposta não faz o ciclo
voltar para a etapa anterior.

Durante saída ou entrada prevista, aguarda o período de reconfiguração e
adota o novo listener de jogo. Preserva o limite de 45 segundos e exige o
mesmo transporte ou endereço do servidor. Não cria conexões ou reconecta
automaticamente; telas de desconexão e trocas inesperadas continuam parando.

## Validação

Os testes unitários reproduzem o cartão 3×3, escolhem seu centro e rejeitam
botões separados ou requisitos diferentes. Também reconhecem os títulos
reais decorados.

O teste dentro do Minecraft usa os menus de quatro linhas, nove itens da
Ilha Kraken com a mesma descrição e o botão `Iniciar` da tripulação. O
primeiro `/spawn` troca de dimensão e solicita uma reconfiguração real de
protocolo; o teste precisa confirmar que o ciclo aceita o novo listener,
retorna aos menus e completa outras runs.

Também verifica H para retomar cidade/tripulação já abertas, contagem e
descrições dos prêmios, cancelamento no menu e rejeição de um menu desconhecido.
O cenário local não usa o plugin original do servidor.

## Resultado final

`build runClientGameTest -PloopOnly` passou em 1min22s. Passaram 35 testes Java
e nove testes Python. O cenário confirmou:

- Três recompensas, três `/spawn` e a quarta abertura de `/saque`.
- Seleção do centro do mosaico real de nove slots e do botão da tripulação.
- Reconfiguração nativa de protocolo após o primeiro `/spawn`, com renovação
  do listener e manutenção do ciclo.
- H retomando os menus de cidade e tripulação já abertos e concluindo a entrada
  a partir de cada um deles.
- Recompensas sem duplicação, cancelamento por H no menu e rejeição de um menu
  sem a opção esperada.

Dados: [JSON](saque-1.15.0-results.json). Log: `build/loop-test-1.15.0.log`.
A validação desta alteração focou os menus e a continuidade do ciclo; a
regressão completa de combate/mineração havia passado na 1.14 e esses módulos
não foram modificados nesta correção.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.14.0 e SHA-256 conferido. [Registro](install-1.15.0.json).
