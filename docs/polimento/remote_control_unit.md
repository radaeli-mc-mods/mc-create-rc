# Remote Control Unit · diagnóstico visual

**Veredito: remodelagem parcial e retextura completa.** A silhueta de duas lajes com cintura de cobre funciona e fica. O acabamento é o que afasta o bloco do Create: contorno preto em toda quina, quatro frentes iguais e um topo onde tudo compete.

![Prancha](img/remote_control_unit.png)

## Evidências e limites

[Bancada](../../runs/visual-review/jogo/bancada.png) · [Perto](../../runs/visual-review/jogo/rcu.png) · [Quatro blocos](../../runs/visual-review/jogo/quatro-blocos.png) · [Contexto com o Create, offline](../../runs/visual-review/contexto-blocos.png) · [Estados](img/estados.png). Os arquivos em `runs/` são locais.

Referências: **Redstone Link** (mesma função, sinal sem fio) e **Content Observer** (mesmo volume, andesito com estado de redstone).

| Medida | RCU | Redstone Link | Content Observer |
| --- | ---: | ---: | ---: |
| Cubos | 6 | 6 | — |
| Texels escuros (luminância < 48) | 28% | 10% | 6% |
| Texels quentes | 29% | 52% | 45% |
| Texels neutros | 72% | 47% | 46% |

O estado `powered` foi visto só na prancha offline. No jogo ele volta a apagado sem um piloto em sessão.

**Preservar:** as duas lajes e a cintura de cobre, o soquete em (8, 14, 8), o giro dos dipolos, a troca de estado só por textura e a seleção igual à malha sem melhorias (0 px³ de diferença).

## Primeira rodada da prévia · 23/12/2026

![Prévia](img/new_remote_control_unit.png)

`/give @s create_rc:new_remote_control_unit`. O original não mudou. A prévia é um RCU completo: vincula, aceita melhorias e abre as telas. Fonte: `blockbench/remote-control-unit/new_remote_control_unit.bbmodel`.

| Medida | Original | Prévia | Redstone Link | Content Observer |
| --- | ---: | ---: | ---: | ---: |
| Texels quentes visíveis | 29% | 46% | 37% | 54% |
| Texels escuros visíveis | 30% | 7% | 11% | 7% |
| Contraste médio entre texels vizinhos | 20,8 | 10,8 | 22,8 | 30,2 |
| Cubos | 6 | 6 | 6 | — |

O critério desta tabela conta só o que se vê, então difere da tabela do diagnóstico.

Na primeira captura, a madeira ficou quase preta na sombra e o aro da cúpula, listrado. A madeira subiu um tom e o aro ficou com um só.

Visto no jogo: ao lado do Redstone Link e do Content Observer, de perto, a quatro blocos, por trás, com as quatro antenas e o GPS, com piloto, com os dipolos recolhendo e com o contorno de seleção. O estado com piloto foi aceso só no cliente, sem uma sessão de voo. [Comparação](../../runs/visual-review/jogo/remote_control_unit/comparacao.png), arquivo local.

**Pendente:** seu olhar, ícone no inventário, tela de melhorias, veículo montado, shaders e noite.

## Estudo · três opções

![Opções](img/rcu-estudo.png)

As três resolvem os pontos 1, 3 e 4 do mesmo jeito: aresta no tom do andesito, fresta de 4 × 2 px, placa única com soquete de latão e dipolo de cobre com ponteira de latão. A altura do topo, o soquete e os dipolos não mudam de lugar, então antenas, GPS e animação continuam servindo. O que muda é onde ficam a madeira e a bobina.

| | A · Painel na laje | B · Gabinete de madeira | C · Colunas |
| --- | --- | --- | --- |
| Ideia | A malha atual, com madeira na laje de cima | Caixa de madeira embaixo, bobina no alto, tampa fina | Duas lajes presas por colunas, miolo de madeira com aros de cobre |
| Cubos | 6 | 6 | 10 |
| Texels quentes visíveis (meta 40% a 55%) | 38% | 46% | 31% |
| Texels escuros visíveis (meta até 12%) | 7% | 7% | 6% |
| Seleção | Igual | Três alturas novas | Forma nova com vãos |
| A favor | Menor mudança para quem já conhece o bloco | A bobina encosta na antena e a madeira aparece de longe | Mais profundidade |
| Contra | A madeira some a quatro blocos | A silhueta muda um pouco | O cobre quase some, e ele é a assinatura de rádio |

**Escolhida em 23/12/2026: B**, que era a recomendação. É a única dentro das duas metas, e a bobina junto da antena explica a função. O contexto com Redstone Link e Content Observer está em [prancha local](../../runs/visual-review/rcu-estudo-contexto.png). Medidas e imagens deste estudo são offline. A primeira versão da tabela somava faces que nunca aparecem, como o cobre entre a bobina e a tampa. Os números acima contam só o que se vê. As opções saem de [`rcu_study.py`](../../blockbench/tools/rcu_study.py).

## 1 · Trocar o contorno preto pela aresta do material · alta

**Evidência.** As quatro quinas das duas lajes são blocos pretos de 2 px. Na face lateral da laje de cima, 62% dos texels são escuros. Na bancada, as oito quinas pretas chamam mais atenção que o cobre. O Content Observer ao lado usa o próprio andesito escuro na aresta.

- [x] Pintar as quinas com andesito escuro (`#505351`, `#60635F`) e um rebite por quina. Reservar `#2B2B2E` para o fundo da fresta de status e para o contato da cintura.
- **Aceite.** A quatro blocos, a cintura de cobre é o primeiro contraste lido. Texels escuros em 12% ou menos.

## 2 · Dar um miolo quente · alta

**Evidência.** Não há madeira em nenhum bloco do mod. O Redstone Link, o Linked Controller, o Laser Sensor e o Altitude Sensor têm. É a diferença mais visível no contexto.

- [x] Moldura de andesito de 2 px em volta de um painel de madeira, com a fresta de status no centro. Na opção B, na caixa de baixo.
- **Aceite.** Ao lado do Redstone Link, os dois parecem do mesmo conjunto. Texels quentes entre 40% e 55%.

## 3 · Reduzir as frestas de redstone · média

**Evidência.** A fresta tem 8 × 2 px nas quatro faces sobre um fundo preto que a faz parecer maior. Apagada, ela já compete com a cintura de cobre.

- [x] Testar 4 × 2 px, centralizada, nas quatro faces. Manter as quatro, porque o bloco não tem frente.
- **Aceite.** Apagada, a fresta não disputa com o cobre. Acesa, o estado se lê a quatro blocos por qualquer lado.

## 4 · Limpar o topo e os dipolos · alta

**Evidência.** O topo soma quatro anéis concêntricos, duas barras de cobre, duas marcas creme e o domo. Os dipolos alternam creme, cobre e latão em 4 px de altura e parecem velas.

- [x] Topo com uma placa única e um soquete de latão em volta do domo, que anuncia o lugar da antena.
- [x] Dipolos em cobre contínuo com um reflexo vertical e ponteira de latão de 1 px. Retirar o anel creme.
- **Aceite.** Quem nunca viu o bloco reconhece antenas e um encaixe central. O recolhimento dos dipolos continua sem fresta.

## 5 · Seleção com melhorias · média, depois da malha

**Evidência.** A forma é fixa. Com antena instalada, os dipolos recolhidos continuam selecionáveis (32 px³ de vazio) e a antena fica fora da seleção: 40 px³ no T1 e 174 px³ no prato, medida que ignora a inclinação do prato.

- [x] Seleção igual à malha nova sem melhorias.
- [x] Fase 2: seleção derivada de `ANTENNA` e `GPS`, em `rcu/RcuOutline`. A colisão é o corpo, mais os dipolos enquanto estão de pé.
- **Aceite.** A mira pega a antena e atravessa o lugar vazio dos dipolos.

Com antena, os dipolos saem do contorno e da colisão. Isso vale também para o RCU original, por ser comportamento e não visual. Antena e anel do GPS entram só no contorno da prévia.

**Limites.** O prato, o aro, o cristal e as marcas ficam fora do contorno, porque se movem. O jogo só testa a mira no bloco que ela atravessa: a parte da antena acima do bloco aparece contornada, mas mirar só nela, de lado, não seleciona o RCU.
