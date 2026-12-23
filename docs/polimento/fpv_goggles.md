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

## 1 · Desfazer as orelhas · alta

**Evidência.** Erguidos, os dois tubos cinza sobem acima da cabeça e a frente fica virada para cima. De frente, parecem orelhas de mouse sobre um chapéu preto.

- [ ] Reduzir a profundidade dos tubos de 3 para 2 px e unir os dois em um visor único de 8 × 3 px, com duas lentes. Comparar com os tubos separados na mesma pose.
- **Aceite.** Erguidos, leem-se óculos na testa a quatro blocos, de frente e de perfil.

## 2 · Trazer os materiais do Create · alta

**Evidência.** Ferro escuro em tudo. Ao lado dos óculos do Create na barra rápida, não parecem da mesma família.

- [ ] Aro de cobre em volta das lentes, corpo de ferro só atrás e tira de couro na rampa de madeira escura.
- **Aceite.** Texels quentes em 50% ou mais. Não se confundem com os Engineer's Goggles.

## 3 · Lentes que se veem · alta

**Evidência.** Cada lente tem 2 × 2 px, com um reflexo azul que ocupa metade.

- [ ] Lente de 3 × 2 px, escura, com um pixel de reflexo no alto à esquerda. Em sessão, a lente acende em azul.
- **Aceite.** O estado em uso se distingue de frente a quatro blocos. Hoje, vincular muda 10 texels de 432, na ponte e na antena.

## 4 · Integrar a antena · média

**Evidência.** O módulo de cobre fica pendurado de um lado, com mastro listrado de quatro tons.

- [ ] Mastro de 3 px com um reflexo, saindo da tira. Mesmo desenho do dipolo do [RCU](remote_control_unit.md).

## 5 · Ícone · alta

**Evidência.** O ícone parece um binóculo com um termômetro solto ao lado. A antena não toca os óculos. Vincular muda 4 pixels.

- [ ] Óculos de frente com a tira em arco e a antena saindo da armação. Refazer junto `textures/slot/fpv_goggles.png`.
- **Aceite.** Uma silhueta só. Estado com pelo menos 8 pixels.

Conferir skins com a segunda camada do chapéu, com os braços da animação e com o slot do Curios.
