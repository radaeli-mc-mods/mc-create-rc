# Validação da fase 9 — lifecycle, failsafe e edge cases

**Estado:** implementada — aguardando validação em jogo (o cliente não foi executado; sem reinício real do servidor dedicado)
**Data:** 2026-12-10
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 9
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 9 — lifecycle, failsafe e edge cases" (F9-01 a F9-13)

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução
- Jogadores são `FakePlayer`; morte, logout, mudança de dimensão e respawn são eventos do NeoForge postados pelo teste
- O cliente do jogo **não** foi executado

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Linha de base (antes da fase) | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 62 required tests passed" |
| Build e testes unitários | `build --no-daemon --no-parallel --console=plain` | Passou |
| GameTests sem mods opcionais | `runGameTest` | "All 75 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 75 required tests passed" |

A fase acrescentou 13 GameTests (`StructureChangeTests`, 6; `SessionRecoveryTests`, 7) e testes unitários em `RcuAliasTest` (6), `RcuMergeRulesTest` (4), `FailureBudgetTest` (3), um caso em `RcuReconcilerTest` e um em `SessionManagerTest`.

## Cenários

### GameTests de estrutura (`StructureChangeTests`)

Montagem, desmontagem, split e merge usam as primitivas do próprio Sable (`assembleBlocks`, `moveBlocks`, e a divisão automática ao quebrar o bloco que liga duas partes).

| # | Cenário | Resultado |
|---|---|---|
| 1 | Split com piloto e FPV: o RCU segue o bloco; a câmera que se separou some da instalação e a vista passa para a que ficou; as duas referências vão para o novo sublevel; um único pedido de carregamento e um force ticket depois da graça | Passou |
| 2 | Merge de dois veículos, cada um com piloto e observador: um RCU sobrevive, o outro vira alias; quatro sessões continuam `ACTIVE` no sobrevivente; um pedido de carregamento; os dois receptores recebem 15; só o bloco sobrevivente fica `POWERED`; o item antigo abre sessão no sobrevivente sem ser reescrito; o bloco aposentado recusa pairing; o alias sobrevive ao round-trip do `SavedData`; desmontar depois não registra o bloco aposentado | Passou |
| 3 | Montar um veículo com dois RCUs não é merge | Passou |
| 4 | Desmontagem com piloto e FPV: identidade preservada; piloto encerrado com `DISASSEMBLED`; saída e receptor em 0; referência, pedido, tickets de região e force tickets liberados; a vista (câmera sem link estático) encerra ao fim da janela de reconexão | Passou |
| 5 | FPV estático que é montado e desmontado: a sessão continua `ACTIVE` na mesma câmera; ganha referência ao montar e a devolve ao desmontar; câmera estática não carrega chunk | Passou |
| 6 | Sublevel destruído (removido pelo Sable) com dois pilotos e um observador: entrada do índice removida, as três sessões com `RCU_DESTROYED`, nada sobra | Passou |

### GameTests de sessões (`SessionRecoveryTests`)

| # | Cenário | Resultado |
|---|---|---|
| 7 | Dois pilotos e dois observadores: morte de um piloto, logout de um observador e revogação de acesso encerram só as sessões atingidas; relatos atrasados não reabrem nada; ao fim, zero referências, pedidos, tickets e viewers | Passou |
| 8 | Piloto ainda em `LOADING`: perder o controle encerra com `EQUIPMENT_REMOVED` e libera a referência; um carregamento que nunca termina encerra a sessão e libera tudo | Passou |
| 9 | Mudança de dimensão e respawn: a vista é interrompida e volta no tick seguinte com a mesma referência; o alcance estendido cai e volta junto; uma vista encerrada não reabre | Passou |
| 10 | Falha de streaming: três tentativas, depois `DESTINATION_LOST`; sem reabertura | Passou |
| 11 | Reinício simulado (handlers de parada do servidor): nenhuma sessão ou carregamento volta sozinho; vínculo e índice preservados; um novo uso abre normalmente | Passou |
| 12 | RCU salvo como `POWERED` sem piloto é desligado pela varredura (até 20 ticks) | Passou |
| 13 | Instalação estática que deixa de ser carregada: o chunk descarrega apesar da vista aberta, a sessão encerra com `TIMEOUT` e nada é carregado à força | Passou |

Troca de item (`ITEM_CHANGED`), heartbeat perdido (`TIMEOUT`, que cobre a perda abrupta de conexão), espectador, bloco do RCU destruído e destino descarregado já eram cobertos pelos GameTests das fases 1 a 8, que continuam passando.

## Destino de cada recurso por caminho

"Referência liberada" quer dizer que o sublevel entra no período de graça (`gracePeriodTicks`) e depois perde os tickets, se nenhuma outra sessão o usa. "Perspectiva" é o que o jogador volta a ver; no cliente isso não foi verificado.

| Caminho | Vínculo no item | Sessões | Sinal remoto | Referência | Tracking | Perspectiva |
|---|---|---|---|---|---|---|
| Montagem | Preservado | FPV segue; piloto não existe em instalação estática | — | Adquirida dentro das cotas | Ticket de vista se a câmera foi para o sublevel | Mesma câmera |
| Desmontagem | Preservado | Piloto: `DISASSEMBLED`. FPV: segue se houver câmera estática ligada; senão interrompe e encerra | Removido no mesmo tick; saída 0 | Liberada | Ticket de vista removido | Câmera ligada, ou volta ao jogador |
| Split | Preservado | Seguem | Roteia para o novo sublevel | Migra | Segue a câmera | Mesma câmera, ou a próxima da instalação |
| Merge | Preservado; resolve pelo alias | Passam ao sobrevivente; permissão reavaliada pelo sobrevivente | Compõe pelo máximo | Migra para o sublevel resultante, sem duplicar | Segue | Câmera da instalação resultante |
| Bloco ou sublevel destruído | Fica no item e não resolve | `RCU_DESTROYED` | Removido | Liberada | Removido | Volta ao jogador |
| Troca ou remoção do item/óculos | Preservado no item | `ITEM_CHANGED` / `EQUIPMENT_REMOVED`, em qualquer estado | Removido | Liberada | Removido | Volta ao jogador |
| Morte | Segue o item | `DEATH` | Removido | Liberada | Removido | Volta ao jogador |
| Logout | Preservado | `LOGOUT` | Removido | Liberada | Removido | — |
| Perda abrupta de conexão | Preservado | `LOGOUT`, ou `TIMEOUT` do piloto após 60 ticks sem heartbeat | Removido; entradas expiram em 30 ticks | Liberada | Removido | — |
| Revogação | Preservado, sem efeito | `ACCESS_REVOKED` | Removido | Liberada | Removido | Volta ao jogador |
| Destino descarregado | Preservado | `INTERRUPTED` por até 100 ticks, depois encerrada | Removido enquanto interrompida | Mantida até encerrar | Parado | Tela de sinal |
| Carregamento que não termina | Preservado | `DESTINATION_LOST` ou `TIMEOUT` | Nunca ativado | Liberada | Nunca aberto | Volta ao jogador |
| Mudança de dimensão | Preservado | Piloto segue; FPV interrompe e reconecta | Alcance estendido cai e volta | Mantida | Reaberto | Reaberta |
| Falha de tracking | Preservado | `INTERRUPTED`, 3 tentativas, depois `DESTINATION_LOST` | Alcance estendido cai junto | Mantida até encerrar | Reaberto ou removido | Reaberta ou volta ao jogador |
| Reinício do servidor | Preservado (item, bloco, índice, aliases) | Nenhuma restaurada | Saída `POWERED` residual corrigida | Nenhuma | Nenhum | — |

## Problemas encontrados durante a implementação

1. **A referência de carregamento não acompanhava a estrutura.** Uma sessão aberta antes da montagem nunca ganhava referência, e a que perdia a sua numa desmontagem não a recuperava.
2. **O piloto continuava ativo depois da desmontagem**, com a saída do RCU em 15.
3. **Sessões em `LOADING` ou `INTERRUPTED` não eram revalidadas**: mantinham o veículo carregado para quem já tinha perdido o controle ou o acesso.
4. **RCU `POWERED` preso depois de um reinício**, sem sessão por trás.
5. **Sublevel destruído deixava o RCU no índice** para sempre.
6. **Câmera estática continuava com ticket** depois de a instalação ser desmontada.
7. **Uma exceção no mini-tracker derrubava o tick do servidor.**
8. **Uma vista estática aberta mantinha o chunk carregado para sempre** (existia desde a fase 5). `Level.getBlockState`/`getBlockEntity` colocam um ticket temporário de um tick no chunk lido; ler a câmera e o RCU a cada tick renovava o ticket indefinidamente. Essas leituras passaram a usar `loading/LoadedBlocks`. Encontrado pelo cenário 13.

## Não exercitados

- **Cliente:** a volta à perspectiva do jogador em cada caminho; as mensagens na barra de ação (merge, desmontagem, RCU aposentado); a vista reabrindo depois de uma mudança de dimensão; o cliente desistindo da vista depois de 100 ticks de falha no mundo remoto.
- **Falha de renderização:** só a falha no tick do mundo remoto é contada; uma exceção dentro de `renderLevel` não é tratada.
- **Reinício real do servidor dedicado:** exige aceitar o EULA, que não foi aceito em nome do usuário. O cenário 11 chama os handlers de parada no mesmo processo, e o `SavedData` é testado por round-trip.
- **Merge pela "merging glue" do Simulated em jogo:** o teste usa `moveBlocks`, a primitiva que ela usa.
- **Desligar `remoteLoading` ou esgotar cotas no meio de uma sessão que muda de sublevel:** sem cenário próprio.
- **Dois jogadores reais** e queda de rede de verdade.

## Limitações conhecidas

- **O sorteio do merge pode entregar um veículo ao RCU de outro jogador.** Quem une o próprio veículo ao de outro tem chance de ficar com o controle do conjunto. É o comportamento pedido pelo PRD 7.4; convém confirmar o contrato D06 em jogo.
- Pairing num bloco aposentado devolve o resultado "RCU desconhecido", com uma mensagem própria.
- Um bloco aposentado continua no mundo como bloco comum; para virar instalação é preciso quebrá-lo e colocá-lo de novo.

## Como reproduzir

```powershell
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
.\gradlew.bat runGameTest -Pintegrations=tweaked,curios,ftbchunks
```

Em jogo (`.\gradlew.bat runClient`): abrir o FPV e pilotar um veículo, dividi-lo, colar dois veículos com "merging glue", desmontar com o piloto ativo, trocar de dimensão com a vista aberta e reiniciar o servidor com uma sessão ativa.
