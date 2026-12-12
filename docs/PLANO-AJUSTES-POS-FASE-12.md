# Plano de ajustes pós-fase 12 — Create: RC

**Data:** 2026-12-11
**Status:** A1 a A4 implementadas, aguardando validação em jogo ([VALIDACAO-AJUSTE-A1.md](VALIDACAO-AJUSTE-A1.md), [VALIDACAO-AJUSTE-A2.md](VALIDACAO-AJUSTE-A2.md), [VALIDACAO-AJUSTE-A3.md](VALIDACAO-AJUSTE-A3.md), [VALIDACAO-AJUSTE-A4.md](VALIDACAO-AJUSTE-A4.md)). A5 não começou. Decisões D1 a D5 fechadas (ver o fim do documento).
**Origem:** 11 pontos levantados em teste em jogo após as fases 10 a 12, mais as recomendações de carregamento da análise "Sublevel chunk loading and simulation distance"
**Relação com o plano principal:** estas fases (A1 a A5) entram antes de profiling (13) e release (14) do [plano de implementação](PLANO-IMPLEMENTACAO.md). Cada uma fecha com o seu `docs/VALIDACAO-AJUSTE-A<N>.md`.

## Visão geral

| Fase | Tema | Itens | Depende de |
|---|---|---|---|
| A1 | Sinal do FPV e carregamento por alcance | 1, 2, D1 | — |
| A2 | Transmitter: vincular, configurar e aprender um link | 5, 6, 7 | R-UI 0.14.0 |
| A3 | Tela do RCU: home de resumo | 3 | — |
| A4 | Visual do equipamento e HUD dos controles | 9, 8, 10, 11 | A2 (esquema dos controles) |
| A5 | Tooltips de todos os itens | 4 | A2, A3 (descrevem os fluxos novos) |

A1, A2 e A3 não mexem nos mesmos arquivos e podem andar em paralelo. A4 usa o esquema de controles que nasce em A2. A5 vem por último porque as tooltips descrevem os fluxos de A2 e A3.

---

## Fase A1 — Sinal do FPV e carregamento por alcance (itens 1, 2 e D1)

### Estado atual

- Abrir o FPV fora do alcance é recusado (`FpvService.open`, `Outcome.OUT_OF_RANGE`, "Out of range of the installation's antenna").
- Sair do alcance interrompe a sessão (`InterruptCause.OUT_OF_RANGE`), e a janela de reconexão (`SessionManager.RECONNECT_WINDOW_TICKS = 100`, 5 s) a fecha.
- A degradação só começa nos últimos 15% do alcance (`degradationZone = 0.15` em `RangeSettings.DEFAULTS` e em `LoadingConfig`). A interferência do `FpvHud.drawInterference` vai de zero ao máximo nesse trecho curto, por isso a passagem forte → fraco → perdido parece instantânea.
- Carregamento (da análise de chunk loading): cada sessão aberta, de piloto ou FPV, segura uma referência ao sublevel (ticket de região vanilla + force ticket do Sable). Há três casos em que o veículo fica carregado sem precisar:
  1. **Piloto sem alcance.** A sessão de piloto não olha o alcance: com o controle ou o transmitter em uso, o veículo fica carregado mesmo sem FPV e longe demais para receber sinal.
  2. **FPV num veículo descarregado.** O alcance não é checado antes de carregar, porque a posição não é conhecida em memória. O veículo carrega, a sessão descobre que está fora, interrompe e solta alguns segundos depois. O Sable salva a posição do sublevel, então dá para checar antes.
  3. **Estática indefinida.** Com a tarefa 1 abaixo, uma sessão sem sinal ficaria aberta para sempre e, com ela, a referência de carregamento.

### Tarefas

1. **Perda de sinal não fecha a sessão (item 1).**
   - Uma interrupção `OUT_OF_RANGE` deixa de expirar: `SessionManager.isExpired` isenta essa causa da janela de reconexão. As outras causas mantêm a janela atual.
   - `FpvService.open` não recusa mais por alcance: a sessão abre e, se o link não alcança, vai direto para `INTERRUPTED/OUT_OF_RANGE`. As recusas `NO_CAMERA` e de permissão continuam.
   - `tryReconnect` retoma quando o alcance volta, sem limite de tempo.
   - A perda de alcance não conta no `FailureBudget`, porque não é falha do stream.
2. **Tela de estática.**
   - Novo valor `FpvSignal.SIGNAL_LOST`, mapeado de `INTERRUPTED/OUT_OF_RANGE`, com `coversView() == true`.
   - O `FpvHud` desenha estática cheia animada com a placa "NO SIGNAL" e a saída pela tecla do FPV. A linha vermelha "Out of the antenna's range" sob a placa sai; a informação passa para a própria placa.
   - Os textos de recusa por alcance (`message.create_rc.session.out_of_range`) saem dos dois idiomas se não tiverem outro uso.
3. **Degradação a partir de 30% (item 2).**
   - `degradationZone` padrão passa a `0.30` em `RangeSettings.DEFAULTS` e no `LoadingConfig`. Configs já geradas (`runs/*/config/create_rc-server.toml`) mantêm 0.15: atualizar as de desenvolvimento e registrar no changelog.
   - A interferência deixa de ser linear: estática leve desde o início da zona, crescendo até cobrir quase toda a imagem perto do limite, e estática cheia além dele. A curva vira regra pura (junto de `LinkQuality` ou em `range/SignalNoise`) com teste unitário.
   - Barras e rótulo seguem a mesma zona: 4 barras fora dela, 3 → 1 dentro, e o aviso "WEAK SIGNAL" a partir da metade da zona, em vez de piscar desde o primeiro bloco.
4. **Sem sinal, sem carregamento (D1, caso 3).** Enquanto `OUT_OF_RANGE`, a sessão FPV solta a sua referência de carregamento depois do período de graça do `LoadingService` (`gracePeriodTicks`). A sessão continua aberta na estática. Ao voltar ao alcance, passa por `LOADING` como qualquer reconexão, e o jogador vê a estática até o veículo ativar.
5. **Checar o alcance antes de carregar (D1, caso 2).** Com o veículo descarregado, o alcance é avaliado pela última posição que o Sable salvou do sublevel. Fora do alcance, a sessão FPV abre direto em `SIGNAL_LOST` sem pedir carregamento. Dentro, segue o fluxo atual (`LOADING`). Ponto de leitura dessa posição: o mesmo que o `SublevelLoader` já usa para achar o veículo.
6. **Piloto só carrega o que alcança (D1, caso 1).** A sessão de piloto passa a segurar a referência de carregamento só enquanto os inputs alcançam a instalação: o alcance nativo do Create, ou a extensão da antena com FPV ativo (`ReachRules.routes` / `transmitterRoutes`). Fora disso, a sessão de piloto continua aberta, mas solta a referência após o período de graça e a pede de novo quando volta ao alcance. Vale para Linked Controller, Tweaked Controller e transmitter.
7. **Velocidade no recarregamento.** A análise não confirmou se a velocidade do veículo volta junto quando o sublevel recarrega. Verificar em jogo; se não voltar, registrar como limitação do Sable no `DISCOVERY-TECNICO.md`.

### Saída

- Andar para fora do alcance com o FPV aberto mantém a sessão na estática por tempo indefinido; voltar ao alcance devolve a imagem sem reabrir.
- Abrir o FPV fora do alcance abre direto na estática, sem carregar o veículo.
- A estática aparece aos 70% do alcance e cresce de forma perceptível até o limite.
- Com o FPV na estática ou o controle em uso fora de alcance, `/create_rc loading` mostra a referência solta depois do período de graça.
- Testes: unitário da curva e das barras; GameTests de sessão fora de alcance que não expira, de abertura fora de alcance sem carregamento e de piloto fora de alcance soltando a referência.

---

## Fase A2 — Transmitter: vincular, configurar e aprender um link (itens 5, 6 e 7)

### Estado atual

- **Item 5.** `PairingHandler.onRightClickBlock` bloqueia o uso do bloco e do item, mas não cancela o evento. A interação termina como `PASS`, o cliente segue para `Item.use`, e `TransmitterItem.use` com shift abre a configuração.
- **Item 6.** O relatório da descoberta (`gui.create_rc.transmitter.discovered`) é desenhado em `LIST_BOTTOM + 3`, a mesma faixa do rótulo "Inventory".
- **Item 7.** O learn mode é um modo: começa por um botão da tela, levanta o transmitter vestido (`TransmitterPoses.toggle()`) e escolhe o slot pela tecla apertada. Levantado, o `TransmitterInput` drena pulo, sprint, shift e as teclas das binds, então o jogador não anda. Depois do clique no link, a HUD mostra coordenadas, e cada tecla seguinte grava de novo, porque o modo só termina ao baixar o transmitter. O bind gravado não aparece ao reabrir a tela; a causa não foi isolada.
- A tela de configuração é um `AbstractContainerScreen` com os slots de frequência desenhados à mão, por isso o JEI não arrasta para eles.
- A R-UI 0.14.0 (já em `main`) tem `RedstoneLinkFrequencySlots`: o par vermelho/azul do Redstone Link, preenchido por arraste ou clique a partir de um `InventoryGrid`, por shift-click e por arraste do JEI, dentro de um `UiScreen`. O create-rc está fixado numa versão anterior.

### Tarefas

1. **Clique de vínculo não abre a tela (item 5).** No `PairingHandler`, quando o clique é um vínculo, cancelar o evento com `setCanceled(true)` e `setCancellationResult(SUCCESS)` nos dois lados, para que `Item.use` não rode. Conferir com Linked Controller, Tweaked Controller, goggles e os três transmitters.
2. **Aprender um link com o transmitter na mão (item 7).**
   - O jogador segura o transmitter na mão (não vestido, não levantado) e clica com o direito num Redstone Link. O clique é interceptado nos dois lados, para que o Create não troque a frequência do link pelo item segurado.
   - O servidor lê o par do link (validando alcance de interação e o bloco, como `TransmitterLearn.learn` faz hoje) e abre a tela de escolha.
   - **Tela de escolha:** o esquema do transmitter daquele tier (tarefa 3), com cada botão, gatilho e direção de eixo clicável. O par do link aparece no topo com os itens de frequência. Passar o mouse num controle mostra o que ele já tem; se já tiver um par, a tela avisa que será substituído. Um clique grava o par naquele controle da pilha da mão, toca o som de vínculo e fecha a tela. Esc fecha sem gravar.
   - Nada de modo: o jogador anda livremente, e cada clique num link é um vínculo completo.
   - O que sai: `TransmitterLearnMode`, `LearnRules`, `ConfigPayloads.LearnMode`, a gravação por tecla em `TransmitterController.learn`, o botão de learn da tela de configuração, a dica de learn na `TransmitterHud` e as coordenadas.
   - A tecla de configurar (`K`) fica só para o fluxo de remapeamento que já existe.
3. **Esquema dos controles (base para A2 e A4).** Uma descrição plana de cada tier gerada das mesmas posições das peças (`TransmitterShape`, `TransmitterControls`), projetadas de frente: contorno do corpo, sticks, gatilhos, botões e, no T3, o teclado. Regra pura em `transmitter/` com teste que garante que todo controle da `ControlLayout` do tier tem posição no esquema; desenho em `client/transmitter`. A tela de escolha a usa com hit-test; a HUD de A4 a usa com o estado apertado.
4. **Bind que não persiste.** Antes de remover o código antigo, isolar a causa num GameTest: gravar um par por `TransmitterLearn.learn`, ler o componente `transmitter_bindings`, abrir e fechar a configuração, ler de novo. Suspeitas: a configuração trabalhar sobre uma cópia que sobrescreve a pilha ao fechar; a pilha num slot do Curios não sincronizar a mudança; o `slotRef` gravado não ser o que a tela lê. Se a causa estiver no caminho de gravação comum (e não só no learn antigo), corrigir lá. O teste fica como regressão do fluxo novo, gravando na pilha da mão.
5. **Tela de configuração com a R-UI 0.14.0.**
   - Atualizar a fixação da R-UI em `gradle/pinned-artifacts.properties` para o artefato da 0.14.0 e `r_ui_lib_version_range` para `[0.14.0,)`.
   - Migrar `TransmitterConfigScreen` de `AbstractContainerScreen` para `UiScreen`, com `InventoryGrid` como seletor de itens, como o componente espera. Os pares de frequência passam a ser `RedstoneLinkFrequencySlots`, que já trazem arraste, shift-click e JEI. Cada mudança continua sendo um pedido ao servidor (`TransmitterEdits`).
   - O slot de import vira um `ItemSlot` preenchido a partir do seletor; o servidor importa do slot de inventário indicado, sem mexer no original. Com isso o `TransmitterConfigMenu` deixa de ser necessário; a tela abre por payload com um snapshot, como o acesso do RCU.
6. **Relatórios da tela (item 6).** Import e descoberta deixam de escrever sobre a lista: o resultado vira um `Toast` da R-UI, com os detalhes no hover. Conferir que nada mais se sobrepõe.

### Saída

- Shift + clique direito no RCU com um transmitter vincula e não abre nada.
- Com o transmitter na mão, um clique num Redstone Link abre o esquema, um clique num botão grava, e reabrir a configuração mostra o par no lugar certo.
- A tecla de configurar só abre o remapeamento.
- Itens do inventário e do JEI arrastam para os slots de frequência; nenhum texto se sobrepõe.

---

## Fase A3 — Tela do RCU (item 3)

### Estado atual

O clique direito no RCU abre direto a tela de acesso (`RcuAccessScreen`, R-UI), que tem um botão para a de upgrades (`RcuUpgradesScreen`, container vanilla). A tela de acesso traz textos sem valor para o jogador ("Changes apply immediately", "ESC close"). O snapshot do servidor (`RcuAccessPayloads.Snapshot`) só carrega dados de acesso.

### Tarefas

1. **Nova home (`RcuHomeScreen`, R-UI)**, aberta pelo clique direito, em duas seções nesta ordem:
   - **Upgrades**, a seção principal. Um cartão por tipo de upgrade (`UpgradeType`): ícone do item instalado, nome e o impacto em linhas curtas. Para a antena: alcance em blocos ou "Unlimited", se cruza dimensões e onde a degradação começa. Um slot vazio mostra o efeito da ausência ("Only Create's native link range, N blocks"). Abaixo da seção, o botão "Manage upgrades".
   - **Access.** Só o modo atual (ícone + nome). Abaixo, o botão "Access settings".
2. **Pronta para novos tipos de upgrade.** Cada `UpgradeType` descreve o próprio impacto no servidor (lista de rótulo/valor com ênfase opcional), enviada no snapshot. A home monta os cartões dessa lista num `Grid` ou `Column` dentro de `ScrollView`, sem código de antena na tela. Um tipo novo é uma constante nova com a sua descrição; a home não muda.
3. **Snapshot ampliado** com os upgrades instalados e os impactos (os alcances vêm da config do servidor, que o cliente não conhece). Atualiza quando um upgrade entra ou sai com a home aberta.
4. **Telas de fluxo.** Acesso e upgrades ganham "voltar" para a home. Saem "Changes apply immediately", "ESC close" e equivalentes, nos dois idiomas. A tela de upgrades recebe o acabamento da home dentro do que um container vanilla permite.

### Saída

- O clique direito abre a home com os upgrades e o modo de acesso; cada seção leva à sua tela e volta.
- Trocar a antena com a home aberta atualiza o cartão.
- Um `UpgradeType` de teste adicionado localmente aparece na home sem mudança na tela.

---

## Fase A4 — Visual do equipamento e HUD dos controles (itens 9, 8, 10 e 11)

Os ícones planos da tarefa 1 servem de base para os indicadores da tarefa 2; a HUD da tarefa 3 usa o esquema de A2.

### Tarefas

1. **Ícones dos transmitters no inventário (item 9).**
   - Cada transmitter usa um modelo separado por contexto (loader `neoforge:separate_transforms`): na GUI, um sprite 16×16 de frente; na mão, em terceira pessoa e no corpo, o modelo 3D detalhado atual.
   - Os três sprites são limpos e se distinguem de longe pela silhueta, pelos sticks e antenas e pela cor de acento do tier. As variantes vinculado/não vinculado (`*_bound`) ganham o equivalente no sprite.
   - Conferir goggles e antenas pelo mesmo critério; redesenhar só se tiverem o mesmo problema.
2. **Indicadores de equipamento à esquerda (item 8).**
   - Ficam na HUD do jogo (a HUD vanilla, visível andando normalmente), não na HUD do FPV.
   - Camada de HUD à direita da hotbar, na altura dos slots, lado a lado, com um indicador para as goggles e outro para o transmitter, cada um com moldura no estilo da HUD e o ícone plano do item.
   - Estados: vestido e não vinculado (apagado), vestido e vinculado, em uso (transmitter levantado / FPV ativo, destacado). Sem o item vestido, o indicador não aparece.
   - Some com F1, acompanha o recolhimento da HUD (`client/hud`) quando fizer sentido e não fica por cima da HUD do FPV.
3. **HUD dos controles no FPV (item 10 e D5).**
   - O modelo 3D da `TransmitterHud.drawTransmitter` dá lugar ao esquema de A2, aceso pelo estado apertado (`TransmitterInputs`), fiel à disposição dos botões de cada tier.
   - O Linked Controller e o Tweaked Controller são redesenhados no mesmo padrão: um esquema plano da disposição real das suas teclas (os seis botões do Linked; o layout de gamepad do Tweaked, com sticks e gatilhos), no lugar do cartão atual e do nome do item.
   - Posição: o readout SPD vai para a quina inferior esquerda, sem margem além da sombra do texto, e o esquema do controle em uso fica logo acima. A altitude continua no canto inferior direito.
4. **Sons de conexão no FPV (item 11).**
   - Dois sons novos, `transmitter_connect` e `transmitter_disconnect`, tocados só para o próprio jogador quando o transmitter é levantado/abaixado com o FPV ativo. Fora do FPV a animação já dá o retorno e o som não toca.
   - O gatilho é a sessão de piloto do servidor (`TransmitterPilot`), não a tecla, para que uma subida recusada não toque "connected".
   - Os arquivos seguem o padrão dos sons atuais: sintetizados em `blockbench/generate-assets.mjs` (sintetizador WAV + ffmpeg para Vorbis), com timbre da mesma família de `pairing_bind`, `fpv_engage` e `camera_switch`; entradas em `sounds.json`, `ModSounds` e legendas nos dois idiomas.

### Saída

- No inventário, T1, T2 e T3 se distinguem num olhar; na mão e no corpo, o modelo detalhado continua.
- Vestir goggles ou transmitter mostra o indicador à esquerda, com os estados acima.
- No FPV, o esquema do controle em uso (transmitter de qualquer tier, Linked ou Tweaked) corresponde à disposição real das teclas e fica acima do SPD, no canto inferior esquerdo.
- Levantar e baixar o transmitter no FPV toca connected/disconnected.

---

## Fase A5 — Tooltips (item 4)

### Padrão (do Fly by Instruments)

O FBI usa o `ItemDescription` do Create (registrado em `client/ItemTooltips` com `TooltipModifier.REGISTRY` e `FontHelper.Palette.STANDARD_CREATE`): "Hold [Shift] for Summary", um `tooltip.summary` de uma frase e pares `tooltip.conditionN` / `tooltip.behaviourN`. As condições são curtas e padronizadas ("When placed", "When R-Clicked", "When used with a Wrench"); os comportamentos dizem o que acontece, com os termos-chave entre `_sublinhados_` para o destaque. Sem explicação de mecânica interna.

### Tarefas

1. `client/ItemTooltips` no create-rc, com o mesmo registro.
2. Textos em `en_us` e `pt_br` para Remote Control Unit, FPV Camera, FPV Goggles, os três transmitters e as quatro antenas (a Incomplete Brass Antenna fica de fora, como item intermediário). Conteúdo previsto:
   - **RCU:** o que é; ao colocar num veículo; clique direito (home do A3); shift + clique direito com controle, transmitter ou goggles (vincular).
   - **FPV Camera:** onde precisa estar (no sublevel do RCU, ou estática até 32 blocos de um RCU estático); FOV pela caixa de valor do Create.
   - **FPV Goggles:** vestir; tecla do FPV; vincular no RCU; troca de câmera.
   - **Transmitters:** vestir; levantar com a tecla; remapear (tecla de configurar ou shift + uso); clique com o direito num Redstone Link com ele na mão (A2); o que muda de um tier para outro; upgrade de tier mantendo os binds.
   - **Antenas:** instalar no slot de upgrade do RCU; alcance do tier (o número vem da config do servidor, então a tooltip fala do tier relativo ou lê o valor sincronizado; decidir na implementação).
3. A linha de vínculo que já existe (`tooltip.create_rc.pairing.*`) continua, abaixo do resumo.

### Saída

- Todo item do mod, menos o intermediário, mostra o resumo com shift, no padrão do Create, nos dois idiomas.

---

## Decisões

| Decisão | Fase | Resolução |
|---|---|---|
| D1. Carregamento | A1 | Seguir a análise de chunk loading: sessão sem sinal solta a referência após a graça; FPV checa o alcance pela posição salva antes de carregar; piloto só segura a referência enquanto alcança (tarefas A1.4 a A1.6). |
| D2. Aprender um link | A2 | Transmitter na mão, sem levantar: clique no Redstone Link → tela com o esquema para escolher o controle. A tecla de configurar fica só para o remapeamento. |
| D3. Slots de frequência e JEI | A2 | `RedstoneLinkFrequencySlots` da R-UI 0.14.0; atualizar a fixação e migrar a tela para `UiScreen`. |
| D4. Sons | A4 | Sintetizados em `blockbench/generate-assets.mjs`, como os atuais. |
| D5. Linked e Tweaked na HUD | A4 | Vão para o canto, acima do SPD, redesenhados no padrão de esquema dos transmitters. |
