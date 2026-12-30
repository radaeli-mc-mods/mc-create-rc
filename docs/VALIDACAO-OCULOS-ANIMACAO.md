# Validação — animações de baixar e levantar o óculos FPV

**Estado:** implementada — conferida em jogo por Claude (um jogador, singleplayer); falta a validação completa do roteiro
**Data:** 2026-12-09

## O que mudou

- O óculos usado (capacete ou Curios) fica **em descanso**, com a ótica levantada sobre a testa. Ele desce para a frente dos olhos enquanto o player tem uma sessão FPV em qualquer estado.
- O modelo usado foi separado em duas partes (`fpv_goggles_worn_strap*` e `fpv_goggles_worn_optic*`). A faixa, o transceptor e a bateria ficam fixos na cabeça; a ótica (os dois canos e a ponte) gira numa dobradiça no topo da borda de trás, onde a faixa encontra a ótica (`GogglesRig`: `y=10`, `z=4`, 100° em descanso).
- Sem lib de animação: as timelines são puras (`fpv/goggles/GogglesMotion`), em ticks e em tempo real. A cinemática do braço (`GogglesRig`) também é pura, e as duas têm testes unitários.
- O braço que mexe no óculos é o **livre**, oposto ao braço principal (respeita o canhoto). O item da mão livre fica escondido durante o movimento.

| Movimento | Quando | Braço | Duração |
|---|---|---|---|
| `LOWER` | A sessão FPV começou | Sim: alcança, solta da testa, baixa e volta | 22 ticks (trava em 14) |
| `RAISE` | O player encerrou a sessão (tecla FPV) | Sim | 17 ticks (trava em 11) |
| `RAISE_FORCED` | Outro motivo encerrou a sessão (sinal, RCU destruída, morte) | Não | 7 ticks |
| `TAP` | O servidor recusou o início (sem RCU, sem câmera, limite) | Sim: toca, dá um leve empurrão e volta; o óculos não desce | 16 ticks |
| `PUT_ON_RIGHT` / `PUT_ON_LEFT` (0.2.1) | O player vestiu o óculos da mão (principal ou secundária) | Os dois: um leva o óculos à testa, o outro passa a faixa por trás (`GogglesPutOn`) | 38 ticks (faixa presa em 28) |
| `SET_DOWN` / `SET_UP` | Um player entra no campo de visão de outro | — | sem animação |

### Rede

- O servidor (`GogglesPoseService`) envia `FpvPayloads.GogglesPose` ao próprio player e a quem o vê, ao fim do tick. Uma sessão trocada por outra no mesmo tick não mexe o óculos. Quem passa a ver um player recebe a posição atual; quem sai do servidor com o óculos baixado é esquecido por todos.
- No cliente do próprio player, a descida é **prevista**: ao apertar a tecla, o braço já começa e espera com a mão no óculos (tick 8) até a resposta. Uma resposta positiva continua dali; uma recusa vira `TAP`; sem resposta em 30 ticks, também. A tecla é ignorada enquanto o óculos está em movimento.
- O protocolo FPV subiu de `6` para `7`.

### Primeira pessoa

- O braço entra por baixo da borda lateral do lado dele, com o ombro fixo à câmera como as mãos vanilla (`GogglesRig.firstPersonShoulder`). Na descida, ele sobe e sai pelo topo da tela; depois volta pela borda inferior da "cortina" e acompanha essa borda até cobrir a tela (`GogglesRig.reachInFirstPerson`, que põe a palma exatamente no ponto pedido da tela). A primeira versão usava o ombro real, sob a câmera, e o braço cobria quase metade da tela; foi trocada depois do teste em jogo.
- A cortina é a tela de sinal (estática) descendo com o óculos, com o aro e a ponte do nariz na borda inferior e uma sombra sobre o mundo. A visão remota só é trocada quando a cortina cobre tudo, e o HUD só aparece a partir daí.
- Ao levantar, a visão remota sai na hora, como antes; a cortina começa cheia e sobe com a mão empurrando a borda.
- O som de "engage" espera o óculos travar sobre os olhos. Na trava há um clique metálico, audível para quem está perto.

### Terceira pessoa

- `HumanoidModelMixin` (fim do `setupAnim`) gira o braço livre até o ponto onde a mão segura a ótica. Esse ponto acompanha a cabeça (pitch e yaw) e a dobradiça, então a mão conduz o óculos de fato. A animação mistura a pose normal do braço com essa, pelo `reach`.
- `ItemInHandLayerMixin` esconde o item da mão livre enquanto ela trabalha.
- Com Curios e um capacete ao mesmo tempo, o óculos é desenhado 10% maior em volta da cabeça, para não atravessar o capacete.

## Verificações automáticas

| Verificação | Comando | Resultado |
|---|---|---|
| Build e testes unitários | `build --console=plain` | Passou. Novos: `GogglesMotionTest` (12) e `GogglesRigTest` (10); `AssetsTest` agora cobre os quatro modelos separados |
| GameTests | `runGameTest` | "All 62 required tests passed" |

## Conferido em jogo

Cliente `runClient -Pintegrations=curios`, mundo `zz-sodium-check`, óculos no capacete, sessão aberta por `/create_rc fpv view` e fechada com `Y`. Nenhum erro de mixin do Create: RC no log.

| Cenário | Resultado |
|---|---|
| Descanso (F5, de frente) | A ótica fica levantada sobre a testa, as lentes para cima e para a frente |
| `Y` com óculos sem vínculo (F5) | A mão esquerda (livre) sobe até o lado do óculos e volta (`TAP`) |
| Descida (F5) | A mão alcança, a ótica desce até os olhos, depois a tela de sinal |
| Subida (F5) | A cortina sobe com o aro e a ponte do nariz, e a mão leva a ótica até a testa |
| Descida em primeira pessoa | O braço entra pela borda esquerda e sai pelo topo, a cortina desce até cobrir a tela, depois o HUD e a tela de sinal |
| Subida em primeira pessoa | A cortina sobe empurrada pela mão, o mundo volta e o braço sai pela borda |
| Com o HUD escondido (F1) | A cortina funciona, mas o braço em primeira pessoa não aparece: o vanilla não desenha mãos com o HUD escondido |

Não conferido: outro player olhando, Curios com capacete, canhoto, recusa com a tecla depois de vincular, encerramento forçado.

## Roteiro em jogo

Rode com `runClient -Pintegrations=curios` e, para a terceira pessoa vista por outro player, um segundo cliente ou um servidor dedicado.

| # | Cenário | Esperado |
|---|---|---|
| 1 | Equipar o óculos no capacete | Ótica levantada sobre a testa, faixa na altura dos olhos |
| 2 | Equipar no slot `fpv_goggles` do Curios, sem capacete | Igual ao 1 |
| 3 | Curios com capacete de ferro | Óculos por fora do capacete, sem atravessar |
| 4 | Apertar `Y` com óculos vinculado (primeira pessoa) | Braço sobe e sai pelo topo, a cortina desce com a mão na borda, clique ao travar, sinal, depois a imagem |
| 5 | Apertar `Y` de novo | A cortina sobe com a mão empurrando a borda, depois o braço desce |
| 6 | O mesmo em F5 (terceira pessoa) | A mão vai à testa, solta, baixa a ótica e volta; ao levantar, o inverso |
| 7 | Outro player olhando | Vê a mesma animação; se chegar depois, vê o óculos já baixado |
| 8 | `Y` com óculos sem vínculo | Toque no óculos, leve empurrão, o óculos não desce; aparece a mensagem de sempre |
| 9 | Quebrar a RCU durante o FPV | A ótica sobe sozinha, sem o braço |
| 10 | Canhoto (opção do jogo) | O braço direito é o que mexe no óculos |
| 11 | Segurando item nas duas mãos | O item da mão livre some só durante o movimento |
| 12 | Apertar `Y` várias vezes rápido | Só uma ação por vez; nada fica preso |
| 13 | Ver o próprio corpo pela câmera FPV | Óculos baixado na cabeça |

## Pontos a afinar em jogo

Os valores são constantes em `GogglesRig` e `GogglesMotion`: dobradiça e ângulo de descanso, ponto da pegada, alvos da mão na tela (`palmScreenX`, `palmScreenY`), duração de cada fase e escala por cima do capacete.
