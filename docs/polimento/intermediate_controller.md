# RC Transmitter T2 · diagnóstico visual

**Veredito: retextura completa.** Segue os pontos 1 a 5 do [T1](basic_controller.md#comum-aos-três-níveis). É o nível com a melhor proporção entre corpo e controles.

![Prancha](img/intermediate_controller.png)

## Primeira rodada da prévia · 23/12/2026

![Prévia](img/new_intermediate_controller.png)

**Promovido em 23/12/2026:** este desenho agora é o do jogo, sem item de prévia. Fonte: `blockbench/transmitter-t2/intermediate_controller.bbmodel`. A malha é a mesma, só a pintura mudou. Os números são da [segunda rodada](basic_controller.md#segunda-rodada-menos-ruído--23122026), com menos ruído.

| Medida | Original | Prévia | Prévia do T1 |
| --- | ---: | ---: | ---: |
| Contraste médio entre texels vizinhos | 30,6 | 6,9 | 7,0 |
| Texels quentes, todas as faces | 40% | 71% | 76% |
| Texels escuros, todas as faces | 27% | 1% | 1% |
| Cubos | 29 | 29 | 16 |
| Pares de faces coplanares | 0 | 0 | 0 |

A cor do nível é o latão: laterais e antena. A tampa segue a [terceira rodada](basic_controller.md#terceira-rodada-tampa-limpa--23122026), sem rebaixo e sem telinha, com a luz e a sombra da [quarta](basic_controller.md#quarta-rodada-luz-e-sombra--24122026). A luva da antena e os sticks ficaram em cobre. No quadro de itens, o controle aparece inteiro e com a antena para cima.

Visto no jogo, com a mesma luz e câmera: na mão, vestido, abrindo, em uso, em primeira pessoa e em quadro de itens. [Comparação](../../runs/visual-review/jogo/intermediate_controller/comparacao.png), arquivo local.

**Pendente:** teclas apertadas uma a uma, luz apagando ao perder o sinal em voo, shaders, noite e segundo jogador. O ícone está em [ícones](icones.md).

## Evidências e limites

[Primeira pessoa](../../runs/visual-review/jogo/t2-primeira-pessoa.png) · [Vestido](../../runs/visual-review/jogo/t2-vestido.png) · [Em uso](../../runs/visual-review/jogo/t2-em-uso.png) · [Aberto](img/controles-abertos.png). Vinte e nove cubos, 21 com seção de 1 px, dentro do orçamento de 30.

**Preservar:** layout Modo 2, antena telescópica, gatilhos analógicos e todos os pivôs.

1. **Devolver o brilho ao latão · alta.** As laterais são três faixas chapadas, sem reflexo. É o mesmo defeito que apareceu na primeira rodada das horns.
   - [x] Aresta de cima clara e base escura, contínuas. O reflexo curto da primeira rodada saiu por virar ruído.
   - **Aceite.** O latão se distingue de madeira clara a quatro blocos.
2. **Unificar a antena · média.** As seções alternam grafite e andesito. Estendida, vira uma régua listrada de 24 px.
   - [x] Seções no mesmo metal, com uma linha escura de 1 px em cada emenda.
   - **Aceite.** Recolhida e aberta, lê como tubo telescópico, sem costura ao mover.
3. **Separar os grupos de baixo · média.** D-pad, botões de face, Select e Start formam uma fila contínua de 14 cubos claros.
   - [x] Select e Start em latão mais escuro. Ficam direto na tampa, sem rebaixo, como todas as outras teclas.
   - **Aceite.** Em primeira pessoa, contam-se três grupos.
4. **Ícone distinto do T3 · alta.** As duas silhuetas coincidem em 93%.
   - [ ] Uma antena, corpo mais estreito e nenhum volume lateral.
