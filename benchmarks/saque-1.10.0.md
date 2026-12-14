# Auto Saque — versão 1.10.0

Adaptado à demonstração manual de 28/10/2026, observada por capturas da janela
do Minecraft e entradas de movimento somente enquanto ela estava em primeiro
plano. A observação não controlou o personagem.

## Sequência observada

- Ilha Kraken, dificuldade Fácil, seis ondas. Entrada pela ponte e caminho
  inicial à frente, com desníveis.
- Placar/barra alterna entre `Siga o caminho!` e `Derrote os mobs!`. O placar
  informa `Mobs restantes: 28` no começo da primeira luta.
- Zumbis e silverfish; o jogador aproxima, recua e ataca repetidamente.
- Após 28 abates, aparece um baú personalizado com o texto
  `Colete a recompensa!` e `Onda #1`. A barra já indica a onda 2/6.
- Um clique direito entrega a recompensa diretamente: título `Recompensa!`
  e subtítulo `Você encontrou +15 Limite de Armazém.`

As imagens originais ficam em `build/saque-observation/20261028-154157/` e
`build/saque-observation/20261028-154527/`. Essas imagens são evidência da
demonstração manual, não de uma rodada automática no servidor.

## Implementação

H inicia/interrompe o modo; `/saqueauto` e seus subcomandos são locais. G
continua controlando a automina e os dois modos se interrompem mutuamente.
A entrada no Saque é manual. O jogador deve começar olhando para a primeira
área e segurando espada ou machado.

O modo caminha por superfícies com degraus, sem minerar. O combate escolhe
apenas zumbis, husks, afogados e silverfish vivos, usa a mira normal do jogo,
respeita alcance e linha de visão e faz no máximo cinco ataques por segundo.
O movimento e a câmera usam os controles internos do Minecraft.

O fim da luta depende da ausência de alvos e da indicação do placar/barra.
A recompensa é localizada pelo marcador recebido do servidor ou por um
contêiner que apareceu após o começo da luta. Aceita interação com entidade
ou bloco e para somente após abrir uma janela ou receber a confirmação da
recompensa. Não inicia a segunda área nem transfere itens do inventário.

Interrompe com controles manuais, menus, 30% de vida, arma trocada ou muito
gasta, água/fogo/queda, mudança de mundo, teletransporte ou quatro minutos.
Não cura automaticamente. Falhas ao reconhecer a recompensa registram
placar e entidades próximas no log para ajuste com dados reais.

## Validação local

O ensaio focado `runClientGameTest -PraidOnly` passou em 28/10/2026:

- H iniciou o modo a partir do placar.
- Percorreu o caminho e subiu um degrau de um bloco em sobrevivência.
- Derrotou dois zumbis e um silverfish usando ataques reais do cliente.
- Detectou o fim da onda e abriu um baú normal que apareceu depois da luta.
- Repetiu a luta e clicou numa entidade `minecraft:interaction` ao lado de
  um `text_display` com `Colete a recompensa!`.
- O servidor integrado recebeu uma interação de recompensa, enviou o título
  `Recompensa!`, e o modo confirmou a recompensa e parou.
- Movimento manual interrompeu; dano normal não interrompeu; vida baixa
  interrompeu e liberou os controles.
- Uma vala no caminho impediu o avanço e não causou queda.

O teste usa mobs sem IA e vida reduzida para verificar seleção, aproximação,
ataques e transições de estado de forma repetível. Não mede sobrevivência
contra os 28 mobs personalizados da Ilha Kraken. O plugin do servidor e a
representação exata do baú personalizado ainda exigem uma rodada real com
esta versão. O ensaio local reproduz a sequência, não o plugin original.

A regressão completa `build runClientGameTest` também passou em 3min38s:
avisos/highlight, mineração, coleta, cancelamento, janela realmente minimizada,
desvio dos quatro lados/canto da borda e todos os cenários de Saque acima.
Passaram 23 testes Java e nove testes Python. O jar de produção foi inspecionado
e não contém classes ou mixins de teste.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.9.0 e verificação SHA-256. [Registro de instalação](install-1.10.0.json).
