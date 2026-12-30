# Arquitetura proposta e registro das POCs

Complementa `DISCOVERY-TECNICO.md`. Pacotes só são criados quando a fase correspondente precisar deles.

## Decisões (propostas, aguardando validação)

| ID | Decisão | Base |
|---|---|---|
| D01 | Sinal remoto fica fora das redes do Create e é somado na entrega, só para receptores do sublevel alvo | POC 01 |
| D02 | Hook de entrada apenas observa `receivePressed` (e Tweaked) | POC 01/06 |
| D03 | Carregamento por tickets vanilla + antecipação + force-load Sable não persistente, liberado ao fim da última sessão | POC 02 |
| D04 | RCU persiste UUID e último chunk conhecido (tracking do Sable pode ser nulo) | POC 02 |
| D05 | Servidor é autoritativo para identidade, permissão, sessão e carregamento | PRD |
| D06 | Espectadores remotos usam mini-tracker próprio, não o tracking do Sable | inspeção; POC 03 pendente |
| D07 | Câmera remota = transformação de render do sublevel × transformação local, sem Euler | PRD; POC 04 pendente |
| D08–D10 | Integrações opcionais ausentes-seguras (plugin de mixin + `ModList`) | POC 06 servidor |

## Parâmetros que dependem de profiling (fase 13)

Raio de simulação (4 propostos; 1 e 2 testados sem falha), distância FPV (8), limite de 2 sublevels/jogador e 16 global, antecipação (2 chunks), graça (5 s = 100 ticks). Picos de tick medidos vêm da geração de terreno novo (p95 até ~139 ms, máx ~523 ms a 40 m/s); mitigação possível é pré-geração por antecipação, a avaliar.

## Registro das POCs

Ambiente: Windows 11, Java 21, NeoForge 21.1.236, GameTest server ritmado a 20 TPS. Comando: `.\gradlew.bat runPocGameTest [-Pintegrations=tweaked]` (`runs/poc-gametest`, mundo apagado a cada execução). Última execução: 7 testes obrigatórios passaram (`build/poc-gametest.log`). `.\gradlew.bat build verifyPinnedDependencies` passa.

| POC | Estado | Resultado / limitação |
|---|---|---|
| 01 Roteamento de sinal | implementada — aguardando validação | Alvo isolado de vizinho e solo, sinais nativos intactos, dois pilotos, fechamento e timeout, entre dimensões. Reutilizável: `RemoteSignalRouter`. Limite: FakePlayer, sem cliente real |
| 02 Carregamento dinâmico | implementada — aguardando validação | Números em DISCOVERY seção 3. Reutilizável: `SubLevelLoader`. Limite: servidor de teste, sem jogadores reais nem restart real do servidor dedicado |
| 03 Streaming remoto | não iniciada | Desenho em DISCOVERY seção 6 |
| 04 Câmera Sable | não iniciada | idem |
| 05 Sessão integrada | não iniciada | idem; inclui FPV entre dimensões |
| 06 Tweaked Controllers | em andamento | Servidor: botões e eixos analógicos passam. Falta captura de entrada no cliente (teclado/mouse) e gamepad real, **bloqueado por falta de hardware** |

## Pendências para fechar a fase 0

1. Implementar e executar POCs 03, 04, 05 (harness de cliente `runPocClient`, screenshots e relatório).
2. Captura de entrada do ciclo original e gamepad real.
3. Investigar proteção do FTB Chunks e slot Curios (apenas leitura nesta fase).
4. Smoke de servidor dedicado: `runServer` exige aceitar o EULA; não foi aceito em nome do usuário.
5. Matriz de integrações `curios`, `ftbchunks`, `all` rodando o jogo (hoje só resolve/compila).

## Fase 1 — identidade e índice do RCU

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-1.md`). Decisões propostas, registradas para revisão:

| ID | Decisão | Base |
|---|---|---|
| F1-01 | A identidade fica no block entity (NBT `RcuId`, `Owner`, `AccessMode`) e o índice do servidor é um cache persistente em `data/create_rc_rcu_index.dat`. Sessões e tickets não são gravados. | PRD §4.4, §8.8 |
| F1-02 | Identidade é atribuída no fim do tick em que o bloco é carregado (`ServerTickEvent.Post`), nunca dentro de `onLoad`. O Sable aplica o NBT de um bloco movido depois de colocá-lo. | `SubLevelAssemblyHelper.moveBlocks`: `setBlockState` antes de `loadWithComponents` |
| F1-03 | Movimento de bloco (montagem/desmontagem) é reportado por `BlockSubLevelAssemblyListener`: `beforeMove` marca a origem, `afterMove` atualiza a localização no índice. Remoção de bloco na origem durante o movimento não destrói a identidade. | `moveBlocks`: `beforeMove` → `setBlockState(air)` → `loadWithComponents` → `afterMove` |
| F1-04 | Destruição = `Block.onRemove` com o bloco novo diferente, fora de movimento. A entrada é removida. Um RCU novo na mesma posição recebe identidade nova. | PRD §7.5 |
| F1-05 | Instalação descarregada mantém identidade. Só é invalidada quando o chunk está carregado e o bloco não existe mais (varredura a cada 20 ticks). | PRD §4.4, §8.8 |
| F1-06 | Cópia com identidade já viva no local registrado (`isRcuAt`) recebe identidade nova; o original mantém a sua. Se o original estiver descarregado, o primeiro a carregar fica com a identidade e o outro recebe nova. Limitação conhecida. | PRD §7.5 (identidade não é herdada) |
| F1-07 | Localização é `(dimensão, x, y, z)` na coordenada em que o Sable endereça o bloco (plot para sublevel), mais `sublevelId` obtido por `Sable.HELPER.getContaining`. Instalação estática tem `sublevelId = null`. | PRD §4.4; POC 02 (último chunk conhecido) |
| F1-08 | Desmontagem: o Sable 2.0.5 não expõe API pública de desmontagem nesta build. Os testes usam `SubLevelAssemblyHelper.moveBlocks` com transformação inversa, a mesma primitiva que a montagem usa. | Inspeção de `SubLevelAssemblyHelper` |
| F1-09 | Leitura de diagnóstico: `/create_rc rcu list`, `info <id>`, `at <pos>`, somente leitura, nível de permissão 2. Não é API de automação. | PRD §4.2; PLANO fase 1 |

### Contrato de merge (D06, proposta antes da fase 1)

Proposta, a confirmar: quando dois sublevels com RCUs são unificados, o servidor escolhe um RCU sobrevivente de forma aleatória e persiste essa escolha. Os demais RCUs deixam de ser instalações válidas e suas identidades antigas passam a ser **aliases** persistidos para o sobrevivente, para que vínculos anteriores redirecionem. A fase 1 não implementa merge. A fase 9 implementou o contrato (F9-04 e F9-05): o índice passou a `Version = 4`, com a lista `Aliases`; índices de versões anteriores carregam sem aliases.

### Limitações desta fase

- Não há teste de reinício real do servidor dedicado: o `runServer` exige aceitar o EULA, que não foi aceito em nome do usuário. O round-trip de persistência é coberto por GameTest.
- A varredura de integridade não julga blocos dentro de plots que não estão carregados. Se um bloco de sublevel for removido sem passar por `onRemove`, a entrada permanece até que o plot seja carregado e verificado.
- Split e merge são tratados apenas como movimento, quando o Sable os realiza pelo mesmo caminho de `moveBlocks`. A validação completa é da fase 9.
- GameTests de um mesmo lote rodam lado a lado, e `RcuScene` guarda estado estático. Cada teste tem lote próprio; a causa da falha que isso corrigiu está em `docs/VALIDACAO-FASE-1.md`.

## Fase 2 — pairing, permissões e sessões

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-2.md`). Os identificadores D01–D10 da seção de decisões do plano são distintos dos D01–D08 do registro de POCs acima; onde houver ambiguidade, usa-se "plano D0x".

| ID | Decisão | Base |
|---|---|---|
| F2-01 | Shift + botão direito no RCU é reivindicado nos dois lados, com `PlayerInteractEvent.RightClickBlock` e `setUseBlock`/`setUseItem` em `FALSE`, para que o Create não abra o menu do controller. Só o servidor grava o vínculo; o cliente apenas suprime a ação padrão. | Create `LinkedControllerItem.onItemUseFirst`; lados do evento devem tratar a mesma coisa para evitar dessincronia |
| F2-02 | O vínculo é o componente de item `create_rc:rcu_binding` (`RcuBinding`, um UUID), persistente e sincronizado. `PairingRules` decide entre criar, substituir, manter ou recusar. Só `CREATED` e `REPLACED` gravam, e os demais componentes do item não são tocados. | Plano fase 2: um único UUID de RCU por item |
| F2-03 | Plano D07: interface por comandos, `/create_rc rcu access <pos> show\|mode public\|private\|shared\|allow <nome>\|revoke <nome>`, com alcance de 6 blocos. Podem configurar o dono do RCU ou um operador (nível 2); o operador configura qualquer RCU, inclusive um sem dono registrado. A tela fica para a fase 14, junto de D10. Escolha redirecionável. | Plano D07, D10 |
| F2-04 | Lista de autorizados: gravada no block entity (`AllowedPlayers`) e espelhada na entrada do índice, que é a fonte para checagens offline. Máximo de 32 (`MAX_ALLOWED_PLAYERS`). Toda mudança passa por `RcuRegistry.applyAccess` e, no mesmo passo, fecha as sessões que o jogador deixou de poder usar (`PermissionService.reevaluate`). | Plano D03: sem controle de carregamento por RCU; revogação imediata |
| F2-05 | A autorização é avaliada para o jogador que faz o pedido, no momento do pedido. A presença do dono não importa. | Plano D01 |
| F2-06 | Sessões: `SessionState` com transições explícitas (`canMoveTo`); `CLOSED` é terminal. `close` é idempotente e registra o motivo (`CloseReason`). Sessões não são persistidas, então um reinício não restaura nenhuma. Interrupção (`InterruptCause`) abre uma janela de reconexão de 100 ticks; depois dela não há reconexão. | Plano fase 2 (estados, identificadores e cancelamento idempotente); plano fase 9 |
| F2-07 | Ordem de validação do pedido de sessão: jogador da conexão igual ao da intenção → RCU indexado → permissão → autorização externa (`level.mayInteract` por padrão, substituível por integrações) → equipamento (FPV recusado até a fase 6; pilotagem exige controller com vínculo ao RCU na mão) → limite → destino pronto. Uma recusa na reconexão encerra a sessão com o motivo correspondente: RCU destruído, acesso revogado ou equipamento removido. | Plano fase 2: validação no servidor |
| F2-08 | Timeout de 200 ticks para sessão que não conecta (`CONNECTING`, `LOADING`, `RECONNECTING`). Nada avança a sessão antes das fases 3 e 4, então as sessões abertas hoje expiram. | Plano fases 3 e 4 |
| F2-09 | Limites de sessão provisórios: 4 por jogador e por tipo, e 32 no servidor (D08, não medido). Não são os limites de carregamento da seção "Parâmetros que dependem de profiling" (2 sublevels por jogador e 16 globais). Os dois conjuntos precisam ser reconciliados antes da fase 4. | Plano D08 |
| F2-10 | Nomes para `allow`, `revoke` e `show` vêm do cache de perfis do servidor. Sem cache (servidor de GameTest), os nomes caem para o UUID curto e `allow`/`revoke` recusam o nome. | Inspeção: `MinecraftServer.getProfileCache()` é nulo no GameTest |

### Limitações desta fase

- Sem cliente real: tooltip, barra de ação e comandos não foram vistos em jogo.
- Sem seleção de câmera, sem item de óculos e sem pilotagem ou carregamento; sessões abertas expiram até as fases 3 e 4.
- Limites de sessão e cache de nomes têm comportamento validado apenas no servidor de teste. Detalhes em `docs/VALIDACAO-FASE-2.md`.

## Fase 3 — pilotagem com Linked Controller

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-3.md`). Usa o controle original do Create: nenhuma tecla nova, nenhum modelo, bloco ou textura novos (placeholders). Decisões com o mesmo formato da fase 2.

| ID | Decisão | Base |
|---|---|---|
| F3-01 | A ativação não tem tecla própria. O cliente só lê `LinkedControllerClientHandler.MODE` e o `inLectern()` do Create, e informa ao servidor `START`, `HEARTBEAT` ou `STOP` pelo payload `create_rc:pilot_activity`, a cada 10 ticks enquanto ativo. O relatório não carrega identidade: o servidor lê o controle e o RCU da mão do jogador. O modo de lectern nunca abre sessão. | Create `LinkedControllerItem` alterna o modo no cliente; o mod só observa |
| F3-02 | A entrada remota entra no ponto de recebimento do Create: um mixin com `@Inject` em `LinkedControllerServerHandler.receivePressed` (HEAD) registra a entrada no `RemoteSignalRouter` antes do tratamento nativo, que continua igual. Vale para o controle na mão e para o lectern. O lectern não chega a um piloto, porque o cliente envia `STOP` antes de qualquer pressionamento nele. Um mixin em `LinkedControllerInputPacket` foi descartado: ao carregar essa classe, o registro do Create falhava na inicialização ("Found unused register callbacks"). | POC 01 (`LinkedControllerServerHandlerMixin`); diagnóstico da fase 3 |
| F3-03 | A composição acontece no ponto de entrega: `RedstoneLinkNetworkHandler.updateNetworkOf` chama `setReceivedStrength` por receptor, e o mixin troca o valor pelo máximo entre o nativo e a entrada remota, só para receptores do sublevel alvo na mesma dimensão. Nenhum transmissor virtual entra na rede, então vizinhos não recebem sinal. | POC 01: ponto único de entrega; transmissor virtual vazaria para vizinhos |
| F3-04 | Entradas remotas são guardadas por sessão e por frequência (`RemoteInputBook`), com força 0–15 e validade de 30 ticks sem renovação. Força 0 remove na hora. Sessões não se sobrescrevem: fechar uma deixa as outras. | Create: entradas manuais expiram em 30 ticks; o cliente repete o pressionado a cada 5 |
| F3-05 | Vivacidade: heartbeat a cada 10 ticks. Sessão ativa sem heartbeat por 60 ticks é encerrada por `TIMEOUT` e suas entradas saem no mesmo tick. Sessão interrompida pode reconectar por heartbeat dentro da janela de 100 ticks. Valores provisórios. | D08, não medidos |
| F3-06 | Em cada tick, cada piloto ativo é revalidado no servidor. Acesso revogado fecha com `ACCESS_REVOKED`; RCU removido com `RCU_DESTROYED`; controle trocado com `ITEM_CHANGED`; controle retirado com `EQUIPMENT_REMOVED`. Destino não carregado interrompe a sessão com `DESTINATION_UNLOADED`, sem fechá-la. | Plano fase 3 (desligar ao soltar o controle) e PRD 5.x |
| F3-07 | Ao mudar de estado, o piloto liga ou desliga o roteamento, e o RCU recalcula a saída de redstone. Quando um sublevel se divide ou une, o roteamento acompanha o novo sublevel a cada tick. | Sable: o sublevel do RCU pode mudar de id |
| F3-08 | Saída do RCU (PRD 4.6): 15 enquanto houver ao menos uma sessão de **pilotagem ativa** do mesmo RCU, 0 caso contrário. Sessões de FPV não contam, e sessões que ainda não conectaram também não. Os vizinhos são atualizados quando o estado muda. | PRD 4.6 |
| F3-09 | Instalação estática (RCU sem sublevel) é recusada com `STATIC_UNSUPPORTED` até a decisão D05. Nada da pilotagem é ativado para ela. | Plano, D05 aberto |
| F3-10 | Espectador é recusado (`DENIED`). Um novo início para a mesma instalação renova a sessão existente (`ALREADY_OPEN`) em vez de abrir outra. Trocar para um controle de outra instalação encerra a sessão anterior com `ITEM_CHANGED`. | Plano fase 3 |
| F3-11 | Create e Sable mantêm o alcance nativo: um Linked Controller segurado dentro do `linkRange` (256 por padrão) da posição projetada de uma instalação em sublevel a energiza sem piloto, e o Sable faz essa projeção antes da comparação. O roteador é aditivo e não remove esse alcance. Decisão: manter, como qualquer link do Create com Sable. Os testes que medem só o roteador põem o piloto a `PilotScene.STANDOFF` (600 blocos) da instalação, acima de 2× o `linkRange`. | Diagnóstico da fase 3 (`sable$projectComparisons`); decisão do usuário |

### Limitações desta fase

- Sem cliente real: o rastreador do cliente, o feedback na barra de ação e o comportamento do controle em jogo não foram vistos. Os GameTests chamam `PilotActivity` diretamente com `FakePlayer`.
- Só Linked Controller. Tweaked Controllers e gamepad ficam para depois.
- Instalações estáticas recusadas: depende da decisão D05.
- FPV não existe ainda: a regra de que observadores não contam como pilotos está coberta só por `PilotOutputRule` e pela ordem de `refusalFor`.
- Sem carregamento de chunks (fase 4).
- Limites e timeouts são provisórios (D08).
- **Alcance nativo de controles segurados (F3-11).** Um controle segurado perto de uma instalação em sublevel a energiza sem piloto. Não é removido, porque é o comportamento normal de Create com Sable. Em jogo, convém confirmar que um controle sem vínculo tem o mesmo efeito.
- Modelos, blocos e texturas são placeholders.

## Fase 4 — carregamento dinâmico sob demanda

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-4.md`). O código está no pacote `loading` (`LoadingService`, `SublevelLoader`, `LoadReferences`, `LoadRegion`, `LoadingConfig`, `LoadingCommands`). Decisões com o mesmo formato das fases anteriores; os valores de configuração são os do PRD, provisórios (D08).

| ID | Decisão | Base |
|---|---|---|
| F4-01 | Cada sessão aberta de uma instalação em sublevel (piloto ou FPV) tem uma referência. A cota global conta cada sublevel uma vez, mesmo com várias sessões, jogadores ou RCUs, e inclui o sublevel em período de graça, porque ele ainda está carregado. A cota por jogador conta os sublevels distintos das sessões dele; entrar num sublevel que outro já carrega ainda usa uma vaga do próprio jogador. Duas sessões do mesmo jogador no mesmo sublevel contam uma vez. | Plano D08 (semântica da cota); `LoadReferences` |
| F4-02 | A referência é tomada mesmo quando a instalação já está carregada, para que ela continue carregada quando se afastar do jogador. | Plano fase 4: sustentar a simulação durante o deslocamento |
| F4-03 | Duas camadas: tickets de região vanilla e force-load do Sable. O ticket de região tem distância `ceil(meiaExtensão/16) + raio + 2`, de modo que toda a extensão horizontal mais o raio fique em entity-ticking. Uma segunda âncora de antecipação, com a mesma distância, fica à frente ao longo da velocidade horizontal e só existe acima de uma velocidade mínima. O force-load do Sable usa um codec não decodificável, para que não seja restaurado após um reinício. | POC 02; `LoadRegion`; `SublevelLoader` |
| F4-04 | Localização de um sublevel descarregado, em ordem: sublevel carregado, holding do Sable, último chunk persistido no índice (versão 3, `SublevelChunks`). O índice é atualizado pela varredura, pelo loader e pelo observador de descarregamento, e é podado quando nenhum RCU indexado está mais no sublevel. | POC 02: o ponteiro de armazenamento do Sable pode estar vazio antes do primeiro salvamento |
| F4-05 | Uma sessão numa instalação não pronta abre em `LOADING`; o `LoadingService` a ativa quando a instalação está pronta. Entradas só são roteadas em `ACTIVE`. `LOADING` tem timeout próprio de 600 ticks (`loadTimeoutTicks`, configurável), maior que os 200 dos demais estados de conexão. | Plano fase 4: iniciar inputs somente com o destino pronto |
| F4-06 | Com geração de terreno desligada, âncoras cujo chunk central não está gerado não recebem ticket. As bordas da região ainda podem gerar chunks (limitação desta fase). | Plano fase 4: geração permitida/proibida |
| F4-07 | Carregamento remoto desligado pelo administrador: os tickets são suspensos imediatamente; sessões em destinos não carregados são interrompidas e expiram; novas sessões em destino não carregado recebem `LOADING_DISABLED`. Destinos já carregados continuam abrindo sessão, sem referência. Não há configuração por RCU. | Plano D03 |
| F4-08 | Falha ou destruição do sublevel (não encontrado, destruído ou sem carregar no prazo) encerra as sessões que o aguardam com `DESTINATION_LOST` e libera tudo. | Plano fase 4 |
| F4-09 | Split/merge: a referência acompanha o novo sublevel da instalação sem nova checagem de cota, porque a sessão não pediu nada novo. Desmontagem (a instalação vira estática) libera a referência. | Plano fase 9 (tratamento básico) |
| F4-10 | Reinício: nada é restaurado. Referências, requests e tickets vivem só em memória, e o force-load do Sable não é decodificável. O carregamento só recomeça com uma nova sessão. | Plano fase 4 |
| F4-11 | Plano D01: a cota e a autorização são do jogador que pede. O dono estar offline não importa. | Plano D01 |
| F4-12 | Plano D02: uma sessão FPV exclusiva poderá carregar um destino descarregado pelo mesmo caminho (`SessionService.open` e `LoadingService.admit`). O caminho está preparado e será usado na fase 6. | Plano D02 |
| F4-13 | Configuração em `create_rc-server.toml`, seções `loading` e `fpv`, com os valores provisórios do PRD: `remoteLoading` verdadeiro, 2 sublevels por jogador, 16 globais, raio 4, antecipação 2, geração permitida, graça de 100 ticks, timeout de carregamento de 600 ticks, distância FPV 8 e 16 sessões FPV. Sem a configuração carregada, valem os mesmos padrões. | PRD 8.6 e 17; plano D08 |
| F4-14 | Links do Create descartados da rede por parecerem mortos durante um `updateNetworkOf` (por exemplo, no tick da montagem do Sable) são rechecados por até 20 ticks e voltam à rede se estiverem vivos (`control/LinkRevival`). Uma sessão de piloto ativa sem binding no roteador é ligada na checagem por tick, e o índice confirma o sublevel do RCU no tick seguinte a um movimento. | Correção da intermitência da validação da fase 3 |

O diagnóstico `/create_rc loading` (nível 2, somente leitura) lista cada sublevel pedido com id curto, estado do loader, origem da localização, quantidade de referências, se está em graça e quantidade de âncoras, mais os totais de pedidos, tickets de região, force-loads e referências.

### Limitações desta fase

- Sem cliente real: nada foi visto em jogo, e os GameTests usam `FakePlayer`.
- Geração de terreno desligada não cobre as bordas da região (F4-06). Terreno inédito sob a estrutura em movimento não foi exercitado.
- Estruturas grandes e alta velocidade não foram medidas; a antecipação e a distância dos tickets são os valores do PRD.
- Reinício real do servidor não foi exercitado por GameTest: a ausência de restauração é por construção (F4-10).
- Reuso da referência durante a reconexão de uma sessão interrompida não tem teste dedicado.
- A cota por jogador no cenário de pilotagem é difícil de atingir (um piloto por instalação, e iniciar outra encerra a anterior); ela é exercitada abrindo sessões direto pelo `SessionService`. O caso com FPV só pode ser testado na fase 6.
- Todos os limites, raios e prazos são provisórios (D08), sem medição de custo.

## Fase 5 — streaming remoto e câmera virtual

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-5.md`). O código do servidor está em `fpv` (`FpvService`, `FpvCommands`), `fpv/camera` (bloco, registro e associação estática), `fpv/stream` (mini-tracker) e `fpv/net` (payloads). O código de cliente está em `client/fpv` e `mixin/client`, e só é registrado no cliente físico.

| ID | Decisão | Base |
|---|---|---|
| F5-01 | FPV Camera (`create_rc:fpv_camera`): bloco direcional cujo `FACING` é a direção da lente. Ao ser colocado, a lente olha para onde o jogador olha. O recurso provisório é o modelo do observer, cuja face marca a lente. O block entity guarda `CameraId` (UUID), `Fov` (padrão 70, limitado a 30–110) e `LinkedRcu`. A lente fica no centro da face frontal, deslocada 1/16 de bloco para fora (`CameraPose.LENS_OFFSET`). | PRD 7, 9.3 |
| F5-02 | Registro de câmeras só em memória (`CameraRegistry`), reconstruído a partir dos block entities carregados. Uma câmera sem id recebe um. Um id já vivo em outra posição carregada é tratado como cópia e recebe outro id, e o original mantém o seu. | PRD 7; mesma regra do RCU (fase 1) |
| F5-03 | Descoberta: num RCU em sublevel, todas as câmeras do mesmo sublevel, sem vínculo. Num RCU estático (plano D04), só as câmeras estáticas vinculadas a ele por Shift + botão direito com um item vinculado ao RCU, na mesma dimensão e a até 32 blocos. Shift + botão direito com as mãos vazias desfaz o vínculo. A ordem é estável, pelo id da câmera. Uma consulta nunca carrega nada: só valem câmeras em chunks carregados. | PRD 6.2, 9; plano D04 |
| F5-04 | Contexto remoto no cliente: um segundo `ClientLevel` com seu próprio `LevelRenderer`, na dimensão da câmera. O nível do corpo continua recebendo e aplicando seus pacotes normais e continua tickando. Dimensões diferentes ficam isoladas por construção. | PRD 11.2–11.3; DISCOVERY seção 6 |
| F5-05 | Transporte (plano D06): o servidor monta para cada observador um mini-tracker próprio (`RemoteViewTracker`). Pacotes vanilla de jogo (chunks, luz, blocos, block entities, entidades, sons, hora) e os pacotes de sublevel do Sable vão embrulhados em `RemoteBatchPayload`, na ordem em que o servidor os produziu, e o cliente os aplica ao nível remoto apontando a conexão e `Minecraft.level` para ele durante o lote. Os handlers do Sable resolvem o nível por um `PacketContext` próprio. | Plano D06; POC 03 |
| F5-06 | Fontes dos dados: chunks enviados do mais próximo para o mais distante, até 8 por tick (orçamento inicial), com esquecimento por histerese de 1 chunk. Mudanças de bloco e luz vêm de `ChunkHolder.broadcastChanges`, que passa a construí-las também para chunks que só um observador remoto vê. Entidades são pareadas pelo próprio `ServerEntity` (até 256, varredura a cada 5 ticks) e recebem cópias de `TrackedEntity.broadcast`. Sons e eventos de nível vêm de `PlayerList.broadcast` pelo alcance da câmera. Sublevels do Sable vêm de um plugin de tracking por nível, com chunks do plot enviados pelo próprio `SubLevelPlayerChunkSender`. | Plano fase 5; DISCOVERY |
| F5-07 | Raio do streaming: o menor entre `fpv.viewDistance` do servidor (padrão 8) e a distância de visão pedida pelo cliente, com mínimo de 2. Máximo de sessões FPV simultâneas: `fpv.maxSessions` (padrão 16). | PRD 11.4, 17; plano D08 |
| F5-08 | Só câmera em sublevel carrega chunks para a visão: um ticket de região no chunk da câmera, com distância igual ao raio, enquanto `remoteLoading` estiver ligado. Uma câmera estática nunca carrega nada (PRD 8.7); a visão mostra só o que já está carregado por outro motivo. | PRD 8.7; plano fase 5 |
| F5-09 | Pose (plano D07): posição e rotação da lente = pose de render interpolada do sublevel × pose local (orientação do bloco e offset da lente), em quaternions, sem Euler. Para câmera estática, só a pose local. O servidor usa a pose lógica do sublevel para posicionar o tracker. | Plano D07; PRD 9.3 |
| F5-10 | Câmera principal: durante o frame remoto, `Minecraft.level` e `Minecraft.levelRenderer` são trocados só pelo tempo de `GameRenderer.renderLevel`, e `Camera.setup` recebe a pose remota no fim. A entidade do jogador nunca é movida. Tudo é restaurado num `finally`, inclusive o alvo do cursor. Enquanto o chunk da câmera (e, em sublevel, o sublevel finalizado) não chegou, a visão normal é mantida. A mão não é renderizada e o FOV é o da câmera. | PRD 9.3, 11.2 |
| F5-11 | Sessão FPV: ao entrar em `ACTIVE`, o servidor manda `Start` e abre o tracker; ao sair de `ACTIVE` (interrupção ou fechamento), fecha o tracker e manda `Stop`, e o cliente descarta o contexto remoto. Uma câmera que some é trocada pela primeira disponível na ordem; sem câmera, a sessão é interrompida (`CAMERA_UNAVAILABLE`) e volta sozinha se uma câmera aparecer dentro da janela de reconexão. O cliente manda heartbeats a cada 10 ticks enquanto a visão está aberta. | PRD 10, 14.1, 15.3 |
| F5-12 | Caminho de diagnóstico: `/create_rc fpv view <rcu> [índice]`, `stop` e `status`, nível 2. Abre uma sessão FPV com `UseIntent.diagnostic`, que dispensa os óculos. Uma sessão FPV comum continua recusada com `UNSUPPORTED_EQUIPMENT` até a fase 6. | Plano fase 5 |
| F5-11 | O `LevelRenderer` vanilla centra a grade de seções (`ViewArea`) e o escurecimento do céu no corpo do jogador, não na câmera. Durante o frame remoto, `LevelRendererMixin` usa a posição da câmera nesses dois pontos; sem isso nada além do render distance do corpo é compilado e a visão remota parece o void. | Correção pós-fase 6 |
| F5-12 | Transição leve: o `LevelRenderer` remoto é construído uma vez (ao vestir os óculos) e mantido sem nível entre visões, recarregando shaders com os recursos do jogo. Luz remota é aplicada aos poucos (tick e frames, com a conexão apontada para o nível remoto) em vez de drenada a cada lote. Chunks que o cliente do jogador já tem (mesma dimensão, rastreados e não pendentes) chegam como ordem de cópia e são copiados localmente; se a cópia falhar, o cliente pede `ChunksMissing` e o servidor manda inteiro. Chunks inteiros seguem um orçamento de bytes por tick (`fpv.bytesPerTick`, até 32 por tick), vários por payload até 512 KiB. Protocolo FPV versão 2. | Correção pós-fase 6 |
| F5-13 | O renderer remoto trabalha no raio transmitido, não no render distance do jogador: a grade de seções (`allChanged` e a checagem de `setupRender`, que precisam ler o mesmo valor), a escala de entidades e a névoa usam `min(renderDistance, raio)`. Com render distance 32 a grade remota tinha ~100 mil seções e esgotava a memória do driver ao abrir o FPV. | Correção pós-fase 6 |
| F5-14 | Os dois renderers compilam seções com o mesmo pool de buffers (`Minecraft.renderBuffers()`, um por núcleo), e um buffer só volta ao pool depois do upload, que cada renderer faz enquanto desenha. Com o FPV aberto, o `RemoteView` faz o upload dos resultados prontos do renderer do jogador a cada tick e frame; sem isso o renderer remoto ficava sem buffers e o mundo sumia ao mover a câmera. | Correção pós-fase 6 |
| F5-15 | O Sable supõe um único nível no cliente: com Sodium, todos os sublevels dividem um `SectionRenderDispatcher`, apontado para o nível do último que criou dados de render. O segundo nível do FPV o deixava apontado para a cópia remota descartada, e blocos novos na contraption ficavam invisíveis depois de fechar a vista. `mixin/client/SableSubLevelCompileMixin` aponta o dispatcher para o nível do próprio sublevel durante cada compilação e restaura o anterior. | Bug relatado em jogo (2026-12-10); bytecode do Sable 2.0.5; reproduzido e confirmado no cliente com Sodium e Iris. Sem Sodium o problema não ocorreu |
| F5-16 | Ao fechar a vista, as cópias remotas dos sublevels são removidas pelo caminho do próprio Sable (`removeSubLevel`), com o nível remoto no lugar, e o dispatcher compartilhado deixa de apontar para ele. Descartar só o `ClientLevel` deixava os buffers de GPU de cada cópia abertos e o nível inteiro preso na memória. | Cliente de desenvolvimento (2026-12-10): três aberturas deixavam 21 buffers abertos e 3 níveis remotos na memória; depois, nenhum, com e sem Sodium |

### Limitações desta fase

- Sem cliente real: nada do lado do cliente (nível remoto, renderização, câmera virtual, interpolação) foi executado. Os mixins de cliente foram conferidos contra o código-fonte do 1.21.1, mas não carregados.
- Partículas enviadas pelo servidor (`ClientboundLevelParticlesPacket` fora de `PlayerList.broadcast`) não são transmitidas.
- Dados sobrepostos entre a região do corpo e a região remota não são reaproveitados: chunks em comum são enviados duas vezes.
- `ChunkHolder` só registra mudanças de bloco em chunks que tickam; numa região que só o observador vê, sem ticket, mudanças podem não chegar.
- Sodium substitui `LevelRenderer.setupRender`, e um mixin ali impedia o client de iniciar (corrigido em 2026-12-07). `CreateRcMixinPlugin` aplica `VanillaSectionGridMixin` só sem Sodium e `SodiumWorldRendererMixin` só com ele, para manter o raio transmitido como distância de renderização. Com Sodium 0.8.12 e Iris 1.8.14-beta.1 o client inicia e entra no mundo; a imagem do FPV foi validada em jogo com o shader Complementary Reimagined r5.9 + Euphoria 1.10.0 + SLSmart 0.5.2 (2026-12-07). Outros renderizadores e shaders não foram avaliados.
- O ouvinte de som segue a câmera principal; preservação do som de dano e ajustes de áudio ficam para a fase 7 (feito, F7-05).
- Seleção de câmera pelo jogador (teclas) e ajuste de FOV ficam para a fase 7 (feito, F7-02 a F7-04).

## Fase 6 — FPV Goggles e sessões independentes

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-6.md`). O item está em `fpv/goggles`, a sessão em `fpv/FpvService` e o lado do cliente em `client/fpv` (`FpvKeys`, `FpvClient`, `RemoteView`).

| ID | Decisão | Base |
|---|---|---|
| F6-01 | FPV Goggles (`create_rc:fpv_goggles`): item único, equipável no slot de capacete vanilla, sem armadura e sem HUD. Recurso provisório: a textura da luneta. Curios fica para a integração opcional. | PRD 10.1; plano fase 6 |
| F6-02 | Vínculo pelos mesmos Shift + botão direito no RCU e o mesmo componente `RcuBinding` do Linked Controller. Óculos nunca contam como controller: a pilotagem só considera Linked Controllers (`PairableItems.isController`). | PRD 6.2 |
| F6-03 | Ativação pela tecla configurável "Ligar/desligar FPV" (padrão `Y`, categoria Create: RC). O cliente só manda `TOGGLE`, sem identidade; o servidor encerra a observação existente ou abre uma no RCU dos óculos usados na cabeça. Equipar sem ativar não abre sessão nem carrega nada. | PRD 8.5, 10.2 |
| F6-04 | Validação no servidor, a cada abertura e a cada tick: óculos no slot de capacete (`NO_GOGGLES`), vinculados a este RCU (`NOT_PAIRED`), RCU existente, acesso e política externa, ao menos uma câmera, destino pronto ou autorizado a carregar. Não é preciso segurar controller. | PRD 10.2 |
| F6-05 | Sessões FPV e de pilotagem são independentes: cada tipo só encerra sessões do próprio tipo, e o carregamento é compartilhado pelas referências da fase 4. A câmera selecionada é por observador. | PRD 10.4 |
| F6-06 | Encerramento: remover os óculos (`EQUIPMENT_REMOVED`), vincular os óculos a outro RCU (`ITEM_CHANGED`), morte, logout, destruição do RCU, revogação de acesso. Dano não encerra. Em todos os caminhos o servidor manda `Stop` e o cliente descarta o contexto remoto, restaurando a perspectiva. | PRD 10.3, 14.1 |
| F6-07 | Resposta atrasada: `Stop` é mandado em todo fechamento, mesmo de sessão que nunca mostrou nada. O cliente que desliga o FPV descarta a visão na hora e ignora `Start` até o próximo `Stop`, então uma resposta atrasada não reabre uma sessão cancelada. O tracker só abre na entrada em `ACTIVE` de uma sessão aberta, então recurso liberado não é restaurado. | Plano fase 6 |
| F6-08 | Inventários: o cliente recusa telas de container enquanto a visão está aberta, e o servidor fecha qualquer container aberto por um jogador com FPV ativo. Inputs dos controllers seguem pelos caminhos originais do Create. | PRD 10.3 |
| F6-09 | Plano D02: uma sessão FPV sozinha pode carregar um destino descarregado, pelas mesmas cotas e autorização da fase 4. Feedback na barra de ação: carregando, câmera ativa (índice de total), sinal perdido e motivo de encerramento. | Plano D02; PRD 15 |

### Limitações desta fase

- Sem cliente real: tecla, bloqueio de telas no cliente, descarte de `Start` atrasado e restauração da perspectiva não foram vistos em jogo.
- Curios não era suportado nesta fase; só o slot de capacete vanilla. Desde a fase 8, ver F8-04.
- O mouse continua girando o corpo durante o FPV (a câmera não segue o mouse, como pede o PRD 10.3); travar a rotação do corpo não foi feito.
- Sem HUD (fase 7; feito, F7-01, F7-06, F7-07).

## Fase 7 — múltiplas câmeras, áudio, FOV e HUD

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-7.md`). Decisões confirmadas pelo usuário em 2026-12-06. O servidor está em `fpv/FpvService` (troca de câmera, status), `fpv/FpvSignal`, `fpv/StreamCoverage`, `fpv/EchoLatency` e `fpv/camera/FovSteps` (regras puras, com testes unitários); o cliente em `client/fpv` (`FpvHud`, `FpvAudio`, `FovOverrides`, `FpvKeys`) e `mixin/client/ClientLevelSoundMixin`.

| ID | Decisão | Base |
|---|---|---|
| F7-01 | Direção visual (plano D10): o mockup `docs/mockup-conceito-fpv.svg`, sem a bússola. Canto superior esquerdo: `CAM 02/03`, estado e `CTRL`; superior direito: latência e `LINK %`; centro superior: `FPV` e o FOV por 2 s depois de mudar; inferiores: `SPD`/`ALT`, 40 px acima da borda para não cobrir hotbar e mão secundária; acima da hotbar: as teclas de câmera, só com mais de uma câmera. Cantoneiras finas marcam o quadro. Acabamento na fase 14. | Usuário; PRD 12.1 |
| F7-02 | Teclas configuráveis, categoria Create: RC: câmera anterior/próxima `←`/`→`, FOV `-`/`=` em passos de 5°, FOV da câmera `0`. Nenhuma é usada pelo vanilla nem pelo Linked Controller. As de câmera mandam `CAMERA_PREVIOUS`/`CAMERA_NEXT` no `Activity`; o servidor resolve a sessão e percorre a ordem estável (`FpvService.cycle`), só em `ACTIVE`. | Usuário; PRD 9.5 |
| F7-03 | FOV padrão no bloco: `ScrollValueBehaviour` do Create na face de trás da câmera (oposta à lente), visível só com a chave inglesa (`requiresWrench`), de 30 a 110, ajustado aos passos de 5°. **Desde a 0.2.1** a caixa aparece também nas outras faces, encostada no modelo. O block entity passou a ser `SmartBlockEntity`, com o ticker do Create; a tag `Fov` continua sendo gravada. Sem permissão própria: vale a interação normal com blocos, que o FTB Chunks protege por conta própria (F8-05). | Usuário; PRD 9.4 |
| F7-04 | Override de FOV por jogador: guardado só no cliente, por id de câmera, em `config/create_rc-camera-fov.json`; vale nas próximas sessões. **Desde a 0.2.1** o ajuste vale só até sair do FPV (trocar de câmera e voltar o mantém) e nada é gravado: manda o FOV do bloco. `0` volta ao padrão da câmera. Passos inteiros, sem animação: não é zoom. O servidor reenvia a vista (`Camera`) quando o padrão do bloco ou a contagem de câmeras muda (`SHOWN` por sessão). | Usuário; PRD 9.4 |
| F7-05 | Áudio: o listener segue a câmera principal, que fica na pose remota durante o FPV, então os sons do nível remoto tocam onde acontecem. Enquanto a visão do jogador está substituída (imagem ou tela de sinal), o nível do corpo não toca sons posicionais; os que tocam a até 1,5 bloco do jogador (dano, morte, comer) ou presos à entidade dele tocam sem posição, em volume cheio. Música, interface e ambiente sem posição não mudam. Mixin no início dos três pontos em que o `ClientLevel` entrega sons. | Usuário; PRD 11.4 |
| F7-06 | Semântica do HUD, só com dados reais: latência = ida e volta de um eco (`Echo`) a cada 10 ticks, respondido na thread do servidor (inclui a espera pelo tick), suavizado e desconhecido sem resposta por 3 s; `LINK %` (desde a 0.2.1, o menor entre este e o da antena, `fpv/LinkReading`) = parte do quadrado transmitido em volta da câmera que já chegou ao cliente (100% só quando completo); `SPD` = módulo da velocidade linear do corpo rígido do sublevel (`RigidBodyHandle`), em blocos/s, ausente em instalação estática; `ALT` = Y da lente; `CTRL` = o mesmo jogador tem pilotagem ativa nesse RCU. O status (`Status`) é mandado a cada mudança de estado e a cada 5 ticks. | Usuário; PRD 12.2, 13.4 |
| F7-07 | Estados: `CONNECTING`, `LOADING` e `RECONNECTING` (interrupção por destino descarregado, dimensão ou tracking) mostram a tela de sinal no lugar da visão do jogador; `CONNECTED` mostra a câmera (enquanto a câmera ainda não chegou, a tela de sinal com "conectando"); `CAMERA_UNAVAILABLE` devolve a visão do jogador, com o estado no HUD (PRD 15.3); fim por `TIMEOUT` ou `DESTINATION_LOST` mostra "conexão perdida" por 3 s; outros fins só somem. As mensagens de carregamento, interrupção e câmera ativa na barra de ação saíram; o motivo do fim continua lá. A tecla de FPV desliga também uma sessão que ainda não mostra imagem. | Usuário; PRD 12.3 |
| F7-08 | Tela de sinal com chiado visual leve: textura dinâmica 192×108 de ruído cinza escuro (níveis 14–40), redesenhada a cada dois quadros, com uma faixa um pouco mais clara descendo devagar. **Exceção ao PRD 12.3 aprovada pelo usuário em 2026-12-06**, limitada à tela sem imagem: intensidade constante, nunca sobre a imagem ao vivo, sem relação com ping, distância ou qualidade. Sem chiado sonoro. | Usuário |
| F7-09 | O HUD provisório de alcance (R-05/R-06) virou diagnóstico desligado por padrão (`debug.reachHud` em `create_rc-client.toml`), desenhado abaixo das linhas do HUD. | Usuário |
| F7-10 | Ordem das câmeras: continua por id (F5-03), estável em movimento e recarregamento; uma câmera nova pode entrar no meio da numeração. Sem limite administrativo de câmeras. | Usuário |
| F7-11 | A tela de sinal é a transição fixa de entrada no FPV: aparece em toda sessão nova e dura no mínimo 1 s (2 s até a 0.2.0), ou mais enquanto a imagem não chega. O mínimo vale só na entrada: reconexões e falhas curtas durante a visão não são esticadas, para não cegar quem pilota. `CAMERA_UNAVAILABLE`, o fim da sessão e a tecla FPV a encerram na hora. O valor vem do servidor no `Status`; `/create_rc fpv transition [segundos]` (0 a 60) o altera só em memória, até o servidor parar. | Usuário |

### Limitações desta fase

- Sem cliente real: HUD, tela de sinal, teclas, override de FOV, caixa de valor no bloco (inclusive em sublevel) e áudio não foram vistos em jogo.
- A unidade da velocidade do Sable (blocos/s) vem do motor de física e não foi conferida em jogo.
- O som por entidade (`playSeededSound` com entidade) roteado para o corpo não passa pelo `PlayLevelSoundEvent` do NeoForge; sons que seguem tocando normalmente passam.
- Sons tocados direto no gerenciador de som (laços de entidades, jukebox) não são filtrados; ficam longe do listener e normalmente não são ouvidos.
- Com Sodium/Iris, a imagem do FPV foi validada em jogo (ver a fase 5).

## Fase 8 — integrações opcionais

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-8.md`). As três integrações ficam em `integration/tweaked`, `integration/curios` e `integration/ftbchunks`; `integration/Integrations` diz se cada mod está instalado e não referencia nenhum deles. O resto do mod só chama esses pacotes depois de perguntar ali.

| ID | Decisão | Base |
|---|---|---|
| F8-01 | Os mods opcionais (Tweaked Controllers, Curios, FTB Chunks e suas bibliotecas) passam a estar no `compileOnly` do código principal. Só os pacotes da própria integração podem referenciá-los, e o `OptionalIsolationTest` lê as classes compiladas para garantir isso. O mixin do Tweaked nomeia o alvo por string, usa só tipos do Create e é aplicado pelo `CreateRcMixinPlugin` só com o mod instalado. Os dados do Curios (`data/create_rc/curios`, `data/curios/tags`) são inertes sem ele. | Plano fase 8 |
| F8-02 | Tweaked Controllers, cliente: `pilot/ControllerKind` reconhece o Tweaked Controller pelo nome de registro (`create_tweaked_controllers:tweaked_linked_controller`), sem carregar classes do mod. Cada tipo escolhe a mão como o próprio mod (principal, senão secundária). `PilotActivityTracker` lê o modo ativo de cada mod (o do Tweaked por `integration/tweaked/client/TweakedClientMode`), ignora os modos de atril e manda o tipo no `PilotActivityPayload` (protocolo 2). Uma sessão de pilotagem por jogador: com os dois controles ativos, o Linked Controller vale. | PRD 5.7; plano fase 8 |
| F8-03 | Tweaked Controllers, servidor: o mixin observa `ReceivePressed` (botões, 0 ou 15) e `ReceiveAxis` (eixos, 0..15) depois da validação do próprio mod, que continua igual. O roteador comum (`RemoteSignalRouter`) guarda botões e eixos em canais separados (`Channel.BUTTON`/`AXIS`), para que soltar um não apague o outro na mesma frequência, e entrega o mais forte, como o Create faria com dois transmissores. Mesma expiração de 30 ticks do Create e do Tweaked. A remoção de entradas no `tick` do Tweaked passa pelo `ReleaseRepair`, como no Linked Controller. Alcance: o mesmo do Linked Controller (nativo sem FPV, estendido com FPV, R-01). | PRD 5.7, 19.2; POC 06 |
| F8-04 | Curios: os óculos entram nas tags `curios:head` (qualquer slot de cabeça que um pack ou mod dê ao jogador) e `curios:fpv_goggles`, o slot dedicado que este mod adiciona a todo jogador (`data/create_rc/curios`, ícone `textures/slot/fpv_goggles.png`). Só um par conta: capacete vanilla, depois o slot dedicado, depois um slot de cabeça (`fpv/goggles/GogglesSlots`). Slots cosméticos e outros slots nunca contam. Como um único par é lido, não há sessão duplicada entre slots; trocar ou tirar o par que conta encerra a sessão pelos checks que já existiam (`NOT_PAIRED`, `NO_GOGGLES`). O desenho no jogador respeita o botão de renderização do slot. | PRD 10.1; pedido do usuário (2026-12-09) |
| F8-05 | FTB Chunks: `PermissionService.ClaimPolicy` é uma política territorial avaliada no chunk onde o RCU está no mundo (pela pose do sublevel, não pela posição do plot). Usar a instalação conta como interagir com um bloco ali: vale a configuração de interação com blocos do time dono da claim (`BLOCK_INTERACT_MODE`), que já cobre membros, aliados e acesso público. Chunk sem claim, o bypass de admin do FTB e o `disable_protection` do servidor liberam. A política só lê a API do FTB e nunca o mundo, e não manda avisos ao jogador. | PRD 16.3; plano fase 8 |
| F8-06 | Quando a política nega, o resultado é `PROTECTED` ("território protegido") e a sessão fecha com `PROTECTED_AREA`. A checagem roda em toda verificação de sessão, na abertura, na reconexão e a cada tick: um veículo que entra numa claim que nega, uma claim feita embaixo dele ou uma mudança de time ou aliança encerram a pilotagem e o FPV na hora. Instalação descarregada é julgada pelo último chunk registrado do sublevel, então reconectar não carrega um veículo dentro de uma claim que negaria. O carregamento remoto não usa o force loading do FTB nem passa por cima dele. | PRD 16.3; plano fase 8 |
| F8-07 | Versões: Tweaked Controllers 1.21.1-1.2.7 (o mesmo JAR do POC 06), Curios 9.6.1 (o JAR fornecido pelo usuário, `maven.modrinth:vvuO3ImH:8lywiRts`) e FTB Chunks 2101.1.24. O Curios 9.6.1 exige NeoForge 21.1.265, então o projeto subiu de 21.1.236 para 21.1.265, o mínimo necessário: o `mods.toml` usa essa versão como requisito mínimo do mod, e ficar no mínimo não obriga os jogadores a atualizar além do preciso. | Usuário (2026-12-09) |

### Limitações desta fase

- Sem gamepad real: a captura do Tweaked no cliente não foi exercitada. O plano exige registrar essa pendência; entradas simuladas não bastam.
- Sem cliente real: o slot do Curios, o desenho dos óculos vindos do Curios e as mensagens do FTB não foram vistos em jogo.
- Uma instalação descarregada é julgada pelo chunk da origem do sublevel, não pelo do bloco do RCU. Em veículos grandes, os dois podem estar em chunks vizinhos.
- O `no_wilderness` do FTB (exigir claim para interagir fora dela) não é aplicado ao controle remoto: ele depende da dimensão do jogador, não da instalação.
- Com dois pares de óculos vinculados a RCUs diferentes, só o par de maior prioridade vale; não há escolha pelo jogador.
- Com Linked Controller e Tweaked Controller ativos ao mesmo tempo, só o Linked Controller pilota remotamente.

## Fase 9 — lifecycle, failsafe e edge cases

Implementada e aguardando validação em jogo (ver `docs/VALIDACAO-FASE-9.md`, que traz o destino de vínculo, sessão, sinal, referência, tracking e perspectiva em cada caminho).

| ID | Decisão | Base |
|---|---|---|
| F9-01 | Movimentos para fora de um sublevel são julgados no fim do tick, não dentro do `afterMove`: só então os blocos e os sublevels estão no lugar final. | Sable `moveBlocks` |
| F9-02 | Desmontagem preserva a identidade, mas encerra os pilotos (`CloseReason.DISASSEMBLED`), porque instalação estática não é pilotada (F3-09, plano D05). O FPV segue as regras de câmera estática. | Plano D05; PRD 7.2 |
| F9-03 | Split não tem tratamento próprio: o RCU segue o bloco, as câmeras são redescobertas pelo sublevel e `LoadingService.follow` move as referências. | PRD 7.3 |
| F9-04 | Merge é detectado quando RCUs que vieram de estruturas diferentes terminam o tick no mesmo sublevel (`RcuMergeRules.isMerge`). Vários RCUs montados juntos têm uma só origem e continuam independentes. O servidor sorteia o sobrevivente entre os candidatos ordenados, para a ordem de movimento dos blocos não importar. | Plano D06; PRD 7.4 |
| F9-05 | Os demais viram aliases persistidos (`RcuIndex.aliases`, sem cadeias nem ciclos). Itens, óculos e câmeras ligadas não são reescritos: o servidor resolve o alias na leitura. O bloco aposentado não é instalação, não aceita pairing nem configuração de acesso, e mover o bloco não o ressuscita. Sessões abertas passam ao sobrevivente (`SessionManager.retarget`) e a permissão é reavaliada com as regras dele. | Plano D06 |
| F9-06 | Sublevel destruído (`SubLevelRemovalReason.REMOVED`) invalida os RCUs que estavam nele; descarregamento não. Os que foram movidos antes, numa desmontagem ou num merge, já estão em outro lugar e não são afetados. | PRD 7.5 |
| F9-07 | Referências de carregamento seguem a instalação em todos os sentidos: mudam de sublevel, são liberadas quando ela fica estática e adquiridas, dentro das cotas, quando uma sessão aberta passa a estar num sublevel. | Plano fase 9: sem tickets nem cotas duplicados |
| F9-08 | Equipamento, permissão, espectador e presença do jogador são revalidados em toda sessão aberta, também em `LOADING` e `INTERRUPTED`. | Plano fase 9: sem sessão válida não há recurso |
| F9-09 | Mudança de dimensão e respawn interrompem a vista FPV (`DIMENSION_CHANGED`), que o servidor reabre no tick seguinte; o cliente descartou o contexto remoto junto com o mundo. O piloto não é interrompido. | PRD 14.3 |
| F9-10 | Falha de streaming interrompe a sessão (`TRACKING_LOST`) e é tentada 3 vezes; depois encerra com `DESTINATION_LOST`. A exceção fica contida no viewer que falhou. No cliente, 100 ticks seguidos de falha no mundo remoto fecham a vista. | Plano fase 9 |
| F9-11 | A varredura de integridade corrige a saída `POWERED` que não corresponde a nenhum piloto, como a de um bloco salvo antes de um reinício. | PRD 4.6; F2-06 |
| F9-12 | Leituras feitas a cada tick (RCU, câmeras) usam `loading/LoadedBlocks` (`getChunkNow`). `Level.getBlockState` e `getBlockEntity` colocam um ticket temporário no chunk, que a leitura repetida renovava sem fim. | GameTest da fase 9; plano fase 9: recursos liberados no prazo |
| F9-13 | Reiniciar o servidor não restaura sessão nem carregamento; vínculos, índice, aliases e permissões permanecem. | Plano fase 9; F2-06 |

### Limitações desta fase

- O sorteio do merge pode deixar o conjunto com o RCU de outro jogador (PRD 7.4). O contrato D06 segue como proposta a confirmar.
- Sem cliente real nem reinício real do servidor dedicado.
- Exceções dentro de `renderLevel` do mundo remoto não são tratadas; só o tick do mundo remoto é contado.

## Alcance dos links remotos

Implementado e aguardando validação em jogo (ver `docs/VALIDACAO-ALCANCE.md`). O modelo puro está em `range/LinkRange` e `range/ReachRules`, o lado do jogo em `range/RemoteReach`, a correção do input preso em `control/ReleaseRepair`, e o HUD provisório em `client/fpv/ReachHud`.

| ID | Decisão | Base |
|---|---|---|
| R-01 | O alcance estendido só existe enquanto o piloto tem uma sessão FPV `ACTIVE` na mesma instalação que pilota. Sem FPV, o controller tem só o alcance nativo do Create (com a projeção do Sable, F3-11), como qualquer controller. Substitui o comportamento da fase 3, em que todo piloto ativo era roteado. | Pedido do usuário (2026-12-06) |
| R-02 | Base reutilizável: `LinkRange` é nenhum, N blocos ou ilimitado. Só ilimitado atravessa dimensões; N blocos é distância euclidiana na mesma dimensão. `ReachRules.extension` dá o alcance do setup (FPV + equipamento) e `routes` decide se a posição é alcançada. Hoje todo equipamento dá ilimitado (`RemoteReach.equipmentRange`); o futuro controle remoto dedicado entra ali. | PRD 5.3–5.6, 994; pedido do usuário |
| R-03 | A rota é reavaliada a cada tick em `PilotLink.check` e na hora em que uma sessão FPV do jogador muda de estado. Sair do alcance (fechar o FPV, ou ficar longe demais num alcance em blocos) desvincula a sessão do roteador, que recalcula os receptores no mesmo tick: o input remoto não fica para trás. | Pedido do usuário |
| R-04 | Input preso no alcance nativo: o Create, ao soltar ou expirar um input de controller, só atualiza os receptores dentro do alcance de onde o botão foi apertado. Um receptor que estava perto e saiu desse alcance com o botão apertado (veículo voando para longe) ficava em 15 para sempre. `ReleaseRepair` recalcula esses receptores a partir da própria posição logo depois da remoção (mixin em `LinkedControllerServerHandler.tick`). Os alcances continuam os do Create. | Bug relatado (2026-12-06) |
| R-05 | HUD provisório nos óculos (canto superior esquerdo; desde a fase 7, diagnóstico desligado por padrão, F7-09): distância até o RCU, alcance do setup e se o link estendido está ativo. O servidor manda `ReachStatus` a cada 5 ticks para quem observa uma instalação ou usa óculos vinculados. É ajuda de depuração e será substituído pelo HUD da fase 7. | Pedido do usuário |
| R-06 | Diagnóstico provisório: o HUD conta os receptores na estrutura do RCU e os de outras a até 64 blocos, e o log `create_rc.range` registra cada vez que o link estendido de um piloto liga ou desliga, com o motivo. Serve para separar no jogo real uma falha de carregamento de receptores fora da estrutura do RCU (que o alcance estendido não atinge, PRD 5.3). | Relato do usuário (2026-12-06) |
| R-07 | O alvo da rota é a estrutura, não só o sublevel do RCU: `control/ConnectedStructure` usa a cadeia de conexões do Sable (`SubLevelHelper.getConnectedChain`), que swivel bearing, mola, corda e docking connector declaram. O roteador a relê uma vez por tick e recalcula os receptores do que entrou ou saiu, então uma asa que se solta volta ao valor nativo. A descoberta usa a mesma regra. Uma nave acoplada também responde ao piloto. Câmeras FPV continuam só no sublevel do RCU. Substitui a restrição ao sublevel em D01 e F3-03. | Pedido do usuário (2026-12-29) |
