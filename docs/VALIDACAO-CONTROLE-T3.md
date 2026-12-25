# Validação — Transmissor T3: modelo, duas antenas, keypad e animações

> **Substituído em 23/12/2026.** O T3 virou uma maleta: o teclado fica dentro da tampa, que a mão direita levanta depois de apertar o botão de ligar. O desenho atual está em [DESIGN-CONTROLE](DESIGN-CONTROLE.md) e no [relatório visual](polimento/advanced_controller.md). O texto abaixo registra a primeira versão, com as abas laterais.

**Estado:** implementado; falta conferir em jogo
**Data:** 2026-12-10

Segue todos os padrões do T2 (`VALIDACAO-CONTROLE-T2.md`) e a generalização por tier do T1 (`VALIDACAO-CONTROLE-T1.md`): mesmo item vestível, mesma alça, mesmo equipar, mesma tecla `U`, mesma HUD retrátil e mesma rede. Só o visual e as animações; ainda não vincula nem pilota.

## O que mudou

- **Item** `create_rc:advanced_controller` (id provisório), "Transmissor RC (T3)", na aba de blocos funcionais e na tag `body` do Curios.
- **Modelo** (`DESIGN-CONTROLE.md` §4, proposta D do studio T3): o corpo do T2 Modo 2 sem mover nada, mais as chaves C1 e C2, Fn1 e Fn2, as pás P1 e P2, bochechas de quartzo rosa e 3 pinos; duas antenas telescópicas iguais à do T2, uma em cada canto traseiro; keypad de 40 teclas em duas metades de 4 × 5 presas na base das bochechas. 53 cubos (41 do corpo, 12 do keypad), em 15 grupos: `body`, `stick_l`, `stick_r`, `ant_left_section_1..4`, `ant_left_tip`, as mesmas à direita, `keypad_left` e `keypad_right`.
- **Inventário:** antenas recolhidas e keypad fechado sob o corpo (o exportador gira cada metade meia volta em torno da dobradiça).
- **Alça e mão:** as mesmas orelhas e transformações de exibição do T2 (`node blockbench/transmitter-held-display.mjs advanced`).

### Animações

| Movimento | Duração | O que acontece |
|---|---|---|
| `EQUIP` | 44 ticks | Igual ao T2, com o keypad fechado sob o corpo. |
| `ACTIVATE` | 60 ticks | 1. A esquerda pega pela borda de perto (do lado da barriga) e levanta. 2. A direita puxa a antena direita (clique) e volta para a borda de perto, segurando. 3. A esquerda solta, puxa a antena esquerda (clique) e volta para a borda. 4. Com as duas mãos paradas na borda, as metades do keypad giram por baixo e abrem para os lados (som de alçapão de ferro). 5. Só então as mãos vão para a posição de pilotagem, polegares nos sticks. |
| `DEACTIVATE` | 62 ticks | O inverso: as mãos saem dos sticks para a borda de perto; o keypad fecha sozinho por baixo; a esquerda empurra a antena esquerda e volta; a direita empurra a antena direita e solta; a esquerda abaixa e solta, e ele balança. |

- **Keypad automático:** nenhuma mão toca o keypad. Ele é o último a abrir antes da pose de pilotagem e o primeiro a fechar depois de sair dela.
- **Pegadas:** para levantar e enquanto uma mão trabalha, a outra segura a borda de perto, entre as dobradiças, onde o keypad nunca passa (cada metade gira por baixo do corpo). Em uso, as mãos ficam nas bochechas com os polegares nos sticks, como no T2, sobre a ponta de dentro das metades abertas.
- **Em uso:** aberto, o T3 tem 32 de largura.

## Código

- `TransmitterShape.ADVANCED`: duas `Telescopic` (`ant_left_`, `ant_right_`), duas `KeypadHalf` e as pegadas de segurar (`hold`) separadas das de uso (`grip`).
- `TransmitterMotion`: linha do tempo de duas antenas e keypad (`T3_*`), escolhida pelo tier; sons `KEYPAD_OPEN` e `KEYPAD_CLOSED`.
- `TransmitterRenderer`: gira cada metade do keypad em torno da dobradiça pelo `keypad` do quadro.
- `blockbench/transmitter-t3/advanced_controller.bbmodel`, semeado do studio por `blockbench/transmitter-t3/seed-from-studio.mjs` (não rodar de novo depois de editar no Blockbench). Exportar com `node blockbench/export-transmitter.mjs blockbench/transmitter-t3/advanced_controller.bbmodel`. O exportador agora recolhe qualquer antena `ant_<lado>_section_*` e fecha `keypad_left` e `keypad_right` no modelo de inventário; T1 e T2 saem idênticos. **Desde 23/12/2026** o script de semente saiu do repositório: a fonte é o `.bbmodel`.

## Verificações automáticas

| Verificação | Comando | Resultado |
|---|---|---|
| Build e testes unitários | `build --console=plain` | Passou. Novos: `theAdvancedKeypadOpensByItselfLastAndClosesFirst` (ordem do roteiro, uma mão sempre segurando), `theKeypadHalvesFoldUnderTheBodyAndOpenToEitherSide`, `theAdvancedHandsHoldTheNearEdgeClearOfTheKeypadThenTakeTheSticks`; `AssetsTest` cobre o T3 (orçamento de 54 cubos) |
| GameTests | `runGameTest` e `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 80 required tests passed" nos dois. Novo: `theAdvancedTransmitterGoesOnAndUpWithItsOwnTiming` |

## Roteiro em jogo

Rode com `runClient -Pintegrations=tweaked,curios,ftbchunks`.

| # | Cenário | Esperado |
|---|---|---|
| 1 | Item no inventário e na mão | Ícone com as duas antenas recolhidas e o keypad fechado embaixo (2 unidades a mais de altura) |
| 2 | Equipar com cada mão (F5) | Mesmo equipar do T2; o keypad não aparece aberto |
| 3 | `U` (F5) | Levanta; antena direita, depois a esquerda, cada uma pela mão do seu lado enquanto a outra segura a borda; o keypad abre sozinho por baixo; por último as mãos vão aos sticks |
| 4 | Em uso: WASD e setas | Os dois sticks e os polegares acompanham |
| 5 | `U` de novo | Mãos para a borda; keypad fecha; antena esquerda, depois a direita; abaixa e solta |
| 6 | Primeira pessoa, passos 3 e 5 | O keypad cabe na tela aberto; as mãos não atravessam as metades durante o giro |
| 7 | Alça de frente e de lado, pendurado e em uso | Nada atravessa o corpo nem o keypad aberto |
| 8 | Óculos, `Y` com o T3 em uso | A direita sai do stick, baixa os óculos e volta |
| 9 | Outro jogador olhando | Vê antenas e keypad abrindo, na ordem |
| 10 | `U` no meio da abertura | Ignorado até terminar (60 ticks) |

## Para conferir no jogo

- Se as mãos na pose de pilotagem, sobre a ponta de dentro das metades abertas, ficam naturais, ou se pedem uma pegada por baixo das abas (decisão em aberto em `DESIGN-CONTROLE.md` §5).
- A altura do keypad fechado sob o corpo, pendurado na barriga.
