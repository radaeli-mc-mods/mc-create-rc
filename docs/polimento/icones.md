# Ícones · fase 5

![Folha de ícones](img/icones-novos.png)

Da esquerda para a direita: T1, T2, T3 e óculos, cada um sem e com vínculo; antenas de cobre, latão incompleta, latão, prato e Ender; GPS; slot do Curios. Linhas: slot claro, slot escuro, os dois em cinza, e o tamanho real em escalas de interface 1 a 3. Para comparar, os [ícones de antes](img/icones.png).

**Promovidos em 23/12/2026.** Fonte: `blockbench/tools/icons.py`, com um mapa de pixels por ícone. `--export` grava as texturas, os modelos de item e o ícone do slot do Curios.

## O que mudou

- **Mesmas peças do modelo.** O T1 e o T2 são vistos de cima, o T3 como a maleta fechada e as antenas de frente, com as cores e as posições dos modelos.
- **Vínculo pela silhueta.** O controle vinculado estende as antenas, além de acender a luz.
- **Contorno do próprio material.** Ferro escuro nos controles, marrom de cobre e latão nas outras peças.
- **Item incompleto próprio.** A antena de latão incompleta usava o desenho da pronta. Agora tem só a barra de baixo e a ponta de cobre.
- **GPS mantido.** O ícone atual já era o melhor do mod.

| Pixels que mudam com o vínculo | Meta | Novo |
| --- | ---: | ---: |
| T1 | 8 | 38 |
| T2 | 8 | 13 |
| T3 | 8 | 34 |
| Óculos | 8 | 11 |

Vistos no jogo no inventário e na barra rápida, ao lado de itens do Create: `python blockbench/tools/compare_in_game.py icons`. O ícone novo do T3, a maleta, foi visto só na barra rápida.

## Limites

- RCU e câmera aparecem no inventário como o próprio bloco em 3D, sem ícone plano.

**Pendente:** seu olhar, indicadores ao lado da barra rápida e a antena incompleta na linha de montagem.
