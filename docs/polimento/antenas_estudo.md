# Antenas · estudo de opções · 23/12/2026

![Estudo](img/antenas-estudo.png)

Render offline sobre a prévia do RCU, com o LED aceso. Nada mudou no jogo. As famílias podem ser misturadas por nível.

| Nível | A · Fina, mastro de 1 px | B · Robusta, mastro de 2 px |
| --- | --- | --- |
| T1 cobre | Vara única com ponteira | Vara com três voltas de bobina, como a do RCU |
| T2 latão | Yagi de três traves, 8, 6 e 4 px | Yagi de três traves, 10, 8 e 6 px |
| T3 prato | Prato quadrado, aro de latão | Prato de cantos cortados, aro de latão mais fundo |
| T4 éter | Cristal com anel deitado sobre duas garras | Cristal dentro de um aro em pé, que gira no mastro |

## Medidas

| | Atual | A | B |
| --- | ---: | ---: | ---: |
| Cubos, T1 a T4 | 6, 10, 17, 25 | 6, 10, 12, 13 | 8, 10, 12, 10 |
| Peças com lado menor que 1 px | 2, 5, 7, 21 | 0 | 0 |
| Área fora de 1:1 | 13% a 34% | 0% | 0% |
| Faces coplanares | 0 | 0 | 0 |
| T1 e T2, silhueta em comum | 74% | 59% | 59% |
| Maior silhueta em comum entre os outros pares | 43% | 59% | 59% |
| Quartzo rosa na T3 (meta até 5%) | 43% | 0,8% | 1,1% |
| Materiais comuns na T4 (meta 70%) | 1% | 68% | 68% |

T1 e T2 eram o par confuso e ficaram mais distintos. Os outros pares se parecem mais do que antes, porque as peças ficaram maiores. Nenhum par passa de 59%. A T4 fica 2 pontos abaixo da meta nas duas famílias: na prévia, reduzir o cristal ou ajustar a meta. A silhueta foi medida em quatro ângulos, à altura de um jogador.

## Igual nas duas famílias

- Colar de ferro igual nos quatro níveis. Os pinos do nível são pintados no topo do colar.
- LED de 2 × 1 px em dois lados opostos do colar, saliente 1 px, para aparecer também de lado.
- Quartzo rosa só na ponta do alimentador da T3. Éter só no cristal da T4.
- Livres para o GPS: nada abaixo de 14 px de altura.

## Recomendação: B

- O mastro de 2 px fica na grade. O de 1 px só se centra em meia unidade, que o [guia](../GUIA-VISUAL.md) reserva para peça móvel. A família A pede uma exceção.
- Tem a espessura dos dipolos do RCU, então a antena parece crescer da mesma peça.
- Na T4, o aro em pé alarga e estreita ao girar. O anel deitado quase não muda de contorno. É dedução da forma: o movimento ainda não foi visto no jogo.

**A favor da A:** a T1 e a T2 finas são mais delicadas e mais próximas das atuais.

## Mudança de código na prévia

- `RcuAntennaRenderer`: modelos `new_rcu_antenna_t1` a `t4` só no RCU de prévia. A T4 passa de três anéis com altura e balanço próprios para um aro em volta do mastro.
- A tela de melhorias mostra as mesmas antenas. Item, ícone e item incompleto continuam na fase 5.

- [x] Escolhida em 23/12/2026: **B**, com três mudanças pedidas na escolha.
  - Sem quartzo rosa na T3.
  - Cristal da T4 e pérola da ponta da T3 na paleta do ender pearl.
  - Prato da T3 segue o jogador.

As imagens e medidas acima são do estudo. O que foi para o jogo está abaixo.

## Primeira rodada da prévia · 23/12/2026

![Prévia](img/new_rcu_antennas.png)

Só aparece no RCU de prévia: `/give @s create_rc:new_remote_control_unit` e instale as antenas normais. O RCU original não mudou. Fontes: `blockbench/remote-control-unit/new_rcu_antenna_t1.bbmodel` a `t4`.

| | T1 | T2 | T3 | T4 |
| --- | ---: | ---: | ---: | ---: |
| Cubos | 8 | 10 | 14 | 10 |
| Texels de ender | 0% | 0% | 4% | 32% |

A T3 passa o orçamento de 12 cubos porque se move em três estágios: base parada, garfo que gira e prato que inclina.

### Movimento

Regras em `rcu/AntennaMotion` (puro, com testes); desenho em `RcuAntennaRenderer`.

- **T3, mira.** Aponta para os olhos do jogador mais próximo que não esteja em espectador. Procura a direção uma vez por segundo e só com o prato parado. Cada RCU procura em um tick diferente. Inclina no máximo 8° para cima ou para baixo.
- **T3, varredura.** Parte e chega sem tranco, passa até 3° do ponto e assenta. Leva de 10 a 36 ticks conforme o ângulo, então uma volta grande pula uma busca. Correções menores que 1° são ignoradas.
- **T3 em veículo.** A direção é calculada nos eixos do veículo, com posição e rotação.
- **T4, aro.** Ganha velocidade ao encaixar, 2° por tick em repouso e 5,5° com piloto, com transição suave.
- **T4, cristal.** Cresce depois do encaixe, flutua 0,45 px e gira ao contrário do aro, com um brilho leve que acompanha a subida.
- **Custo.** A T4 desenha 4 modelos por quadro. A atual desenha 5.

### Correção na segunda rodada

O LED aparecia aceso sem piloto e o brilho do cristal não variava: o jogo só tinge faces com `tintindex`, e elas não tinham. As prévias foram corrigidas e o teste de modelos agora cobra isso. As antenas originais têm o mesmo defeito no LED e ficam como estão até a promoção.

### Visto no jogo

As quatro lado a lado com as atuais, a quatro blocos, mira de três posições, varredura de meia volta, mira em um veículo girado e inclinado de dois lados, instalação da T4, giro em repouso e com piloto, e a tela de melhorias. [Capturas](../../runs/visual-review/jogo/rcu_antennas/comparacao.png), arquivo local. O estado com piloto foi aceso só no cliente.

**Pendente:** seu olhar no movimento, dois jogadores, visão FPV remota, shaders e noite. Ícones, item incompleto e seleção vêm depois.
