# Validação do ajuste A1 — sinal do FPV e carregamento por alcance

**Estado:** implementado — aguardando validação em jogo. O cliente do jogo **não** foi executado: a tela de estática, a curva de interferência e a HUD não foram vistas.
**Data:** 2026-12-11
**Plano:** [PLANO-AJUSTES-POS-FASE-12.md](PLANO-AJUSTES-POS-FASE-12.md), fase A1 (itens 1, 2 e D1)

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- GameTests em servidor de teste sem interface (`runGameTest`), jogadores `FakePlayer`

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build` | BUILD SUCCESSFUL; 301 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 104 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 104 required tests passed" |

## O que mudou

**Sessão sem sinal.** `InterruptCause.OUT_OF_RANGE` não tem janela de reconexão (`SessionManager.isExpired` e `beginReconnect`). `SessionManager.loseRange` leva qualquer sessão aberta para essa espera, inclusive uma que já esperava por outra causa. O estado `CONNECTING` agora pode ir para `INTERRUPTED`. A recusa `Outcome.OUT_OF_RANGE` e o texto dela deixaram de existir: o FPV pedido fora de alcance abre direto na estática.

**Tela e degradação.** `FpvSignal.SIGNAL_LOST` cobre a vista com estática cheia animada e a placa "NO SIGNAL" / "SEM SINAL", com o motivo e a tecla de saída dentro da placa. `degradationZone` padrão é 0.30. A interferência vem de `range/SignalNoise` (10% ao entrar na zona, 95% no limite, quadrática). Barras: 4 fora da zona, 3 a 1 dentro; "WEAK SIGNAL" a partir da metade da zona. O rótulo `ANT %` fica âmbar dentro da zona.

**Carregamento por alcance.** `LoadingService.suspend`/`resume`: uma sessão que não alcança a instalação solta a referência (o período de graça começa) e a toma de volta quando alcança.
- FPV fora de alcance: suspensa. Pedido fora de alcance não cria requisição.
- Piloto (Linked, Tweaked ou transmitter): mantém a referência enquanto está no alcance nativo do Create até o RCU ou a extensão da antena com FPV ativo alcança (`RemoteReach.pilotReaches`). Fora disso a sessão continua; se o veículo está descarregado, ela espera como `INTERRUPTED/OUT_OF_RANGE` em vez de estourar o tempo de carregamento.

**Alcance de um veículo descarregado.** `RemoteReach.positionOf` usa, nesta ordem: o sublevel carregado; o último lugar em que o RCU foi visto (em memória), se concordar com o que o Sable salvou; os limites do sublevel guardado; o último chunk salvo (só distância horizontal).

**Recarregamento e velocidade (tarefa 7).** O Sable devolve a velocidade. Medido no GameTest `velocityAcrossAReloadIsRecorded`: (-0,30; -12,65; 0,17) blocos/s antes de descarregar e (-0,27; -11,38; 0,15) depois de recarregar. Não há limitação a registrar no `DISCOVERY-TECNICO.md`.

**Config.** O padrão novo não altera arquivos já gerados: um `create_rc-server.toml` existente mantém 0.15 até ser editado. As configs de `runs/client` e `runs/gametest` foram atualizadas. O repositório não tem arquivo de changelog; esta nota é o registro.

## Cenários (GameTest)

| Teste | O que cobre |
|---|---|
| `aViewOutOfRangeOpensOnStaticLoadsNothingAndComesBack` | Abertura fora de alcance sobre veículo descarregado sem requisição; espera além da janela; volta, carrega e ativa; sai, solta após a graça; volta de novo |
| `aPilotOutOfReachLetsTheVehicleGoAndTakesItBack` | Piloto sai do alcance, a referência é solta, o veículo descarrega, a sessão espera; volta e recarrega |
| `aPilotOutOfReachOfAnUnloadedVehicleWaitsWithoutLoadingIt` | Piloto começa longe de um veículo descarregado; não carrega nem expira |
| `anFpvViewOutOfRangeIsInterruptedResumesAndWaitsForTheLink` | Sem expiração; volta muito depois |
| `withoutAnAntennaAViewBeyondCreatesRangeHasNoSignal` | Sem antena, além de 256 blocos abre sem sinal |

Testes de carregamento que usavam um piloto a 600 blocos sem FPV passaram a usar 100 blocos (`PilotScene.NEARBY`), porque a 600 o piloto agora não segura referência.

Unitários novos: `SignalNoiseTest`, e casos em `SessionManagerTest`, `SessionStateTest`, `LinkQualityTest` e `FpvSignalTest`.

## Limitações conhecidas

- Se o jogador volta ao alcance mas o veículo não pode ser carregado (cota cheia ou `remoteLoading = false`), a vista continua em "NO SIGNAL" até o veículo poder ser carregado, e a placa ainda diz que está fora de alcance.
- Com o veículo descarregado e o servidor recém-reiniciado, o alcance é estimado pelo que o Sable salvou; perto do limite o erro é do tamanho da estrutura. O FPV pode carregar o veículo uma vez, medir a posição exata e soltar.
- "Alcance nativo" para o piloto é a distância do jogador ao RCU (256 blocos). Uma cadeia de Redstone Links do Create pode levar um input mais longe que isso; nesse trecho o veículo não é mantido carregado.

## Para validar em jogo

1. Com o FPV aberto, voar para além do alcance da antena de cobre (512): a estática começa leve perto de 358 blocos, cresce até o limite e vira "NO SIGNAL".
2. Esperar mais de 5 s e voltar: a imagem retorna sem reabrir.
3. Abrir o FPV já fora do alcance: abre na estática.
4. Com o FPV na estática ou com o controle em uso fora de alcance, `/create_rc loading` mostra a referência solta depois de 5 s.
5. Conferir a placa nos dois idiomas e a leitura da HUD sobre a estática cheia.
