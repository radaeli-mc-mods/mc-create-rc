# Design do controle remoto — decisões dos 3 tiers

Registro das decisões visuais e de modelagem do controle próprio (fases 11 e 12), tomadas nos studios de `docs/studio/`. As contagens de entradas vêm da decisão C1 de `PROPOSTA-ALCANCE-E-CONTROLE.md`; este documento diz como elas viram modelo.

| Studio | Proposta escolhida |
|---|---|
| `studio/controller-t1.html` | B · Transmissor |
| `studio/controller-t2.html` | A · Modo 2 |
| `studio/controller-t3.html` | D · Abas laterais |

Os studios exportam o modelo (`.json` no formato do Minecraft, UV por face) e as texturas 64×64 (`_bound` incluso) da proposta aberta. São rascunhos: a modelagem final pode ajustar texels, mas não as decisões abaixo.

## 1. Linha comum (vale para os 3 tiers)

| # | Tema | Decisão |
|---|---|---|
| D1 | Linha | O Transmissor é o padrão. Todos os tiers usam o mesmo chassi: tampa de andesito emoldurada, bochechas listradas nas laterais, chaves na borda de trás e tela de sinal na tampa. |
| D2 | Evolução | Cada tier acrescenta, não reorganiza: toda peça do tier anterior fica no mesmo lugar relativo, e os bindings caem nas mesmas peças ao subir de tier (C5). |
| D3 | Materiais | Grafite e andesito no corpo; cobre onde há rádio (antena, luvas, cabeças dos sticks, dobradiças); latão nas pontas, chaves e teclas centrais; creme nas teclas; vermelho redstone como única luz de estado; tela `#171B23` com barras cobalto. Latão nunca domina o corpo (é a cara do Linked Controller). |
| D4 | Marca de tier | Material das bochechas e número de pinos ao pé da antena: T1 cobre e 1 pino, T2 latão e 2, T3 quartzo rosa polido e 3. O quartzo rosa é a primeira cor fora das texturas atuais; fica decidido por agora e será revisto no jogo. A mesma marca vale para as antenas do RCU na fase 10. |
| D5 | Interruptores | As chaves da borda de trás são interruptores: inclinadas 22,5° para o jogador em repouso e viradas 22,5° para trás quando acionadas. 22,5° é a única rotação estática no modelo, porque o formato do Minecraft aceita esse ângulo. |
| D6 | Sticks | Sempre baixos: haste 1 × 2 × 1 de grafite e cabeça 3 × 1 × 3 de cobre sobre um anel de gimbal pintado na tampa. Inclinam até 20° com o eixo. |
| D7 | Teclas | Creme, 1 texel de altura e 0,5 de curso ao apertar; acendem em vermelho redstone. |
| D8 | Direção das extensões | Nada se estende para o lado do jogador (é a barriga). As antenas telescópicas (T2 e T3) abrem para trás, na horizontal: com 24 de comprimento, em pé ficariam desproporcionais ao corpo do jogador. A antena curta do T1 abre na vertical. |
| D9 | Construção | 1 texel = 1 unidade, dimensões inteiras; meio texel só para centralizar peças animadas. Uma textura 64×64 por item, UV por face. Peças retráteis somem pelo recorte da peça que as guarda, nunca por troca de modelo. Estados como variantes de textura (`_bound`). |
| D10 | Nomes | `snake_case` por função, com o grupo na frente para o renderer achar: `btn_`, `stick_`, `trig_`, `ant_`, `keypad_`. |
| D11 | Animação | Rotação e translação só nas peças animadas, aplicadas pelo renderer (mesmo pipeline do `GogglesArms`, sem biblioteca). |
| D12 | HUD do FPV | Fora dos studios a partir do T2; o desenho do HUD (C12) usa o próprio modelo 3D animado. |

## 2. T1 · básico

- **Entradas:** 8 digitais e 1 stick (2 eixos).
  - D-pad W, A, S, D à direita.
  - 4 interruptores de latão na borda de trás: Q, Shift, Espaço, E.
  - Stick à esquerda, baixo.
- **Corpo:** 12 × 4 × 8, de `[2,0,4]` a `[14,4,12]`, com bochechas de cobre. 16 cubos (orçamento até 18).
- **Antena:** mastro dobrável de cobre, 12 de comprimento com a ponta de latão.
  - Dobradiça no canto traseiro direito, perpendicular à traseira.
  - Em repouso, dobrada para a esquerda, paralela à traseira e um pouco menor que a largura do controle.
  - Aberta, sobe na vertical, formando um L com as costas do controle.
- **Tampa:** anel do stick, tela de sinal 4 × 2, LED e 1 pino de cobre.

## 3. T2 · intermediário

- **Entradas:** 16 digitais e 10 direções; o Tweaked cabe inteiro (15 botões e 10 direções), sobrando M2.
  - Face (4) à direita embaixo e d-pad (4) à esquerda embaixo, 1 texel acima da borda.
  - 4 interruptores: LB e RB nos internos, M1 e M2 nos externos.
  - Select e Start em latão, entre os dois grupos.
  - L3 e R3 no clique dos sticks.
  - Gatilhos analógicos LT e RT na face traseira: entram até 0,75 no corpo com o valor e acendem enquanto puxados.
- **Layout Modo 2:** os dois sticks em cima e simétricos (em `[4,7]` e `[11,7]`), d-pad e face embaixo, tela entre os sticks.
- **Corpo:** 14 × 4 × 10, de `[1,0,3]` a `[15,4,13]`, com bochechas listradas de latão e 2 pinos. 29 cubos (orçamento até 30).
- **Alça:** o transmissor é usado pendurado no pescoço (peitoral ou slot `body` do Curios). A alça prende nas duas quinas traseiras da borda de cima, em orelhas de aço; alça e orelhas são desenhadas pelo renderer, não fazem parte do modelo. Implementação e roteiro em `VALIDACAO-CONTROLE-T2.md`.
- **Antena:** telescópica, no canto traseiro direito, abrindo para trás na horizontal.
  - Luva de cobre 2 × 2, 4 seções 1 × 1 alternando grafite e andesito, ponta de latão.
  - Estendida: 24 de comprimento, o dobro da do T1.
  - Recolhida: cada seção mostra só 1 unidade, como seções guardadas.
  - Abre quando o jogador entra em modo de interação com o controle (tecla `U`, a mão direita puxa a ponta) e recolhe quando sai. A textura `_bound` (LED e barras acesas) acompanha o uso por enquanto, até existir vínculo.

## 4. T3 · avançado

- **Corpo:** o do T2 Modo 2 sem mover nenhuma peça, mais 6 digitais (22 no total) e 41 cubos (orçamento até 42).
  - Interruptores C1 e C2 no centro da borda de trás (6 no total).
  - Fn1 e Fn2 sob a tela.
  - Pás P1 e P2 na traseira, entre os gatilhos, com 0,5 de curso.
  - Bochechas de quartzo rosa polido e 3 pinos.
- **Antenas:** duas telescópicas iguais à do T2, uma em cada canto traseiro, abrindo juntas para trás.
- **Keypad (proposta D, abas laterais):** 40 teclas em duas metades de 4 colunas × 5 fileiras (colunas 1–4 à esquerda, 5–8 à direita).
  - Cada metade é uma placa de grafite e 5 fileiras, com as teclas pintadas na textura e 1 texel escuro entre elas. A tecla acende sozinha; a fileira não afunda.
  - Dobradiças na base das bochechas e puxadores de latão nas pontas.
  - Fechado: as duas metades giram 180° por baixo e ficam deitadas lado a lado sob o corpo, teclas para baixo, cobrindo os 16 de largura sem sobrar nada.
  - Aberto: cada metade fica do seu lado e o controle chega a 32 de largura.
  - 12 cubos (orçamento do keypad até 12).
- **Typewriter:** com 22 + 40, uma de até 62 teclas entra inteira, primeiro nas teclas do corpo com a mesma tecla e depois no keypad (C1, C7).

## 5. Para depois

- **Pose das mãos no T3:** com o keypad aberto, as abas laterais ocupam o lugar onde as mãos seguram o controle. Na primeira animação (`VALIDACAO-CONTROLE-T3.md`), o keypad abre sozinho com o controle, por último, com as mãos segurando a borda de perto; depois as mãos vão às bochechas, polegares nos sticks. Conferir no jogo.
- **Altura fechado:** o keypad fechado acrescenta 2 unidades sob o corpo do T3; conferir no jogo.
- **Ids dos itens:** `create_rc:advanced_controller` e `intermediate_controller` são provisórios.
- **Antenas do RCU (fase 10):** ainda sem studio; seguem a marca de tier D4.
