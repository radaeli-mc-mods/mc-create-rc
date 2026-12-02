# Validação da fase 2 — Pairing, permissões e base de sessões

**Estado:** implementada — aguardando validação em jogo
**Data:** 2026-12-01
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 2
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 2 — pairing, permissões e sessões" (F2-01 a F2-10)

## Ambiente

- Windows 11 Pro 10.0.26200, Java 21
- Minecraft 1.21.1, NeoForge 21.1.236
- Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5 (Sable Companion 1.6.0)
- Gradle 8.11.1, ModDevGradle 2.0.144
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build com as flags de CI | `build --no-daemon --no-parallel --console=plain` | Passou. Compila o código principal, os GameTests, a POC e os testes; `verifyPinnedDependencies` conferido |
| Testes unitários | incluídos no `build` | 42 passaram. Novos na fase 2: `PairingRulesTest` 5, `RcuAccessTest` 5, `SessionManagerTest` 10, `SessionStateTest` 5. Da fase 1: `AccessModeTest` 2, `RcuIndexTest` 7, `RcuReconcilerTest` 8 |
| GameTests do RCU | `runGameTest` | 16 de 16 passaram: 6 da fase 1 e 10 novos (pairing 2, acesso 2, sessão 6) |
| GameTests da fase 0 (POC) | `runPocGameTest` | 6 de 6 passaram |

Os GameTests desta tabela são a execução após a correção descrita em "Problema encontrado durante a validação".

## Cenários

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 1 | Vínculo por Shift | Shift + botão direito no RCU vincula o controller da mão principal. Sem Shift, o clique não é reivindicado pelo pairing | `shiftClickBindsAControllerReplacesTheBindingAndKeepsTheRestOfTheItem` | Passou |
| 2 | Substituição | Vincular outro RCU troca o UUID. Repetir o mesmo RCU não altera nada. O nome customizado do item permanece | idem | Passou |
| 3 | Privado e persistência do item | Estranho não vincula a RCU privado. O dono vincula. O vínculo sobrevive a codificar e decodificar o item | `aStrangerCannotPairWithAPrivateInstallationAndTheBindingSurvivesSaving` | Passou. Ida e volta do NBT do item, não reinício de servidor |
| 4 | Modo e dono | Estranho não altera o modo, mas lê com `show`. Dono altera, e a mudança vai ao índice e ao bloco. Estranho não volta o modo para público | `onlyTheOwnerChangesTheModeAndAStrangerIsRefused` | Passou |
| 5 | Compartilhado e revogação | Nome desconhecido é recusado em `allow`. Modo compartilhado permite o jogador listado. Revogar fecha a sessão aberta com `ACCESS_REVOKED` | `sharingAllowsAListedPlayerAndRevokingEndsTheirSession` | Passou. A lista foi definida no registro, não por nome (ver limitações) |
| 6 | Recusas antes da sessão | Estranho em RCU privado: `DENIED`. Controller sem vínculo: `NOT_PAIRED`. FPV: `UNSUPPORTED_EQUIPMENT`. RCU desconhecido: `UNKNOWN_RCU`. Nenhuma sessão criada | `refusalsHappenBeforeAnySessionExists` | Passou |
| 7 | Timeout | Sessão que não conecta encerra com `TIMEOUT` após 200 ticks | `aSessionThatNeverConnectsTimesOut` | Passou |
| 8 | Limite por jogador | A quinta sessão do mesmo jogador é recusada com `LIMIT_REACHED`. A contagem fica em 4 | `aPlayerIsLimitedToTheProvisionalNumberOfSessions` | Passou |
| 9 | Logout | O evento de logout encerra as sessões do jogador com `LOGOUT` | `loggingOutEndsTheSession` | Passou |
| 10 | RCU quebrado | Quebrar o bloco encerra as sessões dele com `RCU_DESTROYED` | `breakingTheRcuEndsItsSessions` | Passou |
| 11 | Reconexão | Sessão interrompida reconecta dentro da janela. Se o controller foi retirado durante a interrupção, a reconexão é recusada (`NOT_PAIRED`) e a sessão encerra com `EQUIPMENT_REMOVED` | `anInterruptedSessionReconnectsOnlyWhileTheControllerIsStillPaired` | Passou |
| 12 | Regras e transições | Criado, substituído, inalterado, negado e RCU desconhecido em pairing. Permissões por modo e lista. Transições de estado, timeout, janela de reconexão, cancelamento idempotente e resposta tardia | `PairingRulesTest`, `RcuAccessTest`, `SessionStateTest`, `SessionManagerTest` | Passou |

## Problema encontrado durante a validação

A primeira execução de `runGameTest` com os testes de acesso derrubou o servidor de teste com `NullPointerException`: `MinecraftServer.getProfileCache()` retorna `null` nesse servidor. O cache de perfis existe em servidores dedicados e em clientes, mas não no servidor de GameTest. `AccessCommands` dependia dele sem verificação, tanto em `allow`/`revoke` quanto na exibição de nomes em `show`.

Correção: `AccessCommands` consulta o cache por meio de `profileCache(server)`, que devolve um `Optional`. Sem cache, os nomes caem para a forma curta do UUID e nomes não são resolvidos. Em servidor dedicado, com o cache presente, o comportamento é o mesmo. Os testes de lista passaram a definir a lista diretamente pelo registro (`RcuRegistry.applyAccess`), e `allow`/`revoke` por nome ficaram para validação em jogo.

## Limitações conhecidas

- **Sem cliente real.** Os GameTests usam `FakePlayer`. Não foram validados: a mensagem na barra de ação do pareamento, o tooltip do controller, a experiência dos comandos `/create_rc rcu access` e o Shift + botão direito com o Create instalado no cliente.
- **Nomes não exercitados em GameTest.** `allow <nome>`, `revoke <nome>` e os nomes exibidos por `show` dependem do cache de perfis, ausente no servidor de teste. Validar em jogo com um jogador que já entrou no servidor.
- **Reinício real não exercitado.** A persistência é coberta pelo round-trip do item e do índice. O reinício do servidor dedicado exige aceitar o EULA, que não foi aceito em nome do usuário.
- **Seleção de câmera pendente.** Depende das câmeras (fases 5 e 7). A tarefa correspondente do plano permanece aberta.
- **Óculos.** O componente de vínculo é genérico, mas o item dos óculos e seu vínculo por Shift + botão direito só existem na fase 6. Hoje o único caminho de óculos testado é a recusa `UNSUPPORTED_EQUIPMENT`.
- **Sessões não conduzem entrada nem carregam destino.** Pilotagem (fase 3) e carregamento (fase 4) não existem, então uma sessão aberta fica em `CONNECTING` até expirar. `DESTINATION_UNAVAILABLE` existe, mas não foi exercitado em GameTest, pois exigiria um índice apontando para um bloco não carregado.
- **Sem payloads de rede próprios.** Nenhum pacote customizado foi criado. A validação de remetente, item e alcance está nos caminhos de comando e de evento do servidor.
- **Limites provisórios.** 4 sessões por jogador e por tipo, e 32 no servidor (D08, não medidos). Ver F2-09 para a diferença com os limites de carregamento propostos.
- **Interface por comandos (D07).** Não há tela. Ver F2-03.
- **Operador configura qualquer RCU.** `mayConfigure` aceita operador (nível 2) mesmo quando o RCU tem dono. Ver F2-03.
- **Recursos provisórios.** Nenhum modelo, bloco ou textura novo. O controller é o item do Create, e o RCU usa os recursos provisórios da fase 1.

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
