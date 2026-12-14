# Câmera de combate e baú da Ilha Kraken — 1.12.0

O usuário confirmou que a 1.11 eliminou todos os mobs e perdeu menos vida,
mas demorou a atacar e não foi ao baú. Informou a posição do baú: **32, 48, -3**.

O log real confirmou início de luta às 16:42:04, ainda um mob às 16:42:36 e
parada às 16:42:39 por deixar de reconhecer o placar como Saque. A transição
para a recompensa dependia de um contador ou texto que desapareceu nesse
momento. A câmera usava o mesmo filtro da mineração: o centro só podia mudar
55 graus por segundo e acumulava atraso ao acompanhar alvos ou trocar de lado.

## Correção

- Câmera específica do combate, com velocidade máxima de 300 graus/s no
  giro e 180 graus/s na inclinação, e aceleração limitada. Sem o filtro lento
  do centro da passada da mineração. A câmera da automina não foi alterada.
- Mantém um alvo próximo enquanto continua acessível, evitando trocar de lado
  por diferenças mínimas entre alvos. Continua atacando somente o que a mira
  normal alcança, com linha de visão e no máximo cinco ataques por segundo.
- O texto `Ilha Kraken` e o marcador de recompensa também identificam o Saque.
  Depois da luta, o desaparecimento do contador permite passar à recompensa
  quando há um destino conhecido e não há mais inimigos carregados.
- O destino conhecido só é habilitado na Ilha Kraken, a menos de 100 blocos
  da coordenada e a menos de oito blocos da altura informada.
- Vai a **32, 48, -3** mesmo sem marcador visível, planeja por trechos quando
  o alvo está além da janela local e contorna os obstáculos conhecidos.
- Reavalia o objeto durante a aproximação para reconhecer uma interação que
  aparece/carrega depois. Aceita o baú comum ou a entidade do modelo próximo
  da posição informada. Não clica em jogadores ou no piso ao lado do alvo.
- Só confirma sucesso após o título/mensagem da recompensa ou abertura de
  janela. Se não alcançar e confirmar em um minuto, para com diagnóstico.
- H também pode retomar uma recompensa já disponível perto de seu marcador.

## Verificações

Os testes da câmera usam os mesmos alvos no controlador antigo e no novo.
Em 0,6 segundo, o novo chega a dois graus de um giro de 90 graus, enquanto o
antigo ainda não chegou a 35. Também acompanha um alvo a 120 graus/s com erro
inferior a 12 graus após o período inicial, limita a mudança por quadro e
mantém resultados consistentes entre 30, 60 e 144 FPS.

Os novos cenários do baú reproduzem Y=48 e o destino exato informado, uma
partida a 30 blocos e uma parede no caminho. Retiram o contador e o texto de
caminho ao acabar a luta. Um caso usa baú comum; o outro não tem marcador e
só recebe a entidade de interação durante a aproximação. A confirmação vem
do servidor integrado.

O combate ativo mantém três layouts de obstáculos e 28 mobs por rodada.
Nesta versão, o piso impede silverfish de se esconderem e o teste também
exige **28 abates creditados ao jogador no servidor integrado**, além da
ausência de mobs. A preparação espera os pacotes das 28 entidades antes de
iniciar. Isso distingue morte, ocultação no piso e atraso de rede.

O ensaio local usa IA vanilla, sem armadura, força, cura ou regeneração,
espada de netherite Afiada V e velocidade de ataque aumentada no mundo de
teste para aproximar o ritmo do servidor. Não reproduz o plugin original.
Os resultados de combate não são uma comparação pareada com a 1.11; a
comparação controlada entre versões é a resposta da câmera aos mesmos alvos.

## Resultado

`build runClientGameTest -PraidOnly` passou em 2min27s. Passaram 27 testes Java
e nove testes Python. Os cenários do Saque verificaram caminho, degrau, vala,
controles manuais, vida baixa, baú comum, recompensa de entidade e os dois
novos percursos até a coordenada exata com desaparecimento do contador.

| Rodada | Abates creditados no servidor | Tempo | Menor vida / 20 |
| --- | ---: | ---: | ---: |
| 0 | 28 | 23,8 s | 16,5 |
| 1 | 28 | 22,4 s | 20 |
| 2 | 28 | 26,4 s | 20 |

Média local: 24,2 segundos por onda. O caso crítico permaneceu com 5/20 de vida,
vivo e ativo durante oito segundos, com 96 ticks de recuo. A câmera mais rápida
continuou compatível com o planejamento de retirada.

Os dois casos de baú chegaram a 32,48,-3 contornando a parede. O contêiner comum
abriu; a entidade de interação, recebida somente depois de o jogador se
aproximar, recebeu uma interação e devolveu o título de confirmação.

Dados: [JSON](saque-1.12.0-results.json). Log:
`build/raid-test-1.12.0.log`. Esta execução focou o Saque; a regressão completa
da mineração havia passado na 1.11, e o código específico da mineração não
foi modificado nesta alteração.

Instalado no perfil Modrinth `1.21`, com fechamento normal do Minecraft,
backup da 1.11.0 e SHA-256 conferido. [Registro](install-1.12.0.json).
