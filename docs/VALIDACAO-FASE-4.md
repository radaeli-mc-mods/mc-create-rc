# Validação da fase 4 — Carregamento dinâmico sob demanda

**Estado:** implementada — aguardando validação em jogo (o cliente não foi executado)
**Data:** 2026-12-05
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 4
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 4 — carregamento dinâmico sob demanda" (F4-01 a F4-13)

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.236
- Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5 (Sable Companion 1.6.0)
- Gradle 8.11.1, ModDevGradle 2.0.144
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução
- O cliente do jogo **não** foi executado: nada desta fase foi visto em jogo

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build com as flags de CI | `build --no-daemon --no-parallel --console=plain` | Passou (`BUILD SUCCESSFUL`) |
| Testes unitários | incluídos no `build` | 94 passaram, 0 falhas. Novos na fase 4: `LoadReferencesTest` 20, `LoadRegionTest` 8, `RcuIndexTest` +4 (11 no total), `SessionManagerTest` +3 (16 no total). Os 59 anteriores continuam passando |
| GameTests do RCU, da pilotagem e do carregamento | `runGameTest` | 42 testes registrados (34 das fases 1 a 3 e 8 novos da fase 4). Depois da correção da intermitência (ver "Problemas encontrados", item 1), os 42 passaram em 8 de 8 execuções seguidas |

## Cenários

Os testes de carregamento ficam em `src/gametest/.../LoadingTests.java`. Cada um tem o próprio lote, começa e termina limpando fixture, sessões, pedidos do loader e sobrescritas de configuração. Os valores de configuração são trocados por `LoadingConfig.override`.

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 1 | Início em sublevel descarregado | O sublevel é montado, tem o último chunk registrado no índice e é descarregado (fixture e force ticket do teste removidos, `level.save`). O piloto abre em `LOADING`, sem roteamento e com referência. O loader o localiza e carrega (`LOADED`, 1 force-load), a sessão passa a `ACTIVE`, o roteador só liga depois disso e o receptor do sublevel recebe 15 | `aPilotOnAnUnloadedSublevelWaitsThenConnectsOnceItLoads` | Passou |
| 2 | Referência compartilhada e graça | Dois pilotos na mesma instalação: 2 referências, 1 pedido, 1 force-load, ao menos 1 ticket de região. Fechar um mantém o pedido; fechar o último inicia a graça sem soltar tickets. Uma sessão nova durante a graça a cancela e o pedido sobrevive. Fechada a última, após `gracePeriodTicks` (20) pedidos, tickets de região, force-loads e referências voltam a 0. O diagnóstico `/create_rc loading` lista o sublevel | `sessionsOnTheSameSublevelShareOneRequestUntilTheGracePeriodEnds` | Passou |
| 3 | Cota por jogador | Com `maxSublevelsPerPlayer` = 1, o segundo sublevel do mesmo jogador é recusado com `LOAD_LIMIT_REACHED`, sem sessão nem referência. Uma segunda sessão no sublevel que ele já mantém é aceita | `thePerPlayerQuotaRefusesASecondSublevelWithoutLeavingASession` | Passou |
| 4 | Cota global | Com `maxSublevelsGlobal` = 1, um segundo jogador entra no sublevel já carregado (não usa vaga global) e um terceiro sublevel é recusado com `LOAD_LIMIT_REACHED`. Duas sessões, uma referência por sessão, um sublevel pedido | `theGlobalQuotaCountsEachSublevelOnce` | Passou |
| 5 | Logout | O logout fecha a sessão com `LOGOUT`, libera a referência no mesmo tick, inicia a graça e, depois dela, pedidos e tickets voltam a 0 | `loggingOutReleasesTheReferenceAndStartsTheGracePeriod` | Passou |
| 6 | Carregamento remoto desligado, destino descarregado | Com `remoteLoading` falso, iniciar em sublevel descarregado devolve `LOADING_DISABLED`, sem sessão, pedido nem referência | `disablingRemoteLoadingRefusesAnUnloadedSublevelButNotALoadedOne` | Passou |
| 7 | Carregamento remoto desligado, destino carregado | A sessão abre e fica `ACTIVE` sem referência e sem pedido | `withRemoteLoadingDisabledALoadedSublevelStillConnectsWithoutARequest` | Passou |
| 8 | Instalação estática | `admit` devolve `NOT_NEEDED`; a pilotagem é recusada (`STATIC_UNSUPPORTED`); uma sessão aberta direto pelo `SessionService` não toma referência. Nenhum pedido nem ticket é criado | `aStaticInstallationNeverCreatesARequest` | Passou |

Não exercitados por GameTest: falha do sublevel (`DESTINATION_LOST`), split e merge com a referência acompanhando o novo sublevel, desligar `remoteLoading` com sessões abertas, geração de terreno proibida, reuso da referência na reconexão e reinício real do servidor. Os dois primeiros têm lógica em `LoadingService` (`follow` e `failLost`) e dependem de montar e desmontar sublevels no meio do teste.

## Problemas encontrados durante a validação

1. **Intermitência nos GameTests de pilotagem da fase 3, anterior a esta fase, agora corrigida.** Antes da correção, de 1 a 4 testes de pilotagem falhavam na maioria das execuções (`stoppingRemovesTheRemoteInputInTheSameTick`, `revokingAccessEndsThePilotAsAccessRevoked`, `aControllerReachesAnInstallationInAnotherDimension`, `aPilotEndingLeavesTheOtherPilotsInputInPlace`, `aControllerReachesOnlyItsOwnInstallation`), sempre com "expected 15 but was 0". O mesmo acontecia no commit `2c86e78`, sem nenhum arquivo da fase 4. Um diagnóstico temporário mostrou o receptor do veículo **fora de qualquer rede** do Redstone Link, embora vivo e na frequência certa. Foram três causas:
   - **Rede do Create.** `RedstoneLinkNetworkHandler.updateNetworkOf` remove para sempre todo link cujo `isAlive()` é falso naquele instante. Logo depois da montagem do Sable, o receptor recém-colocado no plot pode falhar nessa checagem por um tick, quando outro link da mesma frequência atualiza a rede. A partir daí ele não ouvia mais nada, nem o próprio Create. Correção: `control/LinkRevival`, com um `@WrapOperation` em `isAlive()` dentro de `updateNetworkOf`, guarda os links descartados e os recheca por até 20 ticks. O link que estiver vivo volta para a rede, e o que continuar morto é esquecido.
   - **Binding tardio.** Uma sessão que ficava ACTIVE antes de o índice conhecer o sublevel do RCU nunca era ligada ao roteador, porque a checagem por tick só fazia `retarget`, que ignora sessões sem binding. `PilotLink.check` agora chama `bind`, que liga a sessão ou a move de alvo.
   - **Sublevel desconhecido logo após a montagem.** No `endMove`, o sublevel de destino às vezes ainda não está registrado, e o índice só o conhecia na varredura seguinte (até 20 ticks depois). `RcuRegistry.endMove` agora agenda uma reconciliação para o tick seguinte.
   - Nos três testes em que o piloto começa logo depois da montagem, a primeira leitura positiva passou de "10 ticks fixos" para "esperar até o sinal chegar", porque a ativação aguarda a instalação ficar pronta (fase 4). As checagens de "zero no mesmo tick" continuam exatas.

2. **Estado entre testes.** Os GameTests da fase 3 agora também abrem referências de carregamento, que ficam em graça depois do teste. `RcuScene.releaseAll()` passou a limpar as sobrescritas de `LoadingConfig`, e os testes de carregamento chamam `LoadingService.onServerStopping` no início e no fim para zerar pedidos, tickets e referências. Sem isso, um teste que falhava deixava a configuração alterada para o seguinte.
3. **Nenhum defeito encontrado no código principal da fase 4** pelos testes novos. As alterações no código principal feitas durante a validação são as do item 1, mais o comando `/create_rc loading` e as chaves de idioma, que fazem parte da entrega.

## Limitações conhecidas

- **Sem cliente real.** Os GameTests chamam `PilotActivity` e `SessionService` diretamente, com `FakePlayer`. Não foram vistos: a mensagem de recusa (`loading_disabled`, `load_limit_reached`), a saída do `/create_rc loading` e o comportamento em jogo.
- **Geração de terreno (F4-06).** Com a geração desligada, as bordas da região ainda podem gerar chunks. Terreno inédito sob uma estrutura em movimento não foi exercitado.
- **Estruturas grandes e alta velocidade.** Sem medição. A distância dos tickets e a antecipação seguem as fórmulas de `LoadRegion` (cobertas por testes unitários, não por movimento real).
- **Reinício.** A ausência de restauração é por construção (F4-10); não houve reinício real de servidor.
- **Reconexão.** O reuso da referência por uma sessão interrompida não tem teste dedicado.
- **Cota por jogador.** Com só pilotagem, é difícil atingi-la: iniciar outra instalação encerra a anterior. O teste abre sessões direto pelo `SessionService`. O caso com FPV fica para a fase 6.
- **Origem da localização.** O teste 1 prova o carregamento a partir de um sublevel descarregado, mas não distingue em qual das origens (holding do Sable ou último chunk do índice) o loader o encontrou.
- **Valores provisórios (D08).** Cotas, raio, antecipação, graça e timeout de carregamento são os do PRD, sem medição de custo.
- **Recursos provisórios.** Nenhum modelo, bloco ou textura novo.

## Como reproduzir

```powershell
.\gradlew.bat build --no-daemon --no-parallel --console=plain
```

```powershell
.\gradlew.bat runGameTest
```

```powershell
.\gradlew.bat test
```

Em jogo, com o cliente, ainda falta validar: um veículo descarregado que carrega ao iniciar a pilotagem; o retorno depois de reiniciar o servidor; a liberação depois do grace period; e `/create_rc loading` com sessões reais.
