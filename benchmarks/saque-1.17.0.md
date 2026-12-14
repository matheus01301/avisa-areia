# Seleção persistente de dificuldade — 1.17.0

O usuário mostrou o botão **Dificuldade** da Tripulação e o menu
**Selecione uma dificuldade**, com Fácil, Normal, Difícil e Impossível.
Solicitou escolher Difícil nas novas runs.

## Implementação

`/saqueauto dificuldade facil|normal|dificil|impossivel` salva a escolha em
`config/saqueauto.properties`. Sem argumento, mostra a seleção e as opções.
A configuração inicial é Difícil e aparece no status do ciclo.

Após selecionar a Ilha Kraken, o ciclo lê `Dificuldade: ...` na descrição do
botão da Tripulação. Se já corresponder à configuração, pode iniciar. Caso
contrário, abre a seleção, clica na opção configurada, aguarda a resposta e
confere o valor ao voltar à Tripulação. Não inicia enquanto a dificuldade
exibida não corresponder à configuração. Não escolhe Fácil como fallback.

O reconhecimento de telas inclui o menu de dificuldade. H pode retomar essa
tela já aberta. A seleção respeita os mesmos controles manuais e confirmação
de menu do ciclo, sem depender de coordenadas da janela.

## Validação local

O servidor integrado simula o botão ao lado de Iniciar, as quatro opções e
a atualização da descrição ao voltar à Tripulação, com atraso nas respostas.
Cada nova entrada começa em Fácil para exigir a seleção explícita de Difícil.

O teste passou quatro runs, com três prêmios, um baú vazio, quatro `/spawn`
e uma quinta entrada por `/saque`. Todas as quatro verificaram Difícil antes
de iniciar. Também selecionou Fácil, Normal e Impossível separadamente,
retomou os menus já abertos e recusou iniciar quando o servidor ignorou a
mudança e continuou exibindo Fácil.

Os testes unitários verificam nomes com acentos, a descrição real do botão,
configuração inicial em Difícil, persistência de cada opção e preservação de
um arquivo inválido para diagnóstico. O cenário local não usa o plugin original.

`build runClientGameTest -PloopOnly` passou em 2min21s. O código de combate,
busca e navegação não foi modificado nesta versão.

Passaram 44 testes Java e nove testes Python. Dados:
[JSON](saque-1.17.0-results.json). Log: `build/loop-test-1.17.0.log`.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.16.0 e SHA-256 conferido. O arquivo de configuração do perfil foi
gravado com `dificuldade=dificil`. [Registro](install-1.17.0.json).
