# Validação — Transmissor T2: item, alça e animações

**Estado:** implementado; falta conferir em jogo
**Data:** 2026-12-10

Primeira entrega do controle próprio (fases 11 e 12 de `PROPOSTA-ALCANCE-E-CONTROLE.md`, desenho em `DESIGN-CONTROLE.md`). Só o visual e as animações: o T2 ainda não vincula, não pilota e não lê controle de verdade.

## O que mudou

- **Item** `create_rc:intermediate_controller` (id provisório), "Transmissor RC (T2)". Vai no slot do peitoral ou, com Curios, num slot `body` (este mod dá o slot `body` aos jogadores).
- **Equipar:** botão direito com o item na mão (principal ou secundária), com ou sem shift.
  - Peitoral vazio: vai para o peitoral.
  - Peitoral ocupado e Curios com slot `body` livre: vai para o Curios.
  - Senão: troca com o peitoral, como uma armadura.
  - Com um transmissor já equipado (peitoral ou Curios): os dois trocam de lugar, e o antigo volta para a mão. Não troca enquanto o equipado está em uso ou em movimento.
  - Na mão, o transmissor pende de pé, preso pela lateral, com a face para a perna: é exatamente o primeiro quadro da animação de equipar, em terceira e em primeira pessoa (as transformações de exibição saem de `blockbench/transmitter-held-display.mjs intermediate`, que as calcula a partir de `TransmitterRig.inHand` e `viewInHand` e confere que coincidem).
  - Vínculo e modo aprender, que usariam o clique, ficam para quando existirem (provavelmente com shift).
- **Usar:** a tecla `U` (configurável, "Transmissor: segurar e usar") levanta o transmissor e abre a antena, ou guarda. Com ele em uso, todo o input vai para ele: o jogador não anda, não pula, não agacha, não ataca, não usa, não troca de slot, não larga item e não abre o inventário. O mouse continua virando a cabeça, e chat, Esc, F5, `Y` e `U` continuam funcionando.
- **Sticks de teste:** WASD movem o stick esquerdo, as setas o direito. As teclas de trocar câmera (setas, por padrão) cedem lugar ao stick enquanto o transmissor está em uso.
- **Óculos:** com o transmissor em uso, `Y` faz a mão direita soltar o stick, baixar (ou levantar) os óculos e voltar. A esquerda continua segurando o transmissor.

### Animações

| Movimento | Quando | Duração | O que acontece |
|---|---|---|---|
| `EQUIP` | Uso com o item na mão | 44 ticks | A mão que segurava o item leva o transmissor ao peito. A cabeça se inclina para a frente e para o lado oposto à mão da alça; a outra mão pega a alça, passa por cima da cabeça e assenta na nuca (som de couro), e a cabeça volta. Em primeira pessoa a câmera faz um aceno leve (9° e 2,5° de rolagem). A primeira solta, o transmissor cai na barriga e balança até parar (som de corrente). |
| `ACTIVATE` | `U` com ele pendurado | 30 ticks | A esquerda pega e levanta até o peito, com a face virada para os olhos. A direita puxa a antena até o fim (clique), depois vai para o stick direito. |
| `DEACTIVATE` | `U` com ele em uso | 30 ticks | A direita sai do stick e empurra a antena (clique). A esquerda abaixa e solta, e ele balança um pouco. |
| `SET_HANG` / `SET_ACTIVE` | Jogador entra no campo de visão, ou o transmissor sai do corpo em uso | — | Sem animação |

- **Em uso:** as duas mãos ficam sobre os sticks, e o polegar acompanha a inclinação de cada um (até 20°, com suavização).
- **Pendurado:** balança de leve enquanto o jogador anda.
- **Antena (T2):** 4 seções telescópicas que abrem para trás, na horizontal. Recolhida, cada seção mostra 1 unidade; aberta, 6 (24 no total). Em uso, o transmissor usa a textura `_bound` (LED e barras acesas).
- **Alça:**
  - Prende nas duas quinas traseiras da borda de cima: em cada uma, uma orelha de aço no vão entre o corpo e a bochecha, com o anel para fora (`TransmitterRig.lug` e `hook`). O modelo não tem mais o olhal no meio da face (29 cubos); as orelhas são desenhadas pelo renderizador.
  - De cada anel: um mosquetão de aço, a ponta costurada da fita (dupla), a fita com espessura e uma fivela de plástico preto até o peito; depois um acolchoado mais largo e grosso passa pelos ombros e cruza as costas.
  - As fitas sobem por fora das bochechas, sem atravessar o corpo nem passar pela frente da face (`TransmitterRigTest.theStrapClearsTheBodyHangingAndHeld`).
  - Enquanto equipa, as fitas vão dos ganchos até a mão que passa a alça.
  - Sobre um peitoral (Curios), tudo fica um pouco mais para fora.
- **Primeira pessoa:** em uso, o transmissor aparece na metade de baixo da tela, no centro, com os dois braços entrando pelas laterais, e as fitas saem dos ganchos para baixo e para fora, ao lado dele. Ao equipar, a mão da alça sai pelo topo da tela e o transmissor cai para fora de vista.

### HUD retrátil

- Com o transmissor em uso ou uma visão FPV ativa, a parte de baixo da HUD vanilla (hotbar, barra e nível de XP, corações, armadura, fome, ar, vida da montaria, nome do item) desce e some.
- **Movimento:** três fileiras, sempre em pixels inteiros da GUI. Descendo, a hotbar sai primeiro e as fileiras de cima vão atrás (60 ms entre elas), depois de subir 1 a 2 px; subindo, a fileira de cima volta primeiro e cada uma passa 2 a 3 px do lugar antes de assentar. Nenhuma fileira cruza outra. Descer leva 300 ms, subir 400 ms; inverter no meio parte de onde está.
- **Do controle para o FPV (e vice-versa):** a HUD só volta depois de 300 ms sem nenhum dos dois, então trocar de um para o outro não a faz reaparecer.
- **Espiar:** trocar de slot, mudar o que está nas mãos (largar, comer, trocar de mão) ou levar dano traz a HUD por 2,5 s; depois ela desce de novo.
- Uma fileira fora da tela não é desenhada. Chat, títulos, barra de ação e a HUD do FPV não se movem.
- Regra pura em `client/hud/HudRetraction` (`HudRetractionTest`), ligação em `client/hud/RetractingHud`.

### Rede

- **Servidor:** `TransmitterPoseService` guarda quem está com o transmissor em uso e envia `TransmitterPayloads.Pose` ao próprio jogador e a quem o vê.
- **Sticks:** só são enviados quando mudam (1 byte, 2 bits por eixo), e o servidor os repassa a quem vê o jogador.
- **Previsão no cliente:** o próprio cliente prevê o `U`. Se o servidor recusar (transmissor ainda em movimento), ele responde com a posição real.
- **Tirar o transmissor em uso** (ou morrer) encerra o uso sem animação.
- **Protocolo:** canal novo `create_rc_transmitter`, versão 1.

## Arquivos e assets

- **`blockbench/transmitter-t2/intermediate_controller.bbmodel`:** fonte do modelo. Tem 8 grupos animados (`body`, `stick_l`, `stick_r`, `ant_section_1..4`, `ant_tip`) e as duas texturas 64×64 embutidas.
  - Foi semeado do studio, layout A, por `blockbench/transmitter-t2/seed-from-studio.mjs`, que não deve ser rodado de novo depois que o modelo for editado no Blockbench. **Desde 23/12/2026** o script de semente saiu do repositório: a fonte é o `.bbmodel`.
- **Depois de editar no Blockbench:**
  ```powershell
  node blockbench/export-transmitter.mjs blockbench/transmitter-t2/intermediate_controller.bbmodel
  ```
  - Gera as texturas, um modelo por grupo (e `_bound`) e o modelo de inventário com a antena recolhida.
  - Os grupos `ant_*` saem deslocados +16 em z, porque o Minecraft recusa cubos fora de -16..32 e a antena aberta chega a z = -22. O renderizador desfaz o deslocamento (`TransmitterRig.ANTENNA_MODEL_SHIFT`).
- **`blockbench/transmitter-strap.mjs`:** gera `textures/entity/transmitter_strap.png`, com as colunas webbing, acolchoado e aço. **Desde 23/12/2026** a alça sai de `blockbench/tools/controller_paint.py strap`.
- **Código:**
  - `transmitter/`: regras puras `TransmitterMotion`, `TransmitterRig` e `StickInput`, mais item, slots, serviço e rede.
  - `client/transmitter/`: poses, input, renderizador, camada e braços.
  - `integration/curios/CuriosTransmitter`.
  - `HumanoidModelMixin` e `ItemInHandLayerMixin` agora também atendem o transmissor.

## Verificações automáticas

| Verificação | Comando | Resultado |
|---|---|---|
| Build e testes unitários | `build --console=plain` | Passou. Novos: `TransmitterMotionTest` (8), `TransmitterRigTest` (10), `StickInputTest` (3); `AssetsTest` cobre as partes do T2 (UV 1:1, `_bound` só troca textura, limites -16..32, orçamento de 30 cubos, tag e slot do Curios) |
| GameTests | `runGameTest` e `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 78 required tests passed" nos dois. Novos em `TransmitterTests`: equipar com o uso, segundo transmissor recusado, mão secundária, peitoral (Curios ou troca), `U` só com o item vestido e não durante o movimento, fim do uso ao tirar o item |
| Cliente sobe | `runClient -Pintegrations=tweaked,curios,ftbchunks` | Modelos carregam sem erro (a primeira tentativa revelou o limite -16..32, corrigido) |

Uma execução com integrações falhou uma vez em `avehicleflownfarawaystaysundercontrol` (voo, sem relação com o T2) e passou na seguinte.

## Roteiro em jogo

Rode com `runClient -Pintegrations=tweaked,curios,ftbchunks`; para o item 12, também um segundo cliente (`runClient2`) ou um servidor dedicado.

| # | Cenário | Esperado |
|---|---|---|
| 1 | Item no inventário e na mão | Ícone com a antena recolhida, legível; na mão, tamanho razoável |
| 2 | Botão direito com a mão principal (F5, de frente) | Antes, segurando: pende de pé da mão, sem salto quando a animação começa. A direita leva o transmissor ao peito; a cabeça inclina; a esquerda passa a alça pela cabeça até a nuca e a cabeça volta; a direita solta; ele cai na barriga e balança |
| 3 | O mesmo com a mão secundária | Os papéis dos braços se invertem |
| 4 | Pendurado, andando | Balança de leve; alça no pescoço e nas costas, como na foto "solto" |
| 5 | `U` (F5) | A esquerda levanta, a direita puxa a antena (clique) e vai para o stick, como na foto "mãos no transmissor" |
| 6 | Em uso: WASD e setas | Sticks inclinam e os polegares acompanham; o jogador não anda; o mouse vira a cabeça |
| 7 | Em uso: clicar, rolar o mouse, `E`, `Q`, teclas 1–9 | Nada acontece |
| 8 | `U` de novo | A direita empurra a antena e a esquerda abaixa e solta |
| 9 | Primeira pessoa, passos 2, 5 e 8 | Transmissor embaixo no centro com os dois braços; antena abrindo para a frente; sem itens nas mãos |
| 10 | Óculos vestidos e vinculados, transmissor em uso, `Y` | A direita solta o stick, baixa os óculos e volta; em primeira pessoa, o braço direito vai para a cortina |
| 11 | Curios com peitoral de ferro | Uso põe no slot `body`; desenhado por fora do peitoral |
| 12 | Outro jogador olhando | Vê as mesmas animações e os sticks; quem chega depois vê a pose certa |
| 13 | Tirar o transmissor (inventário) em uso | Volta ao controle normal; nada fica preso |
| 14 | `U` várias vezes rápido | Só uma ação por vez |
| 15 | Alça, de frente e de lado (F5), pendurado e em uso | Ganchos nas quinas de trás da borda de cima; mosquetão, fivela e acolchoado com volume; nada atravessa o corpo nem fica na frente da face |
| 16 | `U` e depois `U` de novo | A HUD desce (hotbar primeiro) ao ativar e volta (fileira de cima primeiro) ao desativar, pixel a pixel |
| 17 | Transmissor em uso, `Y` para o FPV, depois `U` para guardar o transmissor | A HUD continua escondida; só volta ao sair do FPV |
| 18 | FPV ativo: trocar de slot, levar dano | A HUD sobe, fica 2,5 s e desce de novo |

## Não feito / para depois

- Vínculo, pilotagem, controle real (teclado do Aeroworks, gamepad) e HUD do FPV com o controle.
- Animações de tirar o transmissor e de equipar pelo inventário (shift-click no inventário põe direto, sem animação).
- T1 e T3: ver `VALIDACAO-CONTROLE-T1.md` e `VALIDACAO-CONTROLE-T3.md`. O que muda por tier (peças, antenas, orelhas, pegadas) foi para `TransmitterShape`.
- Ajuste fino das poses (`TransmitterRig.HANG`, `HOLD`, `VIEW_HOLD`, pontos de pegada) depois de ver em jogo.
