# Validação da fase 6 — FPV Goggles e sessões independentes

**Estado:** implementada — aguardando validação em jogo (o cliente não foi executado)
**Data:** 2026-12-05
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 6
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 6 — FPV Goggles e sessões independentes" (F6-01 a F6-09)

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
| Testes unitários | incluídos no `build` | 115 passaram, 0 falhas. A fase 6 não acrescentou testes unitários: a lógica nova depende de itens, eventos e jogadores |
| GameTests | `runGameTest` | 56 testes registrados (50 das fases 1 a 5, 3 do item e 3 de sessão com os óculos). Com o código final, os 56 passaram em 4 de 4 execuções seguidas (e em 7 de 7 antes, com uma mudança extra no `LinkRevival` que depois foi revertida por não ter efeito comprovado; ver "Problemas encontrados", item 2) |

## Cenários

### Item (`GogglesTests`)

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 1 | Vínculo | Shift + botão direito no RCU vincula os óculos; um jogador sem acesso não vincula | `shiftClickBindsGogglesAndADeniedPlayerCannot` | Passou |
| 2 | Slot | Só o slot de capacete conta como óculos usados; na mão não contam | `onlyTheHelmetSlotCountsAsWornGoggles` | Passou |
| 3 | Não é controller | Óculos vinculados na mão não abrem nem mantêm pilotagem | `boundGogglesInHandNeverPilot` | Passou |

### Sessão com os óculos (`GogglesSessionTests`)

A tecla é simulada chamando `FpvService.toggle`, que é o que o `TOGGLE` do cliente executa no servidor.

| # | Cenário (verificação do plano) | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 4 | Tecla, saídas e inventário | Sem óculos, com óculos na mão ou sem vínculo, a tecla não abre nada; usar os óculos sem apertar a tecla não abre nada; a tecla abre a sessão (`ACTIVE`, tracker aberto); container aberto durante o FPV é fechado pelo servidor, e fora do FPV abre normalmente; a tecla de novo encerra (`VOLUNTARY`); tirar os óculos encerra (`EQUIPMENT_REMOVED`); óculos vinculados a outro RCU encerram (`ITEM_CHANGED`); morte encerra (`DEATH`) e não deixa observador no tracker | `theKeyOpensFromWornGogglesAndEveryExitRestoresTheView` | Passou |
| 5 | Piloto sem óculos; observador sem controller; piloto e observador distintos; mesma pessoa nos dois | Piloto (só controller), observador (só óculos) e o próprio piloto com óculos ficam ativos ao mesmo tempo no mesmo veículo, com referência de carregamento; sair do FPV não encerra a pilotagem nem o outro observador; sair da pilotagem não encerra o observador nem cria sessão de piloto para ele | `pilotingAndObservingAreIndependentSessions` | Passou |
| 6 | D02 e cancelamento durante a conexão | Com o veículo descarregado, um observador sozinho abre a sessão em `LOADING` e pede o carregamento; a tecla durante a conexão encerra a sessão, sem deixar referência nem tracker; a tecla de novo carrega o veículo e a sessão fica `ACTIVE` com o tracker aberto | `anObserverAloneLoadsAnUnloadedVehicleAndCanCancelWhileItLoads` | Passou |

### Não exercitados

- **Dano sem encerramento:** o `FakePlayer` é invulnerável. Nenhum caminho do mod encerra o FPV por dano: só morte, logout, equipamento, vínculo, acesso, RCU e timeout.
- **Retorno de outra dimensão:** o corpo mudar de dimensão não fecha a sessão FPV (não há regra para isso), mas não há teste.
- **Cliente:** tecla, recusa de telas no cliente, descarte de `Start` atrasado, restauração da perspectiva e mensagens na barra de ação.
- **Logout:** coberto pelo caminho genérico de sessões da fase 2 (`SessionRegistry.onPlayerLoggedOut`), sem teste específico de FPV.

## Problemas encontrados durante a validação

1. **Teste antigo de recusa de FPV.** `RcuSessionTests` esperava `UNSUPPORTED_EQUIPMENT` para qualquer FPV (comportamento da fase 2). Agora a recusa é `NO_GOGGLES`. O teste foi atualizado.
2. **Intermitência residual nos GameTests de pilotagem.** Depois das correções da fase 4, ainda havia falhas raras com "expected 15 but was 0". Foram duas causas, ambas nos testes:
   - Nos testes que esperam o sinal em vez de ler após 10 ticks fixos, a espera podia passar do timeout de atividade (60 ticks), porque os pilotos falsos não mandavam heartbeat como um cliente real faz. As sessões expiravam no meio do teste. `PilotScene.Holding.withHeartbeats` agora os manda nesses testes. O teste de timeout continua sem heartbeats.
   - `aControllerReachesOnlyItsOwnInstallation`, que monta dois veículos no mesmo tick e lia o receptor 10 ticks depois de iniciar o piloto. A ativação espera a instalação ficar pronta (fase 4), e às vezes leva mais que isso. A leitura passou a esperar o sinal: em 7 execuções seguidas, o sinal sempre chegou. Uma extensão do `LinkRevival` para links removidos por `removeFromNetwork` foi tentada antes e não mudou nada, por isso foi revertida.
   - Ficou sem explicação uma observação anterior: um receptor de veículo fora da rede do Create sem ter passado pelo descarte por `isAlive`. Ela não se repetiu nas execuções finais.
3. **Compilação incremental corrompida** por duas execuções do Gradle ao mesmo tempo (as classes do código principal sumiram com `compileJava` marcado como atualizado). Resolvido com `compileJava --rerun`. Não é um defeito do mod.

## Limitações conhecidas

- **Sem cliente real.** É o principal ponto a validar em jogo, junto com o que a fase 5 deixou.
- **Curios** não é suportado.
- **Mouse:** o mouse continua girando o corpo durante o FPV; a câmera não o segue.
- **Sem HUD** (fase 7). O feedback é só a barra de ação.
- **Recursos provisórios:** os óculos usam a textura da luneta, e não aparecem na cabeça.

## Como reproduzir

```powershell
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
```

Em jogo: vincule os óculos ao RCU (Shift + botão direito no RCU), coloque-os no slot de capacete e aperte a tecla "Ligar/desligar FPV" (padrão `O`, em Controles > Create: RC).
