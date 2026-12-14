# Coleta automática — versão 1.7.0

Quando o detector encontra areia, a automina passa a alcançá-la pelo piso,
abrir a passagem, quebrar a areia e recolher os drops. Ao terminar os alvos
conhecidos, retoma a busca na direção definida ao apertar G. A aproximação
da mira usa o mesmo controle de velocidade e aceleração da câmera.

O caminho prioriza espaço aberto e pode remover pedra natural. A coleta de
areia alta pode exigir abrir o acesso acima da cabeça, até três blocos acima
do piso. O piso permanece protegido. G, controles manuais e as proteções
existentes continuam interrompendo a automina. Falta de caminho seguro,
inventário sem espaço ou coleta que não termina também provocam uma parada.

Validação concluída com `gradlew.bat build runClientGameTest`:

- 15 testes Java passaram: câmera, transição de mira para coleta, rota e logs.
- Nove testes Python passaram, incluindo achados durante automina contínua.
- No Minecraft, coletou quatro areias em três colunas, incluindo um alvo alto.
- Retomou a direção original, recebeu um segundo veio e recolheu mais duas
  areias, continuando ativa sem novo G.
- Cancelamento por G, inventário cheio e recusa de travessia de vala passaram.
- Os cenários anteriores de avisos, highlight, mineração e proteções passaram.

O arquivo foi instalado no perfil Modrinth 1.21 com backup da versão 1.6 e
verificação SHA-256: [registro da instalação](install-1.7.0.json).

O contador reconhece os novos eventos de descoberta sem depender de desligar
a automina. Cada ciclo de coleta conta como um achado, independentemente de
quantos blocos contenha. O tempo de coleta passa a fazer parte do tempo ativo;
assim, o score da 1.7 não é diretamente comparável ao score de busca das
versões que paravam para coleta manual. Os ganhos de 9,4% do ensaio anterior
referem-se à mudança de câmera da versão 1.6, não à coleta contínua da 1.7.
