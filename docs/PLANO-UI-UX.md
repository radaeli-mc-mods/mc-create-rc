# Retrabalho de UI/UX do Create: RC

## Contexto

As telas do mod cresceram uma de cada vez e hoje não formam um sistema. Os dois prints mostram falhas de base:

- **X escondido:** a `ScrollView` da R-UI só reserva espaço para a barra no tema Workshop (`ScrollView.java:61`). Nos outros temas a barra fica com os 8 px da direita e engole o clique (`hitTest`, `ScrollView.java:144`). O X das linhas ocupa exatamente esses 8 px (`TransmitterConfigScreen.java:619`). O editor de HUD contorna isso com 6 px na mão, e ainda perde 2 px do botão de restaurar.
- **Dois passos para os upgrades:** a home do RCU é uma `UiScreen` sem slots reais; os slots ficam em outra tela, com outro visual, desenhada à mão. A R-UI não tem tela de container, por isso a separação nasceu.

O que mais a auditoria achou:

| Onde | Problema |
|---|---|
| RCU | 4 telas (home, upgrades, acesso, saída) para 2 slots, 1 escolha, 1 liga/desliga e 1 lista |
| Config do transmissor | 266 px de altura fixa: não cabe em 1280x720 com GUI 3 (240 px). "T" e "x" de 8 a 10 px, desenhados à mão. Resultado mostrado duas vezes (toast e linha "Último") |
| Vincular link | Mesma informação na tooltip e na linha de status |
| Visual | Faixa lateral (já removida do FBI), paleta duplicada em `RcuTheme` e `TransmitterUi`, e uma terceira cópia em `RcuUpgradesScreen` |
| Textos | Termos internos ("Sublevel", "Estático", "sessão", "#id"), CAIXA ALTA, "Revogar", "+ Add", dicas permanentes longas |
| R-UI | Fixada na 0.14.0 (arquivo 10183180); a última publicada é a 0.14.1 (10266454) |

**Decisões suas:** corrigir na lib (0.15.0); estrutura do FBI com as cores ardósia e cobre do RC; tirar os dois modelos 3D das telas; sliders nos analógicos; fluxo de teclas mais claro; arrastar a frequência inteira para outra tecla. As telas de referência são os dois previews desta conversa (o segundo vale para o transmissor).

## Regras de tela (do guia visual do FBI, §12)

1. Moldura de 1 px nos quatro lados, cantos retos, sem faixa lateral. Cabeçalho com soquete de status e título; estado à direita.
2. Linhas com rótulo apagado à esquerda e valor à direita. Seções separadas por `Divider`.
3. Cor só com função. Ajuda só em tooltip ou `InfoBox`.
4. Tudo aplica na hora, sem Salvar. Ação destrutiva pede segundo clique.
5. **Item se mexe na primeira tela**, com slot real e inventário embaixo. Navegar para outra tela só para criar ou importar algo.
6. Nenhuma ação importante só no clique direito ou em alvo menor que 12 px.
7. Toda tela cabe em 320x240.

## Telas novas

**RCU: uma tela só** (substitui as quatro)

```
 Jogadores            ● Unidade de Controle Remoto     Em uso
 (só no modo          [▣] Antena Ender              Ilimitado
  Compartilhado)          Alcance no FPV e na pilotagem
 [nome      ] [+]     [▣] Módulo GPS
 Fulano       [x]         Bússola, coordenadas e distância
 Beltrano     [x]     ----------------------------------------
                      Acesso                ‹ Compartilhado ›
                      Redstone ao pilotar              [ on ]
                      ----------------------------------------
                      Inventário 9x3 + hotbar
```

- Slots vanilla de verdade: clicar tira o item, Shift+clique manda para o inventário, Q joga fora, JEI enxerga.
- Quem não é dono abre a mesma tela com slots travados e valores sem setas; a tooltip diz que só o dono altera.
- A placa "Jogadores" aparece à esquerda só no modo Compartilhado; a direita fica livre para o JEI.
- Saem: a prévia 3D girando, o "2 / 2 instalados", o id curto e os botões "Gerenciar", "Configurar acesso" e "Saída".

**Transmissor: botões**

```
 ● Transmissor RC T1            [Copiar de…] [Buscar links]
 [Botões] [Analógico]
 ⠿ W        [ W ] [▣][▣] | W
 ⠿ A        [ A ] [▣][▣] | Envia Grama + Redstone
 ⠿ Q novo   [ Q ] [▣][▣] | Ao apertar     ‹ Segurar ›
 ⠿ Shift    [ — ] [ ][ ] | [Trocar sinal com…]
                         | [Limpar sinal] [Tirar tecla]
        Arraste um sinal para outra tecla
 Inventário 9x3 + hotbar
```

- **Trocar sinais:** arrastar pela alça, pelo nome ou pelo próprio par leva a frequência inteira. Soltar sobre outra tecla troca as duas; sobre uma vazia, move. Parar sobre uma aba no meio do arraste abre essa aba, então dá para levar de um botão para o analógico. "Trocar sinal com…" faz o mesmo em dois cliques.
- **Buscar links** marca com "novo" o que acabou de entrar, até você mexer na linha. A marca vem da diferença entre os `View` antes e depois.
- **Teclas:** um clique na caixa já captura, com a instrução na faixa de aviso. Hoje uma tecla repetida some do outro comando em silêncio; passa a avisar: "Espaço agora é de W. Shift ficou sem tecla". (O segundo preview mostra isso errado, como se as duas agissem juntas; vale o texto daqui.)
- "Limpar sinal" e "Tirar tecla" ficam separados. Hoje o "x" apaga o sinal, a alternância e a tecla de uma vez.
- Shift+clique num item do inventário preenche a tecla selecionada.
- **Copiar de…** abre um `Modal` com os controles compatíveis que você já carrega; um clique copia. O que não couber é listado ali.
- Saem o modelo 3D e a linha "Último". A área da lista tem 104 px na menor janela e cresce com a altura.

**Transmissor: analógicos**

```
 [Botões] [Esquerdo] [Direito] [Gatilhos]
            ↑ [▣][▣]        | [Os dois] [↔] [↕]
              [ W ]         | Mover com       ‹ Mouse ›
 ← [▣][▣]  ( teste )  [▣][▣] → | Sensibilidade         5
   [ A ]              [ D ] | ----o-----
            ↓ [▣][▣]        | Zona morta            2
              [ S ]         | --o-------
                            | Volta ao centro    [ on ]
                            | Espera            0,1 s
```

- Uma aba por analógico, com cada direção no seu lugar, em vez de uma lista de eixos "horizontal (+)".
- `Slider` para sensibilidade (1 a 10), zona morta (0 a 10) e espera (0 a 2 s). A zona morta só aparece com mouse ou gamepad, e a espera só com "Volta ao centro" ligado, porque fora disso não têm efeito.
- "Os dois" ajusta os dois eixos juntos (dois `SetAxis`); ↔ e ↕ ajustam um só e mostram o curso (±15, 0 a 15, -15 a 0) e o eixo específico do gamepad, que são ajustes raros. Se os eixos diferirem, "Os dois" mostra "Diferente" em vez de escolher um.
- O quadrado central é um teste ao vivo com o próprio `AxisDriver`: segurar um lado mostra o sinal subindo e voltando com os ajustes atuais.
- O slider envia ao soltar, não a cada pixel.

**Vincular link:** fica o desenho clicável; sai a linha de status, a tooltip passa a ser a única fonte.
**Editor de HUD:** mesma estrutura; a ajuda de 5 linhas vira `InfoBox` no título e some a reserva manual da barra.

## Textos

Reescrever `en_us.json` e `pt_br.json` juntos: telas, tooltips, mensagens e motivos de encerramento. Ficam fora os comandos de diagnóstico (menos os `command.create_rc.access.*` que as telas exibem) e as siglas da telemetria do HUD.

Regras: falar do que o jogador vê e faz; uma frase; sem caixa alta; erro diz o que fazer; um termo por conceito.

| Hoje | Passa a ser |
|---|---|
| Sublevel / Estático | Veículo / Fixo |
| sessão, sessões encerradas | conexão, "%s desconectado(s)" |
| pareado, bound, linked | vinculado / linked |
| Revogar, Confirmar? | Remover, Confirmar remoção |
| Acesso negado a este RCU | Peça acesso ao dono deste RCU |
| Controller bound to RCU ab12 | Controle vinculado a este RCU (id só com F3+H) |
| Ligada, o RCU dá força total em todos os lados enquanto uma sessão… | Emite sinal 15 em todos os lados enquanto alguém pilota |
| Descobrir | Buscar links |

## Execução

**0. Base.** Branch `feat/ui-rework`, a partir do commit da remodelagem do T1/T2.

**1. R-UI 0.15.0** (`../r-ui-lib`, código comum para NeoForge e Forge)
- `ScrollView`: quando o conteúdo passa da altura, reservar `metrics().scrollbarHitWidth()` em todos os temas. Conferir `HorizontalScrollView`.
- `UiContainerScreen<M>` sobre `AbstractContainerScreen`: extrair de `UiScreen` o roteamento de entrada, foco, tooltip, modal e toasts para um host comum às duas.
- `RedstoneLinkFrequencySlots`: arrastar o par inteiro entre dois pares da mesma tela, com destaque do destino e callback `(origem, destino)`; hoje o clique num slot cheio não faz nada, então não há conflito.
- Shift+clique do inventário: a tela pode indicar qual par recebe. Hoje só funciona quando há um único par na tela.
- `MenuSlots`: pinta os slots do menu com o tema. `Slot.x/y` são `final`, então o menu continua dono das posições.
- `UiLayoutAudit`: percorre a árvore e acusa controle coberto, fora do pai ou da janela, e texto cortado sem tooltip.
- Casos novos em `UiValidation`, layout do playground da categoria Scroll, `docs/` e changelog. As páginas em `mod-docs` seguem a skill `mod-docs-sync`.

**2. Fundação no RC**
- `client/ui/RcTheme` (paleta única; substitui `RcuTheme` e a paleta de `TransmitterUi`) e `client/ui/RcPanel` (cabeçalho, seção e linha montados com `Panel`, `Row`, `Label`, `Divider`, `Stepper`, `Toggle`).
- `build.gradle`: propriedade opcional `-Pr_ui_lib_jar=<caminho>` para testar a 0.15.0 antes de publicada.

**3. RCU**
- `RcuUpgradesMenu` vira `RcuMenu`: abre no clique direito para qualquer jogador, com o `Snapshot` nos dados de abertura. `mayPlace`, `mayPickup` e `canTakeItemForPickAll` consultam `RcuUpgradeService.mayChange` no servidor a cada clique.
- Posições em `rcu/RcuScreenLayout` (puro, usado pelo menu e pela tela).
- `RcuAccessService.openScreen` passa a abrir o menu; saem `OpenHome`, `OpenUpgrades` e `Snapshot.open`. `SetMode`, `SetRedstoneOutput`, `AddAllowed` e `RevokeAllowed` ficam.
- `RcuScreen` substitui `RcuHomeScreen`, `RcuUpgradesScreen`, `RcuAccessScreen`, `RcuOutputScreen` e `RcuHeader`. Respostas viram toast.
- Efeito colateral: por ser container, a tela não abre durante o FPV (`FpvService.onContainerOpen`).

**4. Transmissor e editor de HUD.** Refazer `TransmitterConfigScreen`, dividindo as 909 linhas em abas próprias (`ButtonsTab`, `StickTab`) e detalhes; ajustar `TransmitterLearnScreen` e `HudEditorScreen`. Os pacotes `ConfigPayloads` não mudam: `Swap` já aceita qualquer par de comandos, inclusive botão com analógico. O agrupamento de eixos em analógicos e a regra "Diferente" ficam num tipo puro em `transmitter/control`, com teste JUnit.

**5. Textos.** Os dois idiomas de uma vez, com as chaves órfãs removidas.

**6. Travas contra repetição**
- `UiConventionsTest` (JUnit, no CI): telas em `client` não usam `GuiGraphics.fill/drawString` nem cor ARGB fora de `RcTheme`; exceções nomeadas para `SchematicPainter` e o HUD.
- `AssetsTest`: termos internos proibidos nos textos de jogador e nenhuma chave de tela órfã.
- `RcuScreenLayoutTest`: slots e linhas não se sobrepõem e cabem em 240 px.
- `VisualReview` ganha a peça `screens`: cada tela em 320x240, 427x240 e 480x270, nos dois idiomas, com `UiLayoutAudit` falhando a execução. Abre janela, então roda local, não no CI.
- Seção "Telas" em `docs/GUIA-VISUAL.md`; `CLAUDE.md` e `VALIDACAO-AJUSTE-A2`, `A3`, `A5` atualizados.

**7. Publicação.** Você publica a R-UI 0.15.0 no CurseForge; aí eu troco o pin (coordenada e sha1) e `r_ui_lib_version_range=[0.15.0,)`. Até lá a branch não vai para `main`, que gera release.

**Atualização de 26/12/2026.** O trabalho segue com a 0.15.0 local (jar em `libs/`, fora do Git) e o mod já exige `[0.15.0,)`. Resta trocar a fixação quando a versão estiver no CurseForge.

## Verificação

- Lib: `runClient -PuiValidation` em NeoForge e Forge, e `buildAll`.
- Mod: `gradlew test`, `gradlew build` com as flags do CI, `verifyPinnedDependencies`.
- `runGameTest`, com e sem `-Pintegrations=tweaked,curios,ftbchunks`. Adaptar `RcuUpgradeTests` e `GpsTests`; casos novos: estranho abre a tela e não tira nem põe item (clique, Shift, tecla numérica, Q, duplo clique), e dono que perde a permissão com a tela aberta.
- `compare_in_game.py screens`: revisar as capturas, comparando com os dois prints.
- No jogo, por você: tirar e pôr antena e GPS na primeira tela; limpar uma linha com a lista rolando; buscar links e reorganizar arrastando, inclusive de um botão para o analógico; comparar o quadrado de teste com a pilotagem real; mudar o acesso com um segundo jogador (`client2`).

## Fora deste plano

O FBI chama de 0.14.1 o arquivo 10183180 (`gradle.properties:43`), que na verdade é a 0.14.0. Vale corrigir lá, à parte.
