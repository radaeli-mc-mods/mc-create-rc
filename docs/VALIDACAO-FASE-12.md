# Validação da fase 12 — tiers, keypad e HUD (lado da lógica)

**Estado:** lógica implementada — aguardando validação em jogo. O cliente do jogo **não** foi executado. Os desenhos do HUD do FPV e a telinha de sinal no controle são do lado visual e não fazem parte deste relatório.
**Data:** 2026-12-11
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 12
**Decisões:** [PROPOSTA-ALCANCE-E-CONTROLE.md](PROPOSTA-ALCANCE-E-CONTROLE.md) (C1, C5, C7, C10), [DESIGN-CONTROLE.md](DESIGN-CONTROLE.md) (D2)

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- GameTests em servidor de teste sem interface (`runGameTest`), jogadores `FakePlayer`

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build --no-daemon --no-parallel --console=plain` | BUILD SUCCESSFUL; 291 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 100 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 100 required tests passed" (o teste do Tweaked inteiro roda de verdade) |

Em relação à fase 11: +10 testes unitários (281 para 291) e +5 GameTests (95 para 100, `TransmitterUpgradeTests`, registrado em `RcuGameTestMod`). Uma primeira execução com os opcionais falhou por uma suposição errada do meu teste (o M2 do T2 não tem correspondente no Tweaked e fica vazio); o teste foi corrigido, o código de jogo não.

## O que foi implementado

- **Receitas de subida de tier (C5).** O 1.21.1 não tem `crafting_transmute`, então há um tipo de receita próprio, `create_rc:transmitter_upgrade` (`transmitter/upgrade/TransmitterUpgradeRecipe`, serializer em `ModContent.TRANSMITTER_UPGRADE_SERIALIZER`). É um `ShapedRecipe` (formato JSON idêntico ao do vanilla, tipo trocado) que só muda `assemble`: o resultado herda o transmissor da grade (`TransmitterUpgrades`). Os bindings passam por `TransmitterBindings.upgraded(from, to)`; todos os outros componentes vão como estavam (a ligação com o RCU, `create_rc:rcu_binding`, nome personalizado e o que outros mods puserem no item). Continua sendo um `CraftingRecipe` de `RecipeType.CRAFTING`, então a mesa, o livro de receitas e visualizadores de receita o leem como shaped; o visualizador mostra o resultado sem os componentes herdados, o que é esperado. Não há tratamento especial para a Mechanical Crafter do Create (ela usa `MechanicalCraftingRecipe`, outro tipo): fica fora de escopo. JEI/EMI não foram executados.
- **Receitas** (`data/create_rc/recipe`), todas com ids conferidos nos jars fixados (Create 6.0.10: `create:analog_lever`, `create:electron_tube`, `create:precision_mechanism`, `create:transmitter`, tag `c:plates/brass`; as receitas são carregadas pelo `RecipeManager` nos GameTests):
  - `create_rc:basic_controller` (fase 11, já existia e carrega): `" C " / "BLB" / "BAB"` com chapa de cobre, botões de madeira, `create:redstone_link` e `create:andesite_alloy`.
  - `create_rc:intermediate_controller` (tipo `transmitter_upgrade`): `"SUS" / "BNB" / "E E"` com S = `create:analog_lever` (2), U = `create_rc:basic_controller`, B = tag `minecraft:wooden_buttons` (2), N = `create:precision_mechanism`, E = `create:electron_tube` (2). É o custo do Tweaked Linked Controller (alavancas analógicas, tubos, mecanismo de precisão, botões) mais o T1.
  - `create_rc:advanced_controller` (tipo `transmitter_upgrade`): `"BNB" / "KUK" / "ETE"` com B = tag `c:plates/brass` (2), N = `create:precision_mechanism`, K = tag `minecraft:wooden_buttons` (2, o keypad), U = `create_rc:intermediate_controller`, E = `create:electron_tube` (2), T = `create:transmitter` (a segunda antena). Os custos são uma proposta de progressão minha, a ajustar na fase 14.
- **Importação de um tier menor.** O slot de importação da tela também aceita um transmitter de um tier **menor** (um T2 importa um T1; um T3, um T1 ou um T2; nunca o mesmo tier nem um maior). `TransmitterImport.apply(destino, original)` leva cada comando que o original configurou (par, tecla escolhida, alternar, eixo com algo mexido) para o lugar que ele teria num upgrade (`ControlLayout.upgradeMap`: W vai para `face_up`, Q para `m1`...), com os ajustes que tinha; o que o original deixou como veio não muda nada, uma tecla que ele não escolheu deixa a tecla que o slot do destino já tinha, e os slots do destino que o original não mexeu ficam como estão (a importação soma, como as outras). O original só é lido. Teste: `aTransmitterImportsWhatALowerTierSetAndRefusesTheRest`.
- **Importação maior que o tier (C10)**: a lógica já existia (`ImportMapper`, `TransmitterImport`); a fase 12 acrescentou os testes que a fixam, abaixo.
- **Entrada do keypad**: sem mudança de código. Conferido que `TransmitterController` (cliente) percorre `layout.buttons()` inteiro, que no T3 inclui `key_1` a `key_40`, e lê cada uma pela tecla do binding (ignora as sem tecla); `usedKeysyms` as inclui para tirá-las dos bindings do jogo. As teclas do keypad ocupam os bits 22 a 61 da máscara (`buttonCount` 62, `MAX_BUTTONS` 63), o servidor limita a máscara por `buttonCount` e `TransmitterSignals` as envia em `Channel.BUTTON` como qualquer botão.

## Cenários

### Testes unitários (+10)

- `ControlLayoutTest` (+4): cada botão do T1 cai numa parte distinta do T2 e do T3 e nenhum se perde; T2 para T3 é identidade nos 16 botões e 6 eixos; subir T1 para T3 direto é igual a passar pelo T2; os padrões novos dos slots carregados não colidem entre si e um padrão que colide com uma tecla escolhida é abandonado.
- `ControlSignalsTest` (+1): as teclas do keypad ocupam os bits depois dos 22 do corpo, sobrevivem ao limite do servidor no T3 e são cortadas num tier sem keypad.
- `ImportMapperTest` (+5): Tweaked inteiro (15 botões e 10 direções) cabe todo no T2 e no T3 sem dois no mesmo slot; Tweaked inteiro no T1 coloca 12 e lista os 13 que não couberam; Typewriter de 62 teclas enche os 22 botões do corpo e depois as 40 do keypad; a tecla que é a padrão de um botão do corpo vai para ele primeiro; com 65 teclas as 3 últimas são reportadas.

O que depende de `ItemStack`, como a regra de `TransmitterBindings.upgraded` com teclas, não roda no source set `test` (sem classes do Minecraft); está nos GameTests.

### GameTests (`TransmitterUpgradeTests`)

1. `theUpgradeRecipesKeepTheBindingsAndThePairing`: monta a grade de cada receita pelo `RecipeManager` e chama `matches` e `assemble` com um `CraftingInput`. T1 com ligação ao RCU, nome, par em `w`, par e tecla F em `q`, alternância em `e` e par no stick: o T2 resultante tem o par de W em `face_up`, o de Q em `m1` com a tecla F mantida, a tecla padrão do slot novo nos não alterados, a alternância em `m2`, o stick, a ligação com o RCU e o nome; o stack de origem não muda. T2 para T3 mantém todos os slots (par e tecla) e deixa o keypad vazio. T1 em branco sobe para T2 em branco, sem componentes.
2. `theUpgradeRecipeSurvivesTheNetworkRoundTrip`: o stream codec do serializer codifica e decodifica as duas receitas (resultado e formato mantidos).
3. `aTypewriterWithSixtyTwoKeysFitsTheT3AndOneWithMoreReportsTheRest`: 62 entradas enchem o T3 inteiro (a de Backspace vai para Select e mantém a tecla; nenhum botão sobra livre; todas as teclas mantidas); 65 reportam 3; no T1 entram 8 e 54 são listadas.
4. `aWholeTweakedControllerFitsTheT2AndTheT1ListsWhatDidNot`: só com o Tweaked carregado. As 25 entradas entram todas no T2 (todos os slots ficam preenchidos exceto M2, que o Tweaked não tem), o original não muda; no T1 entram 12 e 13 são listadas.
5. `aKeypadKeyRoutesToItsReceiverThroughTheButtonChannel`: T3 levantado e ligado ao RCU; `key_40` (bit 61) com um par chega 15 ao receptor e solta para 0; `key_1` em outro par não aciona o receptor do primeiro.

## Não exercitados

- Tudo no cliente: leitura real das teclas do keypad, o keypad deslizando, o HUD e a telinha de sinal.
- A receita na mesa de crafting de verdade (shift-click, livro de receitas, JEI/EMI) e a Mechanical Crafter.
- O balanço dos custos das receitas em jogo.

## Limitações conhecidas

- A receita de subida exige o transmissor do tier imediatamente anterior; não há receita T1 para T3 direto (o `upgraded` aceita, a receita não existe).
- O Tweaked tem 25 comandos e o T2 28 slots: o M2 fica vazio numa importação completa do Tweaked.

## Como reproduzir

```
$env:GRADLE_USER_HOME = "$PWD\.gradle-create_rc"
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
.\gradlew.bat runGameTest -Pintegrations=tweaked,curios,ftbchunks
```

## Para validar em jogo

1. Na mesa de crafting, subir um T1 já ligado e configurado para T2 e depois T3: ligação ao RCU, frequências, teclas escolhidas e alternâncias devem continuar; os botões do T1 devem aparecer nas posições do mapa de D2.
2. Importar um Tweaked inteiro no T2 e uma Typewriter grande no T3; conferir o relatório do que não coube.
3. No T3, dar uma tecla a um botão do keypad na tela de configuração (ou importar uma Typewriter) e apertá-la com o controle levantado: o receptor deve responder.

## Visual

Só compila (`compileJava`, `test`); nada foi visto no cliente. Detalhes comuns aos três tiers estão na seção Visual de `VALIDACAO-FASE-11.md`.

- **HUD do FPV.** `client/transmitter/TransmitterHud` usa o mesmo renderer para os três tiers, então o T2 e o T3 aparecem com suas peças: dois sticks, gatilhos entrando no corpo com o valor, chaves virando, pás (T3) e cliques L3/R3 afundando os sticks. No T3, o keypad abre no HUD (as abas giram para os lados) enquanto alguma tecla dele está apertada e fecha 2,5 s depois da última; o desenho encolhe 25% aberto para não chegar aos cantos. As teclas do keypad acendem no lugar.
- **Telinha de sinal.** `TransmitterControls.screen` pinta a tela 4×2 da tampa com texels da textura `_bound`: fundo e de 0 a 4 barras (alturas 1, 1, 2, 2), seguindo `FpvHud.antennaBars()`. Vale para o jogador local com FPV aberto, no peito, na primeira pessoa e no HUD; para outros jogadores e sem FPV, a tela fica como a textura (acesa em uso).
- **Tela de configuração.** O T3 ganha a aba Teclado com as 40 teclas; na aba, a prévia mostra o keypad aberto.

### Conferir no jogo
- Gatilhos, pás e cliques dos sticks no T2 e no T3, em primeira e terceira pessoa e no HUD.
- O keypad abrindo e fechando no HUD e as teclas acesas.
- As barras da tampa caindo ao se afastar até a zona de degradação.
