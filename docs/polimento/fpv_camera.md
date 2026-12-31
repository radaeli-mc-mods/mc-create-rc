# FPV Camera · diagnóstico visual

**Veredito: remodelagem.** Os volumes estão certos para uma câmera, mas a peça principal, a lente, é a menor das leituras. O estado “transmitindo” praticamente não existe.

![Prancha](img/fpv_camera.png)

## Evidências e limites

[Perto](../../runs/visual-review/jogo/camera.png) · [Quatro blocos](../../runs/visual-review/jogo/camera-quatro-blocos.png) · [Costas](../../runs/visual-review/jogo/camera-costas.png) · [Estados](img/estados.png). Vista em norte, leste e cima. Faltam as outras três direções.

Referências: **Laser Sensor** (lente escura grande, corpo de madeira) e **Mechanical Pump** (boca quadrada com moldura larga).

| Medida | Câmera | Laser Sensor | Mechanical Pump |
| --- | ---: | ---: | ---: |
| Texels escuros | 20% | 15% | 26% |
| Texels quentes | 23% | 50% | 26% |
| Contraste médio entre texels vizinhos | 22,4 | 14,2 | 15,3 |

**Preservar:** nada em Z < 0, a placa traseira plana em Z = 16 (caixa de valor do FOV), as seis direções e a seleção igual à malha.

## Estudo · três opções

![Opções](img/camera-estudo.png)

As três usam madeira com moldura de andesito, o dipolo novo do RCU e a mesma luz: 4 × 1 px em cima da lente e uma fresta de 4 × 2 px na placa traseira, igual à do gabinete do RCU. Nenhuma passa de Z = 0, e o centro da placa fica livre para a caixa do FOV.

| | Atual | A · Caixa com lente | B · Lente grande | C · Garfo de drone |
| --- | ---: | ---: | ---: | ---: |
| Vidro | 4 × 4 px | 6 × 6 px | 8 × 8 px | 6 × 6 px |
| Cubos | 6 | 10 | 10 | 13 |
| Texels quentes | 26% | 39% | 45% | 23% |
| Texels que acendem, frente e costas | 2 e 0 | 4 e 8 | 4 e 8 | 4 e 8 |
| A favor | | A mais simples | Lê como câmera de longe | É a cara de uma câmera de drone |
| Contra | | Perto demais do Laser Sensor | O aro toma boa parte da frente | Pouco tom quente, a de contorno mais complexo |

**Escolhida em 23/12/2026: C.** A recomendação era a B: é a única em que a lente é a primeira leitura também na miniatura, que é o ponto 1 deste relatório. O contraste médio ficou entre 6,6 e 8,8, abaixo dos 14 a 15 das referências: a prévia precisa devolver um pouco de brilho ao cobre e desenho à placa. Medidas offline, com só os texels visíveis na linha dos quentes. Script: `fpv_study.py`, no histórico do Git (`53c61ee`).

## Primeira rodada da prévia · 23/12/2026

![Prévia](img/new_fpv_camera.png)

**Promovida em 23/12/2026:** é a câmera do jogo. Fonte: `blockbench/fpv-camera/fpv_camera.bbmodel`.

- **Desenho.** Cabeça de madeira presa por dois braços de andesito com pino de latão, bobina de cobre atrás, aro de cobre com vidro de 6 × 6 px e o dipolo encostado na placa. A placa ganhou um painel rebaixado e a madeira, uma emenda.
- **Medidas.** 13 cubos, contraste médio 10,8, 26% de tons quentes e 5% de escuros, densidade 1:1, nenhuma face coplanar.
- **Estado.** 4 × 1 px em cima da cabeça e 4 × 2 px na placa. Lido a quatro blocos, de frente e de costas.
- **Contorno.** Igual à malha, em `CameraOutline`. A colisão da prévia são só duas caixas, a placa e o corpo.

Visto no jogo, ao lado da atual, do Laser Sensor e da Mechanical Pump: de perto, a quatro blocos, de lado e de costas, as seis direções, o contorno e a caixa do FOV. O estado aceso foi colocado direto no bloco. Um GameTest cobre a luz acompanhando uma sessão real. [Comparação](../../runs/visual-review/jogo/fpv_camera/comparacao.png), arquivo local.

**Pendente:** seu olhar, ícone, veículo montado, shaders e noite. O tom quente ficou abaixo do Laser Sensor (50%), que era o ponto contra desta opção.

## 1 · Fazer a lente mandar · alta

**Evidência.** O vidro tem 4 × 4 px dentro de um bloco de cobre de 10 × 10 px. A quatro blocos lê-se uma caixa de cobre com um furo. No Laser Sensor, a lente ocupa quase toda a frente.

- [x] Trocar o colar maciço por um aro de cobre de 1 px e levar o vidro a 6 × 6 px, recuado 1 px, com um reflexo azul curto no alto à esquerda.
- **Aceite.** A quatro blocos, a primeira leitura é “lente”, e a direção da câmera é clara nas seis orientações.

## 2 · Mostrar que está transmitindo · alta

**Evidência.** Entre parada e transmitindo mudam **2 texels de 1.996**, na frente da alça. De perto e de frente aparece um ponto vermelho. De costas, de lado e de baixo, nada muda.

- [x] Mover a luz de estado para a frente, junto à lente, com 2 × 1 px, e repetir na traseira. Usar a rampa de redstone.
- **Aceite.** O estado se lê a quatro blocos, de frente e de costas.

## 3 · Cortar molduras repetidas · alta

**Evidência.** Corpo, lateral, topo, fundo e traseira repetem moldura dentro de moldura. A janela lateral empilha cobre, creme, preto, latão e vermelho em 4 × 6 px, e nada disso tem função.

- [x] Corpo em madeira escura com moldura simples de andesito, como o Laser Sensor. Retirar a janela lateral.
- [x] Traseira lisa com quatro rebites. As quinas pretas saem, como no [RCU](remote_control_unit.md).
- **Aceite.** Contraste médio em 16 ou menos, com lente, corpo e placa como únicas leituras.

## 4 · Alça e antena lateral · média

**Evidência.** A alça de 8 × 5 px esconde a própria luz. A antena repete o desenho de vela dos dipolos do RCU e fica solta na lateral.

- [x] Alça como viseira de 1 px sobre a lente ou retirada. Antena igual ao novo dipolo do RCU, encostada na placa traseira.
- **Aceite.** Cada volume que sobra tem uma função que se explica numa frase.

`NORTH_BOXES` virou `CameraOutline`. O contorno foi visto só com a câmera para o norte; as outras direções usam a mesma rotação de antes.

## Cabeça que gira · 30/12/2026

O desenho não mudou. O `.bbmodel` foi separado em dois grupos: `body` (placa, garfo, bobina e dipolo) vira o modelo do bloco e `head` (corpo, aros, vidro e luz) é desenhado por `FpvCameraRenderer`, girado em torno dos pinos de latão, no centro do bloco. O item usa `fpv_camera_full.json`.

- **Folga.** Em toda a volta de −90° a 90° a cabeça fica atrás do plano da placa; `AssetsTest` cobra.
- **Contorno.** Cubo a cubo quando a cabeça está reta; uma caixa só em volta dela quando está inclinada.
- **Visto no jogo.** Em pé no chão a 0°, 45° e 90°, no teto a 90° e na parede a 45° e −90°, de frente e de costas, com as caixas de valor. Falta com shaders.
- **Bobina.** Tem 4 px de altura, e não mais 6. Com 6, em ±90° a face de trás da cabeça caía no mesmo plano dela e as duas piscavam. Com 4, ela fica 1 px para dentro. `AssetsTest` cobra que nenhuma face da cabeça divida plano com a base, de 5 em 5 graus. A ponta da bobina ganhou uma face: com a cabeça entre 15° e 45°, dava para ver dentro dela por uma fresta.

## Sem a antena · 31/12/2026

O dipolo ficava na base e não girava com a cabeça, o que ficou estranho desde que o ângulo existe. Saiu do modelo, do contorno (`CameraOutline`) e da textura. A câmera tem agora 11 cubos.
