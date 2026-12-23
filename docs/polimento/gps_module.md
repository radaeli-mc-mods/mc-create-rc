# GPS Module · diagnóstico visual

**Veredito: refazer a peça montada e manter o ícone.** O ícone é o melhor do mod. A peça sobre o RCU é pequena, fora da grade e tem faces sobrepostas.

![Prancha](img/rcu_gps.png)

## Evidências e limites

[No jogo](../../runs/visual-review/jogo/gps.png) · [Ícones](img/icones.png). Seis cubos, contando a agulha. Na captura, com uma antena T2 instalada, o mastro encobre parte do módulo. Referência: **Gimbal Sensor** do Simulated, que tem mostrador e ponteiro no topo.

**Preservar:** a leitura de bússola, a agulha que aponta para o norte do mundo e o ícone.

## Estudo de posição · 23/12/2026

![Posições](img/gps-estudo.png)

O RCU não tem frente, então o módulo fica sempre no mesmo lado do bloco. Hoje ele está fora da grade, espremido entre o encaixe, o dipolo leste e a moldura, e o ponteiro é fino demais.

| | Atual | A · Canto alinhado | B · Junto da antena | C · Anel de rumo |
| --- | --- | --- | --- | --- |
| Lugar | Canto, em frações de pixel | Mesmo canto, 4 × 4 px na grade | Encostado no encaixe, no eixo do bloco | Em volta do encaixe, 8 × 8 px |
| Ponta norte visível, área média | 0,4 px | 1,7 px | 1,5 px | 1,2 px |
| Vistas em que a ponta norte some | 5% | 7% | 19% | 27% |
| A favor | — | Menor mudança e leitura direta | Alinhado com a antena | Centrado, igual por todos os lados, e lembra a rosa da HUD |
| Contra | Parece solto | Continua pesando para um canto | Some atrás da antena por um lado | Quando o norte fica atrás da antena, só se vê a marca sul |

Medida offline, em 8 direções e 8 rumos, sem antena e com T2, T3 e T4, à altura de um jogador a cerca de dois blocos.

**Escolhida: C**, com uma marca escura no sul. As duas pontas somem juntas em 3% das vistas (8 de 256). O anel cabe exatamente entre os dipolos e passa por baixo de todas as antenas. Muda `RcuAntennaRenderer.DIAL` para o centro do bloco. Face lateral foi descartada: a agulha precisa ficar deitada para apontar o norte.

- [x] Posição escolhida em 23/12/2026: **C, anel de rumo**, com marca vermelha no norte e escura no sul.
- [x] Prévia no jogo, primeira rodada. Aguarda avaliação.

## Primeira rodada da prévia · 23/12/2026

![Prévia](img/new_rcu_gps.png)

Só aparece no RCU de prévia, com o módulo GPS normal instalado. O RCU original e o ícone não mudaram. Fonte: `blockbench/remote-control-unit/new_rcu_gps.bbmodel`.

- **Anel.** Três cubos de 1 px de altura e cantos cortados, como o prato da T3. Aro de latão, mostrador creme e um tom mais escuro nos quatro quartos. Faz parte do modelo do bloco.
- **Marcas.** Vermelha no norte e escura no sul, 2 × 1 px, em cima do aro. Giram juntas em torno do centro do bloco.
- **Movimento.** `rcu/CompassMotion`: ao instalar, as marcas partem longe do norte, passam um pouco dele e assentam. Com o veículo girando, seguem com um leve atraso. O resultado não depende da taxa de quadros.
- **Medidas.** Cinco cubos, contra seis. Densidade 1:1, nenhuma peça abaixo de 1 px e nenhuma face coplanar.

Visto no jogo: sozinho e com antena, ao lado do atual, do norte, do sul, do leste e de cima, instalação, com piloto, em um veículo girado e inclinado, a quatro blocos e na tela de melhorias. [Capturas](../../runs/visual-review/jogo/rcu_gps/comparacao.png), arquivo local.

**Pendente:** seu olhar no movimento, shaders e noite. A seleção do bloco ainda não acompanha as melhorias.

Os pontos 1 a 3 abaixo são do diagnóstico do módulo no canto. As regras de densidade e de faces valem para o anel. As medidas da caixa e da agulha foram substituídas pela opção C.

## 1 · Corrigir a escala de texel e as frações · alta

**Evidência.** 100% da área está fora de 1 texel por unidade. Cinco dos seis cubos têm um lado menor que 1 px. O teste de densidade não cobre esta peça.

- [x] Caixa única de 1 px de altura em coordenadas inteiras, com aro e mostrador pintados.
- **Aceite.** Densidade 1:1 e nenhuma medida abaixo de 1 px na caixa.

## 2 · Eliminar as faces sobrepostas da agulha · alta

**Evidência.** O pivô e as duas metades da agulha têm seis sobreposições coplanares, nas laterais e embaixo. A agulha gira, então a cintilação é um risco em qualquer ângulo. Não foi observada na captura parada.

- [x] Substituída por duas marcas separadas, sem faces em comum.
- **Aceite.** Nenhuma face coplanar. O norte se lê a dois blocos.

## 3 · Encaixar no corpo · média

**Evidência.** A caixa vai de 10,5 a 14,5 e avança sobre a moldura pintada do topo, que começa em 13. O colar da antena termina em 10.

- [x] Resolvido pelo anel. Antes: comparar 3 × 3 px em 10 a 13, dentro da moldura, com 4 × 4 px em 10 a 14, mais legível e 1 px sobre ela. Atualizar `RcuAntennaRenderer.DIAL` junto.
- **Aceite.** O módulo parece encaixado no topo e não atravessa o dipolo leste nem a antena.
