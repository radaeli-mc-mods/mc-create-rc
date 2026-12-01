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

## Parâmetros que dependem de profiling (fase 10)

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

Proposta, a confirmar: quando dois sublevels com RCUs são unificados, o servidor escolhe um RCU sobrevivente de forma aleatória e persiste essa escolha. Os demais RCUs deixam de ser instalações válidas e suas identidades antigas passam a ser **aliases** persistidos para o sobrevivente, para que vínculos anteriores redirecionem. A fase 1 não implementa merge. O índice grava `Version = 1`; a tabela de aliases entra na fase 9 com migração dessa versão.

### Limitações desta fase

- Não há teste de reinício real do servidor dedicado: o `runServer` exige aceitar o EULA, que não foi aceito em nome do usuário. O round-trip de persistência é coberto por GameTest.
- A varredura de integridade não julga blocos dentro de plots que não estão carregados. Se um bloco de sublevel for removido sem passar por `onRemove`, a entrada permanece até que o plot seja carregado e verificado.
- Split e merge são tratados apenas como movimento, quando o Sable os realiza pelo mesmo caminho de `moveBlocks`. A validação completa é da fase 9.
- GameTests de um mesmo lote rodam lado a lado, e `RcuScene` guarda estado estático. Cada teste tem lote próprio; a causa da falha que isso corrigiu está em `docs/VALIDACAO-FASE-1.md`.
