# Automina em segundo plano — versão 1.8.0

A automina continua buscando e coletando areia depois de Alt+Tab ou de
minimizar a janela. A mira e o ataque usam o estado interno do Minecraft,
permitindo usar o cursor normalmente em outros programas.

Com a automina ligada, o mod evita somente a abertura automática do menu por
perda de foco, permite o ataque normal sem mouse capturado e mantém 60 FPS
em segundo plano. Teclas em outros aplicativos não são consultadas como
controle manual. Ao desligar, o comportamento normal de pausa e FPS volta
a valer; nenhuma opção de pausa/FPS é salva ou alterada.

Uso: abrir o perfil 1.21, ligar com G e minimizar. Para parar, restaurar o
jogo e apertar G, usar os controles manuais ou abrir um menu. As verificações
de dano, ferramenta, altura, piso, coleta e desconexão continuam ativas.

Validação concluída em 28/10/2026:

- 15 testes Java e nove testes Python passaram.
- Os cenários anteriores de mineração, coleta, controles e proteções passaram.
- O teste confirmou a minimização real pela propriedade nativa GLFW_ICONIFIED.
- Com o mouse liberado e pausa por perda de foco habilitada, houve avanço,
  quebra de blocos, coleta de areia e retomada da busca enquanto minimizado.
- Mover o cursor fora de foco não interrompeu a automina.
- Ao parar ainda minimizado, o limite normal de 10 FPS voltou e os controles
  foram liberados.
- Após restaurar, controles manuais e abertura de menu voltaram a interromper.

O Fabric Client GameTest suprime eventos nativos de foco e minimização. Por
isso o teste consulta a minimização diretamente no GLFW e espelha esse valor
no campo que o callback normal atualizaria. Esse acesso existe apenas no mod
de teste; o arquivo instalado não contém esse código.

Instalação verificada por SHA-256 no perfil Modrinth 1.21, com backup da
versão 1.7: [registro da instalação](install-1.8.0.json).
