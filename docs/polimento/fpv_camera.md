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

## 1 · Fazer a lente mandar · alta

**Evidência.** O vidro tem 4 × 4 px dentro de um bloco de cobre de 10 × 10 px. A quatro blocos lê-se uma caixa de cobre com um furo. No Laser Sensor, a lente ocupa quase toda a frente.

- [ ] Trocar o colar maciço por um aro de cobre de 1 px e levar o vidro a 6 × 6 px, recuado 1 px, com um reflexo azul curto no alto à esquerda.
- **Aceite.** A quatro blocos, a primeira leitura é “lente”, e a direção da câmera é clara nas seis orientações.

## 2 · Mostrar que está transmitindo · alta

**Evidência.** Entre parada e transmitindo mudam **2 texels de 1.996**, na frente da alça. De perto e de frente aparece um ponto vermelho. De costas, de lado e de baixo, nada muda.

- [ ] Mover a luz de estado para a frente, junto à lente, com 2 × 1 px, e repetir na traseira. Usar a rampa de redstone.
- **Aceite.** O estado se lê a quatro blocos, de frente e de costas.

## 3 · Cortar molduras repetidas · alta

**Evidência.** Corpo, lateral, topo, fundo e traseira repetem moldura dentro de moldura. A janela lateral empilha cobre, creme, preto, latão e vermelho em 4 × 6 px, e nada disso tem função.

- [ ] Corpo em madeira escura com moldura simples de andesito, como o Laser Sensor. Retirar a janela lateral.
- [ ] Traseira lisa com quatro rebites. As quinas pretas saem, como no [RCU](remote_control_unit.md).
- **Aceite.** Contraste médio em 16 ou menos, com lente, corpo e placa como únicas leituras.

## 4 · Alça e antena lateral · média

**Evidência.** A alça de 8 × 5 px esconde a própria luz. A antena repete o desenho de vela dos dipolos do RCU e fica solta na lateral.

- [ ] Alça como viseira de 1 px sobre a lente ou retirada. Antena igual ao novo dipolo do RCU, encostada na placa traseira.
- **Aceite.** Cada volume que sobra tem uma função que se explica numa frase.

Depois da malha, atualizar `NORTH_BOXES` e repetir a mira nas seis direções.
