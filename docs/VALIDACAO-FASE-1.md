# Validação da fase 1 — RCU, identidade e persistência

**Estado:** implementada — aguardando validação em jogo
**Data:** 2026-12-01
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 1
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 1 — identidade e índice do RCU" (F1-01 a F1-09)

## Ambiente

- Windows 11 Pro 10.0.26200, Java 21
- Minecraft 1.21.1, NeoForge 21.1.236
- Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5 (Sable Companion 1.6.0)
- Gradle 8.11.1, ModDevGradle 2.0.144
- GameTests em servidor dedicado sem interface (`gameTestServer`), mundo em `runs/gametest`, apagado a cada execução

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build com as flags de CI | `build --no-daemon --no-parallel --console=plain` | Passou. Inclui compilação de gametest e POC e `verifyPinnedDependencies` (Create, Sable e Aeronautics conferidos por SHA-1) |
| Testes unitários | incluídos no `build` | 17 passaram (`AccessModeTest` 2, `RcuIndexTest` 7, `RcuReconcilerTest` 8) |
| GameTests do RCU | `runGameTest` | 6 de 6 passaram |
| GameTests da fase 0 (POC) | `runPocGameTest` | 6 lotes passaram |

Os testes unitários aparecem como `UP-TO-DATE` no build final. A última execução real foi às 17:28, e nenhuma fonte que eles cobrem mudou depois.

## Cenários

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 1 | Colocação | RCU colocado por um jogador recebe UUID, proprietário e modo `PUBLIC`. O índice registra a posição. Instalação estática não referencia sublevel | `placementAssignsIdentityAndIndexesTheLocation` | Passou |
| 2 | Destruição | Quebrar o bloco remove a entrada e libera a posição. Um RCU novo no mesmo lugar recebe identidade nova | `destroyingInvalidatesTheIdentityAndANewUnitGetsANewOne` | Passou |
| 3 | Cópia | Dados copiados para outra posição: a cópia recebe identidade nova, o original mantém a sua e a cópia herda o dono gravado no NBT | `aCopiedUnitGetsItsOwnIdentityAndTheOriginalKeepsIts` | Passou |
| 4 | Persistência | Entradas com todos os campos, inclusive os opcionais vazios, sobrevivem a salvar e recarregar. O índice vivo também | `theIndexSurvivesASaveAndReload` | Passou. Ida e volta em memória, não reinício de servidor |
| 5 | Montagem | `assembleBlocks` leva o RCU para o plot. A entrada passa a apontar o sublevel e a posição do plot. A posição do mundo deixa de pertencer a ele. Após 2 ticks, continua consistente | `assemblyMovesTheIdentityIntoTheSublevelAndDisassemblyBringsItBack` | Passou |
| 6 | Desmontagem | `moveBlocks` com transformação inversa tira a unidade do plot. A identidade se mantém, a entrada deixa de referenciar o sublevel e a posição do plot fica livre. Mesmo teste do cenário 5 | idem | Passou. Primitiva do Sable, não API pública de desmontagem (F1-08) |
| 7 | Diagnóstico | `/create_rc rcu at <pos>` confirma que índice e bloco estão de acordo. Um id inválido é recusado | `diagnosticsReportTheIndexAndTheBlockAgree` | Passou. `list` e `info <uuid>` não têm teste automatizado |

## Problema encontrado durante a validação

Com os testes em um único lote, a etapa de desmontagem falhava com `UnsupportedOperationException: Cannot change blocks in nonexistent plot holder`, lançada por `SubLevelAssemblyHelper.moveBlocks`.

A causa provável é o harness. Os testes de um mesmo lote rodam lado a lado, e `RcuScene` guarda chunks forçados e tickets de sublevel em listas estáticas. O `releaseAll` de um teste liberava os recursos do outro, e o plot perdia o chunk holder enquanto a desmontagem ainda estava em andamento.

A correção foi dar a cada teste o seu próprio lote, para que rodem um de cada vez. O comentário com essa razão está na classe `RcuIdentityTests`. Com essa mudança, os seis testes passaram.

Hipóteses descartadas antes:
- Mudar o destino da desmontagem para fora da pegada do sublevel: a falha continuou.
- Segurar o sublevel com um ticket de força do Sable (`COMMAND_FORCED`): a falha continuou. O ticket foi mantido porque segura o sublevel durante o teste, mas sua necessidade não foi isolada.
- Verificar o chunk holder do plot antes do movimento: ele estava presente.

O mecanismo não foi isolado por um experimento separado. A evidência é a mudança de lote seguida de seis testes verdes.

## Limitações conhecidas

- **Reinício real de servidor dedicado não exercitado.** `runServer` exige aceitar o EULA, e isso não foi feito em nome do usuário.
- **Sem jogadores reais.** Os GameTests usam `FakePlayer`. Comandos, feedback visual, tooltip, item, modelo e textura não foram validados em cliente. Os recursos são provisórios.
- **Varredura não julga plots descarregados.** Uma entrada de sublevel descarregado fica até o plot ser carregado e verificado (F1-05).
- **Cópia com o original descarregado.** O primeiro a carregar mantém a identidade e o outro recebe uma nova (F1-06).
- **Desmontagem em teste headless.** A primitiva do Sable foi exercitada sem física e sem jogadores. O comportamento em jogo com física não foi validado.
- **Comandos `list` e `info` sem teste automatizado.**
- **Split e merge fora desta fase.** Ficam para a fase 9, conforme D06.

## Divergência a conciliar

O registro da fase 0 em [ARQUITETURA.md](ARQUITETURA.md) diz "7 testes obrigatórios passaram". A execução de hoje mostra 6 lotes de POC: `loading_radius_2`, `loading_lifecycle`, `loading_control`, `loading_radius_1`, `routing_overworld` e `routing_nether`. A diferença não foi investigada.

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
