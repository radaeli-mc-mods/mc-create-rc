# RC Transmitter T1 · diagnóstico visual

**Veredito: retextura completa e ajuste de malha.** O layout é bom e fica. Este relatório também cobre o que os três níveis têm em comum. O [T2](intermediate_controller.md) e o [T3](advanced_controller.md) tratam só do que é deles.

![Prancha](img/basic_controller.png)

## Primeira rodada da prévia · 23/12/2026

![Prévia](img/new_basic_controller.png)

**Promovido em 23/12/2026:** este desenho agora é o do jogo, sem item de prévia. Fonte: `blockbench/transmitter-t1/basic_controller.bbmodel`. Na tabela, "Original" é o modelo substituído.

| Medida | Original | Prévia | Linked Controller |
| --- | ---: | ---: | ---: |
| Contraste médio entre texels vizinhos | 31,9 | 15,3 | 18,9 |
| Texels quentes visíveis | 44% | 68% | 71% |
| Texels escuros visíveis | 31% | 9% | 28% |
| Cubos | 16 | 16 | 10 |
| Pares de faces coplanares | 2 | 0 | 1 |

Os percentuais contam só o que se vê, com o mesmo critério nas três colunas: vermelho ao menos 20 acima do azul para quente, luminância abaixo de 48 para escuro. Por isso diferem da tabela do diagnóstico.

Visto no jogo, com a mesma luz e câmera: na mão, vestido, abrindo, em uso, em primeira pessoa e em quadro de itens. [Comparação](../../runs/visual-review/jogo/basic_controller/comparacao.png), arquivo local.

**Pendente:** teclas apertadas uma a uma, luz apagando ao perder o sinal em voo, shaders, noite e segundo jogador. O ícone está em [ícones](icones.md).

## Segunda rodada, menos ruído · 23/12/2026

Você achou a prévia do T3 ruidosa. A causa valia para os três níveis, então a pintura comum mudou nos três. Fonte: `blockbench/tools/controller_paint.py`.

- **Um tom por peça pequena.** Tecla, chave, stick, luva e gatilho têm 1 a 3 px por lado. O degradê pintado neles virava pontos soltos, e o jogo já sombreia cada face.
- **Um rebaixo por lado.** Stick e teclas dividem a mesma base escura, sem miolo mais escuro.
- **Duas famílias de tecla.** Osso para D-pad e botões de face, latão para todo o resto.

| Contraste médio | Original | Primeira rodada | Segunda rodada |
| --- | ---: | ---: | ---: |
| T1 | 31,9 | 15,3 | 9,7 |
| T2 | 30,6 | 15,0 | 9,5 |
| T3 | 36,7 | 23,9 | 7,0 |

Cores por controle na segunda rodada: 16, 17 e 20. Visto no jogo de novo, nas mesmas cenas.

## Terceira rodada, tampa limpa · 23/12/2026

Três pedidos seus, os dois primeiros nos três níveis:

- **Sem rebaixo.** Saiu a base escura atrás dos direcionais, dos botões de face e dos sticks. A tampa é andesito liso.
- **Sem telinha.** Saíram a tela, a moldura e as barras de sinal. Ficaram 2 px de luz, e a intensidade do sinal continua no HUD do FPV.
- **Antenas do T3 em zinco.** As hastes voltaram ao cinza. As luvas seguem em ender e as pontas em cobre. Depois o T3 virou uma [maleta](advanced_controller.md), sem luvas e com as pontas em ender.

Antes a luz acendia sempre que o controle era erguido. Sem as barras, ela passou a indicar conexão: acende com o controle em uso, vinculado a um RCU e, para quem está em FPV, com sinal (`TransmitterInputs.lit`).

| Contraste médio | Segunda rodada | Terceira rodada |
| --- | ---: | ---: |
| T1 | 9,7 | 7,0 |
| T2 | 9,5 | 6,9 |
| T3 | 7,0 | 5,6 |

## Quarta rodada, luz e sombra · 24/12/2026

Na terceira rodada o corpo do T1 e do T2 ficou num cinza só. Os dois ganharam a luz da maleta do T3, sem ruído e sem fundo escuro atrás dos botões.

- **Tampa.** Aro claro atrás e à esquerda, escuro na frente e à direita. A luz cai em três faixas largas, e a placa do meio fica um degrau acima. Cada controle faz uma sombra de contato de um tom.
- **Laterais.** Madeira em três faixas entre colunas de andesito. As bochechas têm a quina de cima clara e o pé escuro.
- **Controles.** Chaves, teclas e sticks usam a mesma pintura da maleta.

| Contraste médio | Terceira rodada | Quarta rodada | Maleta T3 |
| --- | ---: | ---: | ---: |
| T1 | 7,0 | 11,3 | 9,2 |
| T2 | 6,9 | 11,0 | 9,2 |

### Mastro do T1 para trás

O mastro abria para cima e, com o controle em uso, se inclinava para o rosto. Agora ele gira deitado, no plano da tampa, e aponta para longe do jogador, como a antena do T2.

- **Abrir.** A mão pega o mastro pelo meio e o gira ganhando velocidade. Ele passa um pouco do ponto, trava com um clique e empurra o controle de leve.
- **Fechar.** O caminho inverso. Ao encostar no corpo, ele volta um nada antes de parar.
- **Primeira pessoa.** O braço se inclina para a mão não soltar o mastro no meio do giro (`TransmitterRig.lean`).
- **Duração.** A mesma, 30 ticks para cada lado.

## Evidências e limites

[Primeira pessoa](../../runs/visual-review/jogo/t1-primeira-pessoa.png) · [Vestido](../../runs/visual-review/jogo/t1-vestido.png) · [Em uso](../../runs/visual-review/jogo/t1-em-uso.png) · [Barra rápida](../../runs/visual-review/jogo/barra.png) · [Ao lado do Linked Controller, offline](../../runs/visual-review/contexto-controles.png) · [Ícones](img/icones.png)

| Medida | T1 | T2 | T3 | Linked Controller |
| --- | ---: | ---: | ---: | ---: |
| Cubos | 16 | 29 | 53 | 10 |
| Contraste médio entre texels vizinhos | 31,9 | 30,6 | 36,7 | 18,9 |
| Texels quentes | 38% | 40% | 33% | 78% |
| Texels escuros | 28% | 27% | 27% | 26% |

O tom escuro está no nível do Linked Controller. A diferença está no contraste, quase o dobro, e na falta de tons quentes.

**Preservar:** posições de todas as teclas, pivôs, nomes das partes, 22,5° das chaves, cabeças de cobre com ponto creme e a pose das mãos. Em primeira pessoa, os sticks e a tela são o que melhor se lê.

## Comum aos três níveis

### 1 · Acalmar a tampa · alta

**Evidência.** Em primeira pessoa, a tampa é um mosaico de cinzas soltos, com pixels isolados em quatro tons. As teclas creme de 1 px caem sobre esse fundo e perdem o contorno.

- [x] Tampa em um tom de andesito, com um rebaixo escuro único por grupo de teclas.
- **Aceite.** Contraste médio em 20 ou menos. Em primeira pessoa, cada grupo de teclas é uma forma só.

### 2 · Aquecer a empunhadura · alta

**Evidência.** O Linked Controller é madeira com pontas de andesito. O nosso é grafite com andesito. Vestido, ele lê como eletrônico moderno.

- [x] Corpo de madeira escura com moldura de andesito. Grafite só no fundo e nas ranhuras.
- **Aceite.** Texels quentes em 55% ou mais. Ao lado do Linked Controller, parece a evolução dele.

### 3 · Levar a cor de nível para onde se vê · alta

**Evidência.** A cor de nível está nas laterais. Em primeira pessoa, as mãos cobrem as laterais por inteiro.

- [x] Repetir a marca na moldura da tela e na luva da antena, que ficam visíveis. Laterais com uma cor contínua, sem listras alternadas.
- **Aceite.** O nível se reconhece em primeira pessoa e vestido.

### 4 · Refazer os ícones · alta

**Evidência.** Entre 64% e 73% dos pixels dos ícones são escuros. Na barra rápida, somem no fundo do slot. O estado vinculado muda 3 pixels no T1.

- [ ] Contorno no tom do material, tampa clara e estado com pelo menos 8 pixels.
- **Aceite.** Os três níveis e os dois estados se distinguem a 16 px, também em tons de cinza.

### 5 · Alça de couro · média

**Evidência.** A alça é cinza-escura e se confunde com o corpo e com roupas escuras.

- [x] Couro na rampa de madeira escura. Orelhas de aço mantidas.
- [ ] Usar a mesma textura na [tira dos óculos](fpv_goggles.md), na fase 3.

## Só do T1

### 6 · Corrigir o mastro · alta

**Evidência.** O [projeto](../DESIGN-CONTROLE.md) pede mastro de cobre. O modelo tem mastro de grafite, e em primeira pessoa ele é uma barra preta. A dobradiça e o mastro também têm duas faces coplanares de 1 px², norte e sul. Não vi cintilação nas capturas paradas.

- [x] Mastro de cobre com um reflexo contínuo, encaixado dentro da dobradiça sem dividir o plano.
- **Aceite.** Nenhuma face coplanar entre 0° e 90° de abertura.
- **Resultado.** A dobradiça passou a 2 px de profundidade e o mastro gira no meio dela, em Z 2,5 a 3,5. O giro era em torno de Z. Desde a [quarta rodada](#mastro-do-t1-para-trás) é em torno de Y, e os planos continuam sem coincidir em ângulo nenhum.

### 7 · Dar presença ao D-pad · média

**Evidência.** Quatro cubos creme de 1 px se tocam pelas quinas e parecem um dado quebrado.

- [x] Base escura de 3 × 3 px pintada sob o conjunto. Manter as quatro peças móveis.

### 8 · Quadro de itens · média, achado na primeira rodada

**Evidência.** No quadro de itens, o corpo afunda na parede e só aparecem as teclas e o stick. Ele também está de cabeça para baixo, com a antena para baixo. A posição `fixed` é a mesma nos três níveis.

- [x] Prévia do T1 com deslocamento de -5 em vez de -2 e meia-volta.
- [ ] Repetir no T2 e no T3, na fase 4.
- **Aceite.** O controle inteiro aparece apoiado no quadro, com a antena para cima.
