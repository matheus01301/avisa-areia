# Desvio da borda — versão 1.9.0

A automina usa os quatro limites do WorldBorder recebido pelo cliente. Ao
prever a borda aproximadamente seis blocos adiante, interrompe o avanço
durante um giro suave. Depois segue em diagonal por até dez metros para
mudar de faixa e volta a minerar para o interior, evitando refazer o mesmo
túnel. As distâncias se adaptam a minas pequenas.

As opções de saída consideram o piso, os perigos e os obstáculos conhecidos,
com preferência por pedra ainda não minerada. Nos cantos, o planejamento
escolhe uma direção para o interior. Sem saída segura, o modo para. Areia
fora da borda não entra na fila de coleta.

Validação de 28/10/2026:

- 20 testes Java e nove testes Python passaram.
- Os cenários anteriores de avisos, coleta, controles, proteções e janela
  minimizada passaram.
- O teste de borda criou um WorldBorder de 40 blocos, centrado em X=145,
  Z=1480, com limite máximo real em Z=1500 e piso de bedrock em Y=0.
- Passaram seis partidas: aproximação dos quatro lados, canto em
  X=164,7/Z=1499,7 e partida já encostada em X=145,33/Z=1499,7.
- Em cada partida, a automina continuou ativa, manteve o corpo dentro da
  mina, permaneceu em Y=1 e concluiu a mudança de faixa com giro suave.
- No caso equivalente à imagem, terminou o desvio aproximadamente em
  X=139,30/Z=1491,41. Também coletou areia após o desvio e respondeu a G.

O arquivo foi instalado no perfil Modrinth 1.21 com backup da 1.8 e
verificação SHA-256: [registro](install-1.9.0.json).
