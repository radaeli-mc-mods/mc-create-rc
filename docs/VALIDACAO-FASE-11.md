# Validação da fase 11 — controle próprio

**Estado:** lógica implementada — aguardando validação em jogo. O cliente do jogo **não** foi executado: tudo o que depende de teclado, mouse, gamepad, tela e desenho só compila
**Data:** 2026-12-11
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 11
**Decisões:** [PROPOSTA-ALCANCE-E-CONTROLE.md](PROPOSTA-ALCANCE-E-CONTROLE.md), seção 4 (C1 a C11)

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução; jogadores são `FakePlayer`

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Testes unitários | `test --no-daemon --console=plain` | 281 testes, 280 passaram. O que falhou é `AssetsTest.transmitterPartsKeepOneToOneTexelsAndOnlySwapTexturesWhenLit` ("basic_controller: the inventory model has every cube: expected 8 but was 16"), um teste de assets dos modelos do lado visual (em edição em paralelo), não da lógica desta fase |
| Build | `build --no-daemon --no-parallel --console=plain` | **Falhou**, só por causa do `AssetsTest` acima; a compilação de `main`, `gametest` e `test` passa |
| GameTests sem mods opcionais | `runGameTest` | "All 95 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 95 required tests passed" (com o Tweaked carregado o teste de importação do Tweaked roda de verdade) |

A fase acrescentou 35 testes unitários líquidos (37 novos em `transmitter/control`; saíram 2 de `StickInputTest` junto com o empacotamento dos sticks) e 6 GameTests (`TransmitterControlTests`, registrado em `RcuGameTestMod`). `TransmitterTests` mudou em duas linhas: o uso com Shift agora abre a configuração (a colocação passou a ser testada sem Shift) e o teste da tecla usa `TransmitterPoseService.input` no lugar de `sticks`.

## O que foi implementado

- **Layout puro** (`transmitter/control/ControlLayout`): botões e eixos de cada tier com índice de bit estável, tecla padrão, botão do gamepad e se é do keypad. T1: `w a s d q shift space e` e dois eixos (`left_x`, `left_y`, nas setas). T2: `m1 lb rb m2 dpad_*(4) face_*(4) select start l3 r3` e seis eixos (sticks, `trigger_left`, `trigger_right`). T3: T2 mais `c1 c2 fn1 fn2 paddle_1 paddle_2` e `key_1` a `key_40` (sem tecla padrão). Escolha minha, não vinda do documento de decisões: `select` na tecla Backspace e `start` em Enter. Mapa de upgrade T1 para T2 (`w→face_up a→face_left s→face_down d→face_right q→m1 shift→lb space→rb e→m2`, sticks iguais) e T2 para T3 (identidade); regra de carregar (`dropConflicting`): a tecla padrão cai se um slot carregado já a usa.
- **Componente** `create_rc:transmitter_bindings` (`transmitter/bindings/TransmitterBindings`, em `ModContent.TRANSMITTER_BINDINGS`, persistente e sincronizado): só guarda o que difere do padrão do tier; sem o componente valem os padrões. Por botão: par de frequências (dois itens fantasma), tecla (`KeyRef`: keysym, scancode ou mouse) e alternância. Por eixo: pares positivo e negativo, fonte (teclas, mouse X, mouse Y, eixo de gamepad), teclas, curso, sensibilidade, zona morta, retorno ao centro e atraso. A tecla é única entre os slots do mesmo controle.
- **Entrada do cliente** (`client/transmitter/TransmitterController`, só enquanto levantado e sem tela): botões por teclado, mouse e gamepad (GLFW), alternância, eixos por teclas com passos e retorno (`AxisDriver`), por mouse (passos por pixel; o mouse não vira a cabeça enquanto um eixo o usa, por `CalculatePlayerTurnEvent`) e por gamepad (zona morta `max(0.1, zona/20)`, `GamepadMath`). Com o gamepad ligado o stick da mesma posição soma com as teclas (vence o maior módulo). Um toque mais curto que um tick conta (trava pelos eventos de tecla). Teclas que estão num slot do controle são tiradas dos outros bindings do jogo enquanto o controle está levantado (T não abre o chat se estiver num botão), exceto as do próprio controle, a do FPV e a de perspectiva.
- **Rede.** `TransmitterPayloads.Sticks` virou `Input(player, long buttons, byte[] axes)` (bidirecional): o cliente envia ao mudar e a cada 10 ticks enquanto algo está pressionado (o `RemoteInputBook` expira em 30); o servidor valida (levantado, tier, eixos), reenvia aos que veem o jogador e nunca lê frequência dali. Um vetor de eixos vazio significa tudo centrado. `PROTOCOL_VERSION` do registrador passou a "2".
- **Pilotagem.** `ControllerKind.TRANSMITTER` (vestido, não na mão). Levantar um controle ligado a um RCU abre a sessão (`pilot/TransmitterPilot`); abaixar, tirar ou morrer a encerra; sem ligação aparece uma mensagem na barra de ação. Shift mais botão direito no RCU com o controle na mão liga (regra existente do pairing). `TransmitterSignals` (servidor) mapeia o input para as frequências do item vestido: botão = 15 ou 0 em `Channel.BUTTON`; eixo `v` = `max(v,0)` no par positivo e `max(-v,0)` no negativo em `Channel.AXIS`; pares que deixam de ser dirigidos recebem 0. O alcance é o do Linked Controller nativo (mesma dimensão, dentro do alcance do Create) ou, com uma vista FPV ativa, o da antena (`ReachRules.transmitterRoutes`, `RemoteReach.transmitterRouteBlocker`); fora disso solta tudo no mesmo tick.
- **Menu e edição** (só servidor; a tela é do lado visual): `TransmitterConfigMenu` (slot de importação em x=8, y=8; inventário em x=48, y=174; hotbar em y=232), aberto por Shift mais uso com o controle na mão e pela tecla "Configurar transmissor" (K) quando vestido. Payloads C2S validados contra o menu aberto: `SetFrequency`, `SetKey`, `Swap`, `SetAxis`, `ToggleButton`, `Clear`, `Discover`.
- **Importação** (C7, C10, C11): do Linked Controller, do Tweaked Controllers (por nome de registro e componente, sem classes dele) e da Linked Typewriter (item e bloco colocado, botão direito com o controle na mão). Soltar o item no slot importa na hora; o original volta intacto; o que não couber vai para o `ImportReport` (S2C) e para a barra de ação. Regras puras em `ImportMapper`.
- **Descoberta** (C8): `TransmitterDiscovery` lê os pares dos receptores da instalação, ignora os já ligados e põe os novos nos botões livres; resultado em `DiscoveryResult` (S2C).
- **Modo aprender** (C9): `TransmitterLearnMode` (cliente) e `TransmitterLearn` (servidor): com o controle levantado, botão direito num Redstone Link e depois um botão ou um eixo além da metade do curso (`LearnRules`); o servidor lê o par do link, confere alcance e grava. O controle não aciona receptores enquanto aprende.
- **Receita** `basic_controller` (`data/create_rc/recipe/basic_controller.json`: botões de madeira, chapa de cobre, redstone link, liga de andesito) e textos em `en_us.json` e `pt_br.json`.
- **Avisos de terceiros**: `THIRD_PARTY_NOTICES.md` credita o Aeroworks (mred231, código MIT). O texto MIT original (com a linha de copyright) não estava disponível localmente, só a licença dos assets dentro do jar; o aviso original continua **pendente** de ser obtido e colado.

## Cenários

### GameTests (`TransmitterControlTests`)

1. `aLinkedControllerImportsToTheSameRolesAndKeepsItsKeys`: importação nos tiers T2 e T1, par certo em cada slot, tecla original mantida, o original sem alteração.
2. `aTypewriterImportFillsBodyThenKeypadAndReportsWhatDoesNotFit`: 40 entradas; T1 aceita 8 e reporta 32; T3 aceita as 40 (corpo e depois keypad). Usa uma origem montada à mão, não um bloco da Typewriter.
3. `aTweakedControllerImportsByGamepadPosition`: só roda com o Tweaked carregado; botão A vai para `face_down`, Guide para `m1`.
4. `discoveryFillsFreeButtonsOnceAndReportsTheRest`: duplicatas contam uma vez, já ligado é contado, o excesso é reportado.
5. `aRaisedTransmitterRoutesButtonsAndSplitsAxesIntoTheirTwoPairs`: botão 15 e 0 num receptor dentro do sublevel; eixo +7 chega 7 no par positivo, -7 dá 0 nele e 7 no receptor sintonizado no par negativo; abaixar solta e encerra a sessão.
6. `aTransmitterLetsGoOfItsInputAtOnceWhenItLeavesTheRange`: dentro do alcance nativo chega 15; a 600 blocos sem vista, 0 em 3 ticks (e o controle continua levantado); de volta, volta a chegar.

O caminho do controle sem o Tweaked é o dos testes 1, 2, 4, 5 e 6, que só usam classes do mod e do Create e rodam na execução sem opcionais.

### Testes unitários (`transmitter/control`)

`ControlLayoutTest` (7), `ControlSignalsTest` (4), `AxisDriverTest` (9), `GamepadMathTest` (5), `LearnRulesTest` (2), `ImportMapperTest` (7), `DiscoveryRulesTest` (3). `StickInputTest` ficou só com a suavização.

## Não exercitados

- Tudo no cliente: leitura real de teclado, mouse e gamepad, o chute de que `CalculatePlayerTurnEvent` com sensibilidade -1/3 zera o giro (a fórmula do vanilla é `sens * 0.6 + 0.2`), o modo aprender com cliques reais, o envio periódico e os payloads S2C na tela.
- A importação da Linked Typewriter a partir de um item ou bloco real (só a regra de mapeamento e o caminho de aplicação).
- Descoberta pelos receptores reais do sublevel por jogador (o GameTest cobre a regra de atribuição).
- Tweaked: os índices dos casais (0 a 14 botões, 15 a 24 eixos) foram lidos do jar fixado, não de um controle montado em jogo.

## Limitações conhecidas

- A tela de configuração, o desenho do controle reagindo aos inputs (`TransmitterInputs.controls()`) e o HUD do FPV são do lado visual.
- Chave K da configuração coincide com `face_down` do T2 e T3: por isso, com o controle levantado, K só sai do modo aprender; a configuração abre com ele abaixado.
- O `AssetsTest` citado acima foi corrigido no lado visual: o teste agora conta também as peças `btn_*`/`trig_*` exportadas à parte (`test` passa).

## Como reproduzir

```
$env:GRADLE_USER_HOME = "$PWD\.gradle-create_rc"
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
.\gradlew.bat runGameTest -Pintegrations=tweaked,curios,ftbchunks
```

## Para validar em jogo

1. Vestir o T1, ligar a um RCU (Shift mais botão direito), levantar com R: os botões W A S D Q Shift E Espaço devem acionar receptores com a frequência do slot; os eixos das setas movem em passos e voltam ao centro.
2. Importar de um Linked Controller, de uma Typewriter e de um Tweaked pelo slot do menu; conferir o relatório do que ficou de fora.
3. Descoberta num sublevel com receptores novos; modo aprender com um Redstone Link.
4. Mouse como fonte de eixo: a cabeça não pode girar. Gamepad: zona morta e gatilhos.
5. Sair do alcance com o controle levantado: soltar tudo na hora; voltar retoma.
6. Com T e K em teclas do controle (T2 e T3): nenhum chat nem configuração abre por engano.

## Visual

Implementado depois do relatório acima; só compila (`compileJava`, `test`), nada foi visto no cliente.

- **Botões como peças.** `blockbench/export-transmitter.mjs` exporta cada `btn_*` e `trig_*` do corpo como modelo próprio (e `_bound`) e os tira do `body`; o modelo do inventário continua com todos os cubos. `client/transmitter/TransmitterControls` lista os controles por tier: teclas afundam 0,5 e acendem em vermelho, chaves viram de +22,5° para -22,5° na dobradiça, gatilhos entram até 0,75 com o valor e as pás 0,5 (DESIGN-CONTROLE D5, D7). L3/R3 afundam o stick. As teclas do keypad acendem no lugar, sem afundar.
- **Inputs reais no desenho.** `TransmitterInputs.controls()` lê `TransmitterPoses.press/held`; `TransmitterLayer` (terceira pessoa, todos os jogadores) e `TransmitterArms` (primeira pessoa) passam o estado ao renderer.
- **Tela de sinal no controle.** Para o jogador local com FPV, as 4 barras da tampa seguem as barras da antena (`FpvHud.antennaBars()`), pintadas com texels da própria textura `_bound`.
- **HUD do FPV (C12).** `client/transmitter/TransmitterHud` desenha no rodapé o modelo 3D do transmissor em uso, inclinado para mostrar a tampa, com as mesmas animações. No T3, o keypad abre no HUD enquanto suas teclas são usadas e fecha 2,5 s depois. Linked Controller em uso aparece como cartão genérico com as 6 teclas acesas conforme o Create; Tweaked, como cartão com o nome.
- **Tela de configuração.** `client/transmitter/TransmitterConfigScreen` (256×256): slot de importação, botões Descobrir e Aprender, abas Botões/Teclado (T3)/Eixos, uma linha por comando com nome (aceso enquanto o controle está apertado), tecla (clique e aperte; Backspace desvincula; Esc cancela; botão do mouse também vale), duas frequências fantasma (item no cursor define; cursor vazio ou botão direito limpa) e T de alternar. Arrastar o nome sobre outra linha troca; botão direito no nome limpa. O painel direito mostra o transmissor girando com o controle sob o mouse apertado e, na aba Eixos, os ajustes do eixo escolhido (fonte, curso, sensibilidade, zona morta, retorno e espera). Relatórios de importação e descoberta aparecem no rodapé, com o que ficou de fora no tooltip.
- **Modo aprender.** Cartão no centro da tela com a instrução e, depois de escolher o link, sua posição.

### Conferir no jogo
- Teclas, chaves, gatilhos e pás em primeira e terceira pessoa, e em outro jogador.
- O desenho do HUD em várias escalas de GUI, inclusive o keypad do T3 abrindo e fechando.
- Cada interação da tela de configuração, a captura de tecla e a troca por arrasto entre botão e direção de eixo.
- A dica do modo aprender e a saída por Esc.
