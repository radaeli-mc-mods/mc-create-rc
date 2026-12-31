# FPV Goggles · diagnóstico visual

**Veredito: remodelagem.** É o equipamento mais visto em outros jogadores e o que menos parece do Create.

![Prancha](img/fpv_goggles.png)

## Evidências e limites

[Na testa, com o T1](../../runs/visual-review/jogo/t1-vestido.png) · [Barra rápida](../../runs/visual-review/jogo/barra.png) · [Ícones](img/icones.png) · [Estados](img/estados.png). A pose abaixada, sobre os olhos, ficou sem captura, porque exige uma sessão de FPV.

Referência: **Engineer's Goggles** do Create, com aro de latão, lente azulada e tira de couro.

| Medida | FPV Goggles | Engineer's Goggles |
| --- | ---: | ---: |
| Cubos | 9 | 9 |
| Texels neutros | 87% | 0% |
| Texels quentes | 11% | 79% |

As lentes ocupam 2% dos texels.

**Preservar:** as partes `optic` e `strap`, a dobradiça, a descida até os olhos, a cortina em primeira pessoa e a antena, que diferencia estes óculos dos do Create.

## Estudo · três opções

![Opções](img/oculos-estudo.png)

As três têm aro de cobre, tira de couro, rádio de cobre com antena de ponteira de latão e lentes que acendem em azul durante a sessão. A luz de vínculo fica no aro, ao lado do rádio, no próprio rádio e na bateria.

| | Atual | A · Visor, dobradiça | B · Dois aros, dobradiça | C · Visor que desliza |
| --- | ---: | ---: | ---: | ---: |
| Cubos | 9 | 9 | 14 | 9 |
| Texels quentes | 12% | 69% | 89% | 69% |
| Lente, cada uma | 2 × 2 px | 3 × 2 px | 2 × 2 px | 3 × 2 px |
| Em repouso, de frente | Orelhas | Aba de boné | Duas abas | Óculos na testa |
| Código | | Só o modelo | Só o modelo | Modelo, pose e braços |

**O que o estudo mostrou.** O problema das orelhas não é só dos tubos. A dobradiça gira 100°, então em repouso as lentes apontam para o céu e quem olha de frente vê a parte de baixo. Trocar a malha sem mudar a pose dá uma aba de boné.

**Escolhida em 23/12/2026: C**, que era a recomendação. O visor sobe 3 px e inclina 18° para trás, com as lentes ainda para a frente, como óculos de aviador erguidos. Exige mudar a pose em `GogglesRig` e, junto, o alvo da mão em `GogglesArms`, com os testes dos dois. O desenho B também poderia deslizar. A pose nova valeria só para a prévia até a promoção.

Medidas e imagens offline, com uma cabeça só de referência: segunda camada da pele, capacete e o caminho entre as duas poses ficam para a prévia. O script do estudo está no histórico do Git, no commit `53c61ee`.

## Primeira rodada da prévia · 23/12/2026

**Promovido em 23/12/2026:** este desenho agora é o do jogo, sem item de prévia. Fonte: `blockbench/fpv-goggles/fpv_goggles_worn.bbmodel`.

- **Pose.** `GogglesRig.Fit.SLIDING`: em repouso o visor fica 3 px acima dos olhos, inclinado 18° para trás. No caminho ele se afasta até 1 px da testa. A mão segue o mesmo cálculo. Os tempos da animação e a cortina em primeira pessoa são os mesmos.
- **Lentes.** São uma parte própria. Acendem em azul quando o visor trava sobre os olhos e são desenhadas com brilho total, então aparecem à noite.
- **Vínculo.** Luz no aro, no rádio e na bateria. Desde 31/12/2026, só no rádio, na lateral.
- **Medidas.** 15 cubos, contra 9: a armação virou cinco peças para a lente poder acender sozinha. 68% de tons quentes, contra 12%. Densidade 1:1, nenhuma face coplanar.

Visto no jogo, ao lado dos atuais: em repouso de frente, de três quartos, de lado, de costas e a quatro blocos, com e sem vínculo; abaixados de dia e de noite; e a descida quadro a quadro em outro jogador. As poses foram tocadas direto no cliente, sem sessão. [Comparação](../../runs/visual-review/jogo/fpv_goggles/comparacao.png), arquivo local.

**Por cima de capacete**, no slot do Curios: visto com os sete capacetes do Minecraft, em repouso e abaixado, e com ferro e netherita também de frente, de lado e de costas. O visor fica na frente do capacete e a tira por fora dele, sem atravessar. Capturas com `compare_in_game.py fpv_goggles_helmets`, em [arquivo local](../../runs/visual-review/jogo/fpv_goggles_helmets/comparacao.png). A descida por cima de um capacete não foi capturada.

**Pendente:** seu olhar, uma sessão real, visão por uma câmera remota, braço fino, shaders e ícone (fase 5).

## Na mão · 30/12/2026

O óculos deixou de ser um sprite na mão: é o modelo usado, com as três partes juntas, seguro pela lateral da armação, com a tira pendendo embaixo. O sprite fica só no inventário. Captura: `compare_in_game.py fpv_goggles_hand`.

## 1 · Desfazer as orelhas · alta

**Evidência.** Erguidos, os dois tubos cinza sobem acima da cabeça e a frente fica virada para cima. De frente, parecem orelhas de mouse sobre um chapéu preto.

- [x] Reduzir a profundidade dos tubos de 3 para 2 px e unir os dois em um visor único de 8 × 3 px, com duas lentes. Comparar com os tubos separados na mesma pose.
- **Aceite.** Erguidos, leem-se óculos na testa a quatro blocos, de frente e de perfil.

## 2 · Trazer os materiais do Create · alta

**Evidência.** Ferro escuro em tudo. Ao lado dos óculos do Create na barra rápida, não parecem da mesma família.

- [x] Aro de cobre em volta das lentes, corpo de ferro só atrás e tira de couro na rampa de madeira escura.
- **Aceite.** Texels quentes em 50% ou mais. Não se confundem com os Engineer's Goggles.

## 3 · Lentes que se veem · alta

**Evidência.** Cada lente tem 2 × 2 px, com um reflexo azul que ocupa metade.

- [x] Lente de 3 × 2 px, escura, com um pixel de reflexo no alto à esquerda. Em sessão, a lente acende em azul.
- **Aceite.** O estado em uso se distingue de frente a quatro blocos. Hoje, vincular muda 10 texels de 432, na ponte e na antena.

## 4 · Integrar a antena · média

**Evidência.** O módulo de cobre fica pendurado de um lado, com mastro listrado de quatro tons.

- [x] Mastro de 3 px com um reflexo, saindo da tira. Mesmo desenho do dipolo do [RCU](remote_control_unit.md).

## 5 · Ícone · alta

**Evidência.** O ícone parece um binóculo com um termômetro solto ao lado. A antena não toca os óculos. Vincular muda 4 pixels.

- [ ] Óculos de frente com a tira em arco e a antena saindo da armação. Refazer junto `textures/slot/fpv_goggles.png`.
- **Aceite.** Uma silhueta só. Estado com pelo menos 8 pixels.

Conferir skins com a segunda camada do chapéu, com os braços da animação e com o slot do Curios.
