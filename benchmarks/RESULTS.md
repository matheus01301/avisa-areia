# Ensaios de velocidade de busca — 24/10/2026

O objetivo é aumentar os achados por minuto de automina ativa, incluindo as
tentativas sem areia. A metodologia, as hipóteses do cenário e os incidentes
do ambiente de teste estão em [README.md](README.md).

**A configuração escolhida para a versão 1.6 é o ajuste vertical.** Na sua
validação, o score aumentou 9,4% e o tempo efetivo por achado caiu 8,6%, de
16,59 para 15,17 segundos. Os limites de suavidade foram preservados. Esse é
um resultado local; o ganho no servidor ainda precisa ser medido.

A versão 1.6.0 passou nos 12 testes unitários Java, nos oito testes Python e
nos cenários completos do Minecraft para avisos, highlight, controles,
parada na areia, avanço, durabilidade, preservação do piso/teto e respeito às valas.
Foi instalada no perfil Modrinth 1.21 com verificação SHA-256 e backup da
versão anterior. O registro está em [install-1.6.0.json](install-1.6.0.json).
O coletor foi iniciado para aguardar a versão 1.6 e acompanhar até 30 achados
e cinco minutos ativos, com limite de uma hora de execução.

Foram concluídas **176 buscas de validação em 88 minas pareadas**, além de 30
buscas de triagem. Cada candidata tem uma referência nas mesmas minas:

| Candidata | Pares novos | Score da referência | Score da candidata | Variação observada | Decisão |
| --- | ---: | ---: | ---: | ---: | --- |
| Estreita | 40 | 2,756 | 2,826 | +2,5% | Inconclusiva; descartada |
| Ciclo rápido | 24 | 3,628 | 3,301 | −9,0% | Sem vantagem; descartada |
| Vertical | 24 | 3,616 | 3,956 | +9,4% | Escolhida para 1.6 |

Scores em achados por minuto. Os valores absolutos entre linhas não devem
ser comparados diretamente, pois as minas são diferentes entre etapas.

## Passada estreita: validação concluída

Foram feitas 80 buscas em 40 minas, sementes 82000–82039. Cada mina foi testada
com a referência da versão 1.5.0 e com a candidata, alternando a ordem. O limite
por tentativa foi de 30 segundos.

| Medida | Atual: 42° / 1,8 s | Estreita: 24° / 1,2 s |
| --- | ---: | ---: |
| Buscas | 40 | 40 |
| Achados | 29 | 30 |
| Sem achado em 30 s | 11 | 10 |
| Achados por minuto de busca | 2,756 | 2,826 |
| Tempo total de busca por achado | 21,77 s | 21,23 s |
| Mediana das tentativas com achado | 9,35 s | 8,20 s |
| P90 das tentativas com achado | 23,06 s | 23,50 s |

O aumento observado no score foi de 2,5%. O intervalo bootstrap pareado de 95%
para a diferença de score foi de **−0,460 a +0,535 achados/minuto**: a comparação
é inconclusiva. A candidata foi mais rápida em 23 minas, mais lenta em oito e
empatou em nove; as perdas maiores em algumas posições compensaram muitas
vitórias pequenas. A configuração estreita não foi promovida a padrão.

Os achados não bastam para comparar a média das tentativas bem-sucedidas:
tempos sem achado também precisam entrar. Por isso a decisão usa o score de
todas as tentativas e a comparação pareada, em vez de apenas essa mediana.

![Tempo até o achado e score da passada estreita](validation-chart.png)

Dados: [CSV das 80 buscas](validation.csv),
[resumo e intervalos](validation-summary.json).

## Passada rápida: validação concluída

A segunda candidata mantém a amplitude configurada de 42° e reduz o período
para 1,2 segundo. Foram feitos 24 pares novos, sementes 93000–93023, com
o mesmo limite de 30 segundos e ordem alternada.

| Medida | Atual: 42° / 1,8 s | Rápida: 42° / 1,2 s |
| --- | ---: | ---: |
| Buscas | 24 | 24 |
| Achados | 19 | 19 |
| Sem achado em 30 s | 5 | 5 |
| Achados por minuto de busca | 3,628 | 3,301 |
| Tempo total de busca por achado | 16,54 s | 18,18 s |

O score observado ficou 9,0% abaixo da referência. O intervalo pareado da
diferença de score foi de −1,771 a +0,557 achados/minuto; não há evidência de
melhora. A configuração rápida não foi promovida a padrão.

![Tempo até o achado e score da passada rápida](validation-fast-chart.png)

Dados: [CSV das 48 buscas](validation-fast.csv),
[resumo e intervalos](validation-fast-summary.json).

## Passada vertical: validação concluída

A terceira candidata mantém a passada lateral atual e amplia o movimento
vertical suave de 8° para 16°. O centro da inclinação pode chegar a 65° para
baixo, em vez de 50°, para alcançar sobras baixas próximas ao jogador. O alvo
vertical fica limitado a 75° para evitar atingir bruscamente o limite da
câmera; os limites de velocidade e aceleração continuam iguais.

Foram concluídos 24 pares novos, sementes 104000–104023, com 30 segundos e
ordem alternada. O controle de ataque continua impedindo a quebra do piso e
do teto.

| Medida | Atual: vertical 8° / centro até 50° | Ajuste: vertical 16° / centro até 65° |
| --- | ---: | ---: |
| Buscas | 24 | 24 |
| Achados | 22 | 22 |
| Sem achado em 30 s | 2 | 2 |
| Achados por minuto de busca | 3,616 | 3,956 |
| Tempo total de busca por achado | 16,59 s | 15,17 s |
| Mediana das tentativas com achado | 14,83 s | 12,48 s |
| P90 das tentativas com achado | 23,88 s | 22,07 s |

O intervalo bootstrap pareado de 95% para a diferença de score foi de
**+0,096 a +0,741 achados/minuto**. A candidata teve menor custo em 15 minas,
maior em sete e empatou em duas. A diferença de custo médio por tentativa foi
de −1,306 s, com intervalo de −2,294 a −0,427 s.

As subdivisões por raio, densidade e habilidade também tiveram score observado
favorável ao ajuste vertical. São amostras menores e não representam novas
confirmações independentes. Os detalhes estão no JSON.

![Tempo até o achado e score do ajuste vertical](validation-vertical-chart.png)

Dados: [CSV das 48 buscas](validation-vertical.csv),
[resumo e intervalos](validation-vertical-summary.json).

## Referência real antes da atualização

O coletor do perfil 1.21 registrava 37 achados da versão 1.5 em 60 rodadas,
com 30,24 segundos de tempo ativo por achado. O snapshot está em
[server-baseline-1.5.0.json](server-baseline-1.5.0.json). Ele é uma referência
para acompanhar a próxima versão, não um controle experimental pareado.
Mudanças de região, picareta e intervenção manual podem alterar o resultado.

## Alcance do resultado

O simulador reproduz quebra instantânea, piso de bedrock, teto baixo, frente
irregular, atualização de areia por proximidade e uma remoção ocasional em
área. A distribuição exata da areia e o plugin original não são conhecidos.
Os tempos locais usam um limite de 30 segundos e não devem ser comparados
diretamente com os tempos ilimitados coletados no servidor.

Todos os achados válidos da primeira comparação foram auditados contra os
veios da semente corrente. A auditoria é externa ao controlador e não fornece
posições ocultas ao autominer. O teste usa a seleção normal do Minecraft, sem
quebras por pacotes adicionais.
