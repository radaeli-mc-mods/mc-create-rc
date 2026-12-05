# Validação da fase 3 — Pilotagem com Linked Controller

**Estado:** implementada — aguardando validação em jogo
**Data:** 2026-12-02
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 3
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 3 — pilotagem com Linked Controller" (F3-01 a F3-11)

## Ambiente

- Windows 11 Pro 10.0.26200, Java 21
- Minecraft 1.21.1, NeoForge 21.1.236
- Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5 (Sable Companion 1.6.0)
- Gradle 8.11.1, ModDevGradle 2.0.144
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build com as flags de CI | `build --no-daemon --no-parallel --console=plain` | Passou (`BUILD SUCCESSFUL`) |
| Testes unitários | incluídos no `build` | 59 passaram, 0 falhas. Novos na fase 3: `RemoteInputBookTest` 9, `ActiveControllerRuleTest` 3, `PilotOutputRuleTest` 2. Os 45 restantes são das fases 1 e 2; `SessionManagerTest` (13) foi ampliado nesta fase |
| GameTests do RCU e da pilotagem | `runGameTest` | 34 de 34 passaram: 16 das fases 1 e 2, 18 novos da fase 3 |
| GameTests da fase 0 (POC) | `runPocGameTest` | 6 de 6 passaram |

Os GameTests desta tabela são a execução após as correções descritas em "Problemas encontrados durante a validação".

## Cenários

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 1 | Roteamento para a própria instalação | Com sessão aberta, só o receptor da instalação alvo recebe 15. Sem sessão, o controle age como o do Create: só o receptor local acende. O vizinho em outro sublevel e o receptor no chão ficam em 0. Soltar o botão zera tudo | `aControllerReachesOnlyItsOwnInstallation` | Passou |
| 2 | Instalação em outra dimensão | Piloto no Overworld controla instalação no Nether. O receptor do Nether recebe 15 e o piloto não muda de dimensão | `aControllerReachesAnInstallationInAnotherDimension` | Passou |
| 3 | Queda de uma sessão | Com dois pilotos na mesma instalação, parar um deixa a entrada do outro. Com os dois soltos, zera | `aPilotEndingLeavesTheOtherPilotsInputInPlace` | Passou |
| 4 | Parada | A entrada sai no mesmo tick da parada, e a sessão deixa de ser roteada | `stoppingRemovesTheRemoteInputInTheSameTick` | Passou |
| 5 | Timeout | Sem heartbeat, a sessão encerra com `TIMEOUT` e a entrada zera no mesmo tick | `aPilotWithoutHeartbeatsEndsAndLosesItsInput` | Passou |
| 6 | Heartbeat | Heartbeats a cada 10 ticks mantêm a sessão ativa por mais de 120 ticks | `heartbeatsKeepAPilotAlive` | Passou |
| 7 | Controle retirado | Sem o controle na mão, a sessão encerra com `EQUIPMENT_REMOVED` | `removingTheControllerEndsThePilotAsEquipmentRemoved` | Passou |
| 8 | Controle trocado | Outro controle na mão encerra a sessão com `ITEM_CHANGED` | `replacingTheControllerEndsThePilotAsItemChanged` | Passou |
| 9 | RCU quebrado | Quebrar o bloco encerra o piloto com `RCU_DESTROYED` | `breakingTheRcuEndsItsPilot` | Passou |
| 10 | Morte | A morte encerra o piloto com `DEATH` | `dyingEndsThePilot` | Passou |
| 11 | Logout | O logout encerra o piloto com `LOGOUT` e não deixa sessão | `loggingOutEndsThePilot` | Passou |
| 12 | Controle sem vínculo | Início recusado com `NOT_PAIRED`, sem sessão | `anUnboundControllerStartsNothing` | Passou |
| 13 | Instalação estática | Recusada com `STATIC_UNSUPPORTED` até a decisão D05 | `aStaticInstallationIsRefusedUntilDecisionD05` | Passou |
| 14 | Espectador | Recusado com `DENIED`, sem sessão | `aSpectatorCannotPilot` | Passou |
| 15 | Segundo início | Um novo início na mesma instalação renova a sessão (`ALREADY_OPEN`) e não abre duplicata | `aSecondStartOnTheSameInstallationRenewsInsteadOfOpeningAnother` | Passou |
| 16 | Saída de redstone | 0 enquanto a sessão conecta; 15 com piloto ativo; 0 depois da parada | `theRcuPowersItsNeighboursOnlyWhileAPilotIsActive` | Passou |
| 17 | Saída com dois pilotos | 15 enquanto restar um piloto; 0 quando o último para | `twoPilotsOnOneInstallationKeepThePowerUntilTheLastOneStops` | Passou |
| 18 | Revogação de acesso | Com o piloto ativo, o dono tira o jogador da lista compartilhada. A verificação de cada tick encerra a sessão com `ACCESS_REVOKED`, sem ação do teste, e a entrada zera | `revokingAccessEndsThePilotAsAccessRevoked` | Passou |

## Problemas encontrados durante a validação

1. **Registro do Create quebrado.** Um mixin em `LinkedControllerInputPacket` impedia o servidor de subir ("Found unused register callbacks"). Correção: o mixin foi removido, e a entrada passou para `LinkedControllerServerHandler.receivePressed` (HEAD). Ver F3-02.
2. **Alcance nativo pelo Sable.** Um controle segurado perto de uma instalação em sublevel a energizava sem piloto, e os testes de parada e timeout ficavam com a saída presa em 15. A causa é a projeção dos receptores de sublevel feita pelo Sable antes da comparação de alcance. Decisão: manter, como comportamento normal de Create com Sable (F3-11). Os testes que medem só o roteador põem o piloto a 600 blocos da instalação.
3. **Vazamento entre testes.** Um teste que falhava não limpava sessões nem entradas, e o seguinte encontrava duplicatas. Correção: `RcuScene.releaseAll()` também limpa o roteador, e cada teste de pilotagem começa chamando `releaseAll()`.
4. **Verificação precoce quebrava a reconexão.** A checagem de pilotos valia também para sessões em `CONNECTING` e `INTERRUPTED`, o que impediria a reconexão. Correção: a checagem vale só para sessões `ACTIVE`.
5. **Sessões de `FakePlayer` saíam como `LOGOUT`.** Jogadores falsos não estão na lista do servidor. Correção: `SessionRegistry.HOLDERS` serve de fallback para encontrar quem abriu a sessão.
6. **Identidade do RCU lida tarde demais.** O fixture lia a identidade depois da montagem, quando a posição já tinha mudado. Correção: a identidade é guardada em `awaitReady()`.
7. **Falha intermitente de roteamento para o Nether.** Uma execução durante o desenvolvimento falhou e a seguinte passou, sem mudança no teste. A causa foi isolada e corrigida na fase 4: links do Create descartados da rede durante a montagem do Sable e um binding tardio do roteador (ver `VALIDACAO-FASE-4.md`, "Problemas encontrados", item 1).

## Limitações conhecidas

- **Sem cliente real.** Os GameTests chamam `PilotActivity` e `LinkedControllerInputPacket.handle` diretamente, com `FakePlayer`. Não foram validados: o rastreador do cliente que envia `START`, `HEARTBEAT` e `STOP`; a mensagem na barra de ação; o tooltip do controle; e o uso do controle no cliente.
- **Alcance nativo de controles segurados (F3-11).** Mantido de propósito. Em jogo, confirmar com um controle sem vínculo que o efeito perto de uma instalação em sublevel é o mesmo.
- **Controle físico simultâneo com remoto.** O plano pede essa composição, mas não há teste dedicado. A regra de máximo está no `combine` do roteador e não foi exercitada com um transmissor real.
- **Instalações estáticas recusadas.** Depende da decisão D05.
- **FPV não existe ainda.** A regra de que observadores não contam como pilotos está coberta por `PilotOutputRuleTest` e pela ordem de `refusalFor`.
- **Lectern.** A segurança depende de o cliente enviar `STOP` antes de qualquer pressionamento no lectern. Não validado em jogo.
- **Só Linked Controller.** Tweaked Controllers e gamepad ficam para depois.
- **Sem carregamento de chunks (fase 4).** Os destinos são carregados pelo próprio ambiente de teste.
- **Limites e timeouts provisórios (D08).** `ACTIVITY_TIMEOUT_TICKS` 60, `HEARTBEAT_INTERVAL_TICKS` 10, `TIMEOUT_TICKS` 30 das entradas. Não medidos.
- **Recursos provisórios.** Nenhum modelo, bloco ou textura novo. O controle é o item do Create.

## Como reproduzir

```powershell
.\gradlew.bat build
```

```powershell
.\gradlew.bat runGameTest
```

```powershell
.\gradlew.bat runPocGameTest
```
