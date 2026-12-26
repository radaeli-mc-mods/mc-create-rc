# Validação do ajuste A2 — transmitter: vincular, configurar e aprender um link

> **Atualizado em 2026-12-25.** A tela de configuração descrita aqui (abas, linhas, prévia 3D, linha "último relatório") foi refeita; vale [VALIDACAO-UI-UX.md](VALIDACAO-UI-UX.md).

**Estado:** implementado — aguardando validação em jogo. O cliente do jogo **não** foi executado: a tela de escolha, a tela de configuração nova, os toasts e o arraste do JEI não foram vistos.
**Data:** 2026-12-11
**Plano:** [PLANO-AJUSTES-POS-FASE-12.md](PLANO-AJUSTES-POS-FASE-12.md), fase A2 (itens 5, 6 e 7)

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.14.0
- GameTests em servidor de teste sem interface (`runGameTest`), jogadores `FakePlayer`

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build verifyPinnedDependencies --no-daemon --no-parallel` | BUILD SUCCESSFUL; 304 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 108 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 108 required tests passed" |

## O que mudou

**Clique de vínculo (item 5).** `PairingHandler` cancela o evento com `setCanceled(true)` e `setCancellationResult(SUCCESS)`. Só negar o uso do bloco e do item deixava a interação terminar como `PASS`, e o cliente seguia para `Item.use`, onde o transmitter com shift abria a configuração. O mesmo conserto vale para o clique da câmera (`CameraLinkHandler`) e o da máquina de escrever do import (`TransmitterImport`), que tinham o mesmo padrão.

**Aprender um link (item 7).** Não há mais modo. Com o transmitter na mão, um clique direito num Redstone Link é tomado nos dois lados por `TransmitterLearn.onRightClickBlock`, registrado com prioridade `HIGHEST` para rodar antes do `LinkHandler` do Create (que trocaria a frequência do link pelo item segurado). O servidor lê o par do link e manda `ConfigPayloads.LearnOffer`; o cliente abre `TransmitterLearnScreen`: o par no topo, o esquema do tier, e cada botão, gatilho e direção de stick clicável. O hover mostra o nome do controle, o par que ele já manda e, se for outro, o aviso de substituição. O clique manda `ConfigPayloads.Learn`; o servidor valida de novo (transmitter na mesma mão, slot do tier, alcance de interação, link com frequência), grava na pilha da mão, toca o som de vínculo e responde na action bar. Esc fecha sem gravar. Saíram `TransmitterLearnMode`, `LearnRules` (e o teste), `ConfigPayloads.LearnMode`, a gravação por tecla em `TransmitterController`, o botão de learn, a dica da HUD e as coordenadas. A tecla de configurar (`I`) só abre o remapeamento do transmitter vestido.

**Esquema plano (tarefa 3).** `transmitter/TransmitterSchematic` (regra pura) descreve cada tier visto de frente no plano x/z do modelo: peças desenhadas (corpo, bochechas, mastro, braços do teclado do T3) e zonas clicáveis, uma por slot da `ControlLayout`. O stick vira uma grade 3x3 com as quatro direções nas bordas e o clique (l3/r3) no centro. `slotAt` procura a zona que contém o ponto e, fora delas, a mais próxima dentro de 0,45 px. `TransmitterSchematicTest` confere que cada slot tem exatamente uma zona, que zonas não se sobrepõem, as direções dos sticks e que as caixas batem com os cubos dos `.bbmodel` de cada tier. O desenho fica em `client/transmitter/SchematicPainter`, pronto para a HUD de A4.

**Tela de configuração na R-UI 0.14.0 (tarefa 5).** A fixação foi para o artefato da 0.14.0 (`curse.maven:r-ui-lib-1731287:10183180`, sha1 conferido baixando o jar) e `r_ui_lib_version_range` para `[0.14.0,)`. `TransmitterConfigScreen` é um `UiScreen` que não pausa o jogo: abas Botões / Teclado (T3) / Eixos; uma linha por controle com nome (arrastar troca dois controles), tecla, `RedstoneLinkFrequencySlots`, alternância e limpar; prévia 3D; ajustes do eixo selecionado em `Stepper`s; e o `InventoryGrid` do jogador como seletor. Cada mudança é um pedido ao servidor; o item de frequência é só referência (cópia de 1), nada sai do inventário. O import é um `ItemSlot` preenchido pelo seletor; o servidor importa do slot de inventário indicado, sem mudar o original. O `TransmitterConfigMenu` e o seu `MenuType` saíram: a tela abre por `ConfigPayloads.View` com o snapshot das bindings, e cada edição responde com outro `View`.

**Relatórios (item 6).** Import e descoberta viram `Toast` da R-UI. O `Toast` da 0.14.0 não tem hover, então os detalhes (o que ficou de fora do import) ficam na tooltip de uma linha "último relatório" acima do inventário, numa faixa só dela.

## Bind que não persistia (tarefa 4)

O caminho de gravação comum (`TransmitterBindings.store` sobre a pilha onde ela está) não tem o defeito: o GameTest `aLearnedPairIsWrittenToTheHandAndSurvivesTheConfiguration` grava por `TransmitterLearn.learn`, lê o componente, abre a configuração, edita outro controle, fecha e lê de novo, e o par está lá. `theWornConfigurationEditsTheWornStack` faz o mesmo com o transmitter vestido.

A causa não foi reproduzida num GameTest contra o código antigo antes de ele sair. As duas causas mais prováveis estavam no fluxo removido, não no caminho comum:

- o `TransmitterConfigMenu` editava a pilha com o menu aberto, mas os slots do menu não incluíam armadura nem mão secundária, então a mudança no transmitter vestido (o caso do learn antigo, que levantava o transmitter vestido) não era sincronizada para o cliente enquanto o menu existia e podia ser sobrescrita pelo estado do cliente;
- o clique no link era cancelado no cliente, mas no servidor o `LinkHandler` do Create podia trocar a frequência do link pelo item segurado antes de o par ser lido.

O fluxo novo não tem menu (a pilha é editada no lugar e as bindings vão no `View`) e toma o clique antes do Create nos dois lados. Os dois testes ficam como regressão.

## Cenários (GameTest)

| Teste | O que cobre |
|---|---|
| `aLearnedPairIsWrittenToTheHandAndSurvivesTheConfiguration` | Clique num link com o T2 na mão: cancelado com `SUCCESS`, link com a mesma frequência, nada gravado só pelo clique; learn grava em face down na mesma pilha; abrir, editar m1, fechar; os dois pares estão lá e nenhum item de frequência entrou no inventário |
| `theWornConfigurationEditsTheWornStack` | Configuração do T1 vestido: frequência e tecla gravadas na pilha do peito; edição depois de fechar é ignorada |
| `aLearnIsRefusedWithoutTransmitterSlotReachOrLink` | Mão vazia, link sem frequência, slot que o T1 não tem, posição sem link, fora de alcance; de volta ao alcance grava |
| `pairingATransmitterTakesTheClickAndOpensNothing` | Shift + clique no RCU com cada um dos três transmitters: cancelado com `SUCCESS`, vinculado, nenhuma configuração aberta |

`RcuPairingTests` passou a conferir também o cancelamento com `SUCCESS` para o Linked Controller. `GogglesTests` e `CameraTests` continuam conferindo `getUseBlock() == FALSE`, que o NeoForge também marca ao cancelar.

## Limitações conhecidas

- O Tweaked Controller não tem GameTest de vínculo; o conserto é o mesmo evento do `PairingHandler`, que não olha o tipo do item.
- O learn não funciona por um Redstone Link num sublevel fora de alcance de interação, de propósito: vale o mesmo alcance do clique.
- A tela de escolha não mostra o mastro e as antenas como clicáveis: não são controles.

## Para validar em jogo

1. Shift + clique direito no RCU com Linked Controller, Tweaked Controller, óculos e os três transmitters: vincula e não abre tela.
2. Com o transmitter na mão, clique direito num Redstone Link sintonizado: a frequência do link não muda e abre a tela de escolha com o par no topo e o esquema do tier.
3. Passar o mouse nos controles: nome, par atual e aviso de substituição; nas direções dos sticks, a direção certa (cima, baixo, esquerda, direita).
4. Clicar num controle: som, mensagem na action bar, tela fecha. Vestir, abrir com `I`: o par está no controle escolhido. Esc na tela de escolha não grava.
5. Clicar num link sem frequência: mensagem "sem frequência", nada abre. Andar livremente com o transmitter na mão entre um link e outro.
6. Na configuração: arrastar itens do inventário e do JEI para os slots vermelho e azul; shift-click; limpar; trocar tecla; arrastar nomes para trocar dois controles; ajustar um eixo.
7. Import: colocar um Linked Controller configurado no slot de import pelo seletor; o toast aparece, o controlador original continua igual, o "último relatório" mostra o que ficou de fora. Descoberta perto de receivers: toast com a contagem.
8. Conferir que nenhum texto se sobrepõe nas três abas, nos dois idiomas, com e sem o JEI.
9. Na tela de escolha, cada controle com tecla mostra o rótulo dela (teclado e mouse; setas com "M" num eixo no mouse), e a tooltip e a linha de status mostram "nome - input" (ex.: "RB - Space"). Conferir nos três tiers em tela cheia e com escala de GUI 3 ou 4; nos T2 e T3 os analógicos ficam um pouco acima, afastados do D-pad e dos botões.
