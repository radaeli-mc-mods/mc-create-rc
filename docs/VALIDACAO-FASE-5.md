# Validação da fase 5 — Streaming remoto e câmera virtual

**Estado:** implementada — aguardando validação em jogo (o cliente não foi executado)
**Data:** 2026-12-05
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 5
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 5 — streaming remoto e câmera virtual" (F5-01 a F5-12)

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
| Testes unitários | incluídos no `build` | 115 passaram, 0 falhas. Novos na fase 5: `CameraSelectionTest` 5, `CameraLinkRulesTest` 3, `CameraPoseTest` 8, `RemoteViewOrderTest` 5 |
| GameTests | `runGameTest` | 50 testes registrados (42 das fases 1 a 4, 5 de câmera e 3 de sessão FPV). Os 50 passaram em 3 execuções seguidas |
| Inicialização em servidor dedicado | `runGameTest` (dist servidor) | O mod carrega sem nenhuma classe de cliente: os mixins de cliente ficam na seção `client` do `create_rc.mixins.json`, e os handlers de cliente só são registrados no cliente físico |

## Cenários

### Câmera (`CameraTests`)

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 1 | Colocação e identidade | A lente olha para onde o jogador olha; a câmera recebe um id, que sobrevive a salvar e recarregar o block entity | `aCameraFacesWhereThePlayerLooksGetsAnIdAndKeepsItAcrossSaving` | Passou |
| 2 | Seleção estática | Um RCU estático recebe só as câmeras vinculadas a ele, a até 32 blocos, ordenadas por id; câmera fora do alcance ou sem vínculo fica de fora | `aStaticRcuGetsOnlyItsLinkedCamerasInRangeSortedById` | Passou |
| 3 | Cópia | Uma câmera com id já vivo em outra posição recebe outro id; a original mantém o seu | `aCopiedCameraGetsANewIdAndTheOriginalKeepsItsOwn` | Passou |
| 4 | Vínculo | Shift + botão direito com item vinculado vincula, com as regras de acesso, dimensão, alcance e instalação estática; mãos vazias desvinculam | `shiftClickLinksAndEmptyHandUnlinksSubjectToTheRules` | Passou |
| 5 | Sublevel | Depois da montagem, o RCU do veículo recebe a câmera do mesmo sublevel, com posição de plot e orientação preservadas; o id sobrevive ao movimento | `aSublevelRcuGetsTheCamerasOnItsSublevelAndTheirIdsSurviveTheMove` | Passou |

### Sessão FPV pelo caminho de diagnóstico (`FpvTests`)

| # | Cenário | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 6 | Visão estática, saída e reentrada | Sem óculos, uma sessão comum é recusada (`UNSUPPORTED_EQUIPMENT`); sem câmera vinculada, `NO_CAMERA`; com câmera, a sessão abre `ACTIVE`, o tracker transmite chunks, **sem** ticket de visão (estática não carrega nada); `stop` fecha a sessão, o tracker e a seleção; entrar de novo funciona | `aDiagnosticViewOfAStaticInstallationStreamsWithoutLoadingAndReleasesOnStop` | Passou |
| 7 | Perda de câmera | O índice escolhe a câmera na ordem estável; perder a câmera observada troca para a outra sem interromper; perder a última interrompe com `CAMERA_UNAVAILABLE` e fecha o tracker; uma câmera nova vinculada traz a sessão de volta a `ACTIVE` sozinha | `aLostCameraIsReplacedThenTheSessionWaitsAndComesBack` | Passou |
| 8 | Visão de veículo | A câmera do veículo é encontrada; o tracker transmite o sublevel e chunks do mundo e mantém um ticket de visão; destruir o RCU fecha com `RCU_DESTROYED` e libera tracker e ticket | `aViewOfAVehicleFollowsItsSublevelAndEndsWhenTheRcuIsDestroyed` | Passou |

### Não exercitados

Nada do lado do cliente pode rodar num GameTest: nível remoto, aplicação dos lotes, renderização, câmera virtual, interpolação, troca e restauração da câmera principal. Também não foram exercitados: câmera em estrutura girando nos três eixos (a matemática de `CameraPose` tem testes unitários para as seis orientações), outra dimensão, entidades e iluminação chegando ao cliente, e a distância de visão pedida por um cliente real (o `FakePlayer` usa o padrão).

## Problemas encontrados durante a validação

1. **Nomes de símbolos do Sable.** Os codecs dos pacotes do Sable se chamam `CODEC`, e `SubLevelPlayerChunkSender` fica em `sublevel.plot`. Corrigido antes do primeiro build.
2. **Nenhum defeito encontrado pelos GameTests** no código do servidor. Os três testes de sessão FPV passaram na primeira execução.

### Blocos invisíveis na contraption depois de fechar a vista (2026-12-10)

Relatado em jogo: depois de fechar o FPV, blocos novos numa contraption montada não eram desenhados (o contorno aparecia ao mirar) até abrir o FPV de novo. Causa e correção em `ARQUITETURA.md`, F5-15.

Reproduzido com um driver temporário no cliente de desenvolvimento (não incluído no repositório), que montava a contraption, abria e fechava a vista, colocava um vidro e lia a seção compilada pelo Sable:

| Cliente | Sem a correção | Com a correção |
|---|---|---|
| Sodium 0.8.12 e Iris 1.8.14 | bloco existe no cliente, mas não é desenhado | desenhado |
| Sem Sodium | desenhado | desenhado |

Nos quatro casos, blocos colocados antes de abrir a vista e durante a vista (dentro dela) eram desenhados. Não há teste automatizado no repositório para este caso: os GameTests rodam sem cliente.

### Memória não liberada ao fechar a vista (2026-12-10)

Visto na mesma investigação: as cópias remotas dos sublevels não eram removidas, então seus buffers de GPU ficavam abertos e cada nível remoto descartado continuava na memória. Correção em `ARQUITETURA.md`, F5-16.

Medido com o mesmo tipo de driver temporário, abrindo e fechando a vista três vezes numa contraption mínima (uma seção, 7 buffers por cópia), com e sem Sodium:

| Depois de três aberturas | Antes | Depois |
|---|---|---|
| Buffers de GPU das cópias ainda abertos | 7 por abertura | 0 |
| Níveis remotos ainda na memória | 3 de 3 | 0 de 3 |

A medição "antes" foi feita com Sodium. Depois da correção, a contraption continuou desenhando blocos novos, e sair do mundo com a vista aberta também não deixou buffers abertos. Memória de vídeo em MB e sessões longas não foram medidas.

## Limitações conhecidas

- **Sem cliente real.** É o ponto principal a validar em jogo: o contexto remoto, a renderização e a pose. Os mixins de cliente (`CameraMixin`, `GameRendererMixin`, `MinecraftAccessor`, `ClientPacketListenerAccessor`) foram conferidos contra o código-fonte do 1.21.1, mas não foram carregados.
- **Partículas do servidor** não são transmitidas.
- **Dados sobrepostos** entre a região do corpo e a remota não são reaproveitados.
- **Mudanças de bloco** numa região sem ticket que só o observador vê podem não chegar, porque `ChunkHolder` só as registra em chunks que tickam.
- **Renderizadores alternativos:** com Sodium 0.8.12 e Iris 1.8.14-beta.1 o client inicia (correção de 2026-12-07); a imagem do FPV foi validada em jogo com o shader Complementary Reimagined r5.9 + Euphoria 1.10.0 + SLSmart 0.5.2. Outros shaders não foram avaliados.
- **Áudio:** o ouvinte segue a câmera principal; o tratamento do som de dano é da fase 7.
- **Óculos:** o caminho de diagnóstico não substitui a interação final, que é a fase 6.
- **Recursos provisórios:** a câmera usa o modelo do observer.

## Como reproduzir

```powershell
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
```

Em jogo (operador), com um RCU e uma câmera:

```text
/create_rc rcu list
/create_rc fpv view <id do RCU> [índice da câmera]
/create_rc fpv status
/create_rc fpv stop
```

Num RCU estático, vincule a câmera antes: Shift + botão direito na câmera com um Linked Controller vinculado ao RCU.
