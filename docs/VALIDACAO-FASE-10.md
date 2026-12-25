# Validação da fase 10 — alcance por antenas

**Estado:** implementada — aguardando validação em jogo. A parte visual (seção "Visual" abaixo) compila, mas não foi vista no jogo
**Data:** 2026-12-11
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 10
**Decisões:** [PROPOSTA-ALCANCE-E-CONTROLE.md](PROPOSTA-ALCANCE-E-CONTROLE.md), seções 1 (A1 a A12) e 4.1

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução; jogadores são `FakePlayer`
- O cliente do jogo **não** foi executado

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build e testes unitários | `build --no-daemon --no-parallel --console=plain` (com `GRADLE_USER_HOME=.gradle-create_rc`) | Passou; 245 testes unitários, 20 novos (`AntennaRangesTest` 8, `LinkQualityTest` 12) |
| GameTests sem mods opcionais | `runGameTest` | "All 89 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 89 required tests passed" |

A fase acrescentou 9 GameTests (`AntennaRangeTests`, 5; `RcuUpgradeTests`, 4). Em uma execução intermediária, o teste de desmontagem com piloto (`aDisassemblyEndsThePilotKeepsTheIdentityAndReleasesTheLoading`) falhou uma vez com "input before disassembly: expected 15 but was 0" e passou nas quatro execuções seguintes sem mudança de código nesse caminho; não foi investigado e pode ser uma corrida de tempo já existente.

## O que foi implementado

- **Inventário do RCU.** `RcuUpgradeContainer` tem um slot por `UpgradeType` (hoje só `ANTENNA`), um item no máximo. Fica no NBT do bloco (`Upgrades`), então segue o bloco na montagem, desmontagem e merge como o resto dos dados. Ao quebrar o bloco o conteúdo cai (`Containers.dropContents`); o item do RCU não leva nada, e a regra de cópia de identidade da fase 1 não mudou. Uma movimentação do Sable (`isMoving` ou `beforeMove`) não derruba nada.
- **Menu.** `RcuUpgradesMenu` (container vanilla, `MenuType` em `ModContent.RCU_UPGRADES_MENU`, dados extras: a posição do bloco). Slot da antena em (80, 35), inventário em y 84, hotbar em y 142; só aceita itens da tag `create_rc:antennas`, no máximo um; shift-click nos dois sentidos. `stillValid` usa a pose do sublevel (`RcuAccessService.withinReach`).
- **Quem abre.** Mesma regra de configurar o RCU (`RcuAccess.mayConfigure`: dono ou operador), mais alcance. O payload `OpenUpgrades(rcuId)` (cliente para servidor, em `RcuAccessPayloads`) chama `RcuUpgradeService.open`. Clicar com o botão direito no bloco segurando uma antena a instala direto, devolve a antiga para a mão (ou o inventário) e toca um som; qualquer outro item continua abrindo a tela de permissões como antes.
- **Antenas.** `copper_antenna`, `brass_antenna`, `dish_antenna` e `ender_antenna` (`AntennaItem` + `AntennaTier`), pilha de 1, tag `create_rc:antennas`, na aba "Blocos funcionais". Tooltip com o alcance configurado. Mais o item de transição `incomplete_brass_antenna` da montagem sequenciada.
- **Receitas** (`data/create_rc/recipe/`): T1 em bancada (redstone link, chapas de cobre e de ferro); T2 em montagem sequenciada sobre a T1 (chapa de latão, válvula eletrônica, prensa, duas voltas); T3 em mechanical crafting (T2, precision mechanism, chapas de latão); T4 em mechanical crafting (T3, nether star, `simulated:gyroscopic_mechanism` e `aeronautics:pearlescent_levitite`).
- **Config do servidor** (`create_rc-server.toml`, seção `range`): `tier1Blocks` 512, `tier2Blocks` 2048, `tier3Blocks` 4096, `tier4Unlimited` true, `tier4Blocks` 16384, `degradationZone` 0.15 (0 a 0.9), `unlimitedCrossesDimensions` true. Lidas por `LoadingConfig.rangeSettings()`.
- **Regra de alcance.** `range/AntennaRanges` (tier para `LinkRange`), `range/LinkQuality` (alcança, qualidade 0 a 1, barras 0 a 4, aviso; qualidade 1 até a zona e linear até 0 no limite; ilimitado sempre 1). Sem antena a extensão é `LinkRange.NONE`. Um ilimitado que não cruza dimensões é `blocks(Integer.MAX_VALUE)`. `ReachRules.Setup.equipment` virou `installation`, e `RemoteReach.equipmentRange(player)` virou `installationRange(server, rcuId)`.
- **Índice.** `RcuEntry.antennaTier` (salvo em `RcuSavedData`, versão 5) guarda o tier, de modo que o alcance é lido sem o bloco carregado. É atualizado na hora a cada mudança do inventário e reconciliado pela varredura, no registro, na movimentação e no merge.
- **FPV limitado.** Alcance da vista = o maior entre o nativo do Create e o da antena, na mesma dimensão; só a antena ilimitada (e `unlimitedCrossesDimensions`) cruza. Sair do alcance interrompe a sessão com `InterruptCause.OUT_OF_RANGE` (a tela de sinal aparece e o prazo de 100 ticks da fase 9 encerra com `TIMEOUT` se não voltar); voltar ao alcance reconecta. Abrir uma vista já fora do alcance é recusado com `Outcome.OUT_OF_RANGE`. O alcance é recalculado a cada verificação, então trocar ou tirar a antena vale no tick seguinte.
- **Pilotagem fora do alcance.** Como o FPV deixa de estar ativo, `PilotLink` desfaz o roteamento no mesmo tick e o `RemoteSignalRouter` recalcula os receptores (inputs soltos na hora). Sem antena a extensão nem liga: vale o alcance nativo.
- **HUD (dados).** `FpvPayloads.Status` ganhou `linkQuality` (0 a 100), `linkBars` (0 a 4), `linkWarning`, `outOfRange` e `noAntenna`. O cliente compila e ainda não os lê (comentário em `FpvHud.status`).
- **Estado do bloco.** `RemoteControlUnitBlock.ANTENNA` (`IntegerProperty` 0 a 4) acompanha o slot, no servidor, também no sublevel; `blockstates/remote_control_unit.json` mapeia os dez estados para os modelos atuais.

## Cenários

### GameTests (`AntennaRangeTests`, `RcuUpgradeTests`)

| # | Cenário | Resultado |
|---|---|---|
| 1 | Alcance por tier (700, 1000, 1500 e 2000 blocos nos testes) com piloto e FPV abertos: dentro, o receptor recebe 15; fora, a vista é interrompida por `OUT_OF_RANGE` e o input vai a 0 em até 3 ticks; trocar a antena (por contêiner) reconecta e volta a 15; o tier e o estado do bloco acompanham o RCU para dentro do sublevel | Passou |
| 2 | Tirar a antena com sessão aberta: índice e bloco vão a 0, vista interrompida, piloto continua `ACTIVE` mas sem roteamento; dentro do alcance nativo a vista volta, sem extensão, e o status diz "sem antena" | Passou |
| 3 | Antena ilimitada entre dimensões (jogador no Nether): continua roteando; com `unlimitedCrossesDimensions` desligado, ou com alcance em blocos, a vista é interrompida e uma nova é recusada | Passou |
| 4 | Vista fora do alcance: status com qualidade 100 e 4 barras longe do limite; aviso e barras caindo na zona; interrompida além do limite (status `outOfRange`, tela de sinal); volta a `ACTIVE` ao retornar; sem retorno, encerra com `TIMEOUT` | Passou |
| 5 | Sem antena: abrir a vista a 600 blocos é recusado com `OUT_OF_RANGE` e não deixa sessão; a 100 blocos abre e o status marca `noAntenna` | Passou |
| 6 | Antena na mão: item que não é antena não é tomado; quem não é dono não instala nem perde o item; o dono instala, índice e bloco acompanham, e uma segunda antena troca e devolve a primeira à mão | Passou |
| 7 | Menu: slots, posições, só aceita a tag e um item; shift-click nos dois sentidos; segunda antena não substitui a primeira; pedra não entra; `stillValid` falso a 40 blocos | Passou |
| 8 | `RcuUpgradeService.open`: recusado para quem não é dono e de longe; aceito para o dono perto | Passou |
| 9 | Persistência: NBT salvo e relido mantém tier e identidade; quebrar o bloco solta a antena e o item do RCU sai sem dados extras; a identidade some com o bloco | Passou |

Os GameTests que usam um RCU longe do jogador (as fases 3 a 9) passaram a colocar o RCU com a antena Ender (`RcuScene.placeUnit`); `placeBareUnit` e `Rig.withAntenna(tier)` colocam sem antena ou com outro tier.

### Testes unitários

`AntennaRangesTest` (tier para alcance, tier 4 limitado, ilimitado sem cruzar dimensões, zona limitada) e `LinkQualityTest` (qualidade 1 até a zona, queda linear, 0 no limite, barras monótonas, fora do alcance, ilimitado, outra dimensão, zona 0 e zona limitada a 0.9).

## Ids verificados nas receitas

Conferidos nos jars fixados em `gradle/pinned-artifacts.properties` (Create 6.0.10 e o Aeronautics 1.3.2 com o Simulated aninhado), lendo as receitas do próprio Create como modelo de formato; nenhuma receita deu erro de leitura no log do `runGameTest`.

- Create: `create:redstone_link`, `create:electron_tube`, `create:precision_mechanism`; tags `c:plates/copper`, `c:plates/iron`, `c:plates/brass` (cada uma com a chapa do Create); tipos `create:sequenced_assembly` (com `create:deploying` e `create:pressing`) e `create:mechanical_crafting`; `SequencedAssemblyItem` como item de transição.
- Simulated e Aeronautics: `simulated:gyroscopic_mechanism` (usado por receitas do Aeronautics), `aeronautics:pearlescent_levitite` (item de bloco; tem modelo de item e nome na lang do mod).
- Vanilla: `minecraft:nether_star`.

## Não exercitados

- **Cliente inteiro:** a tela dos upgrades, a abertura do menu por jogador real (um `FakePlayer` não guarda menu; o teste 7 cobre o menu em si), o som de instalação, o tooltip, o modelo e a textura dos itens (os JSONs de modelo apontam para `create_rc:item/<id>`, e as texturas ainda não existem).
- **Visual (implementado, não visto no jogo):** conferir a antena de cada tier sobre o domo, a queda com encaixe e as três piscadas do LED, os anéis girando da antena Ender, a tela de upgrades (prévia girando, alcance, pinos do tier), o botão Upgrades na tela de permissões, a linha ANT no HUD, o aviso piscando e a interferência crescendo até o limite.
- A receita de montagem sequenciada e as de mechanical crafting só foram verificadas até o carregamento; não foram executadas numa máquina.
- Equilíbrio das receitas e dos alcances em jogo; o ingrediente de fim de jogo do tier 4 (levitite perolada e mecanismo giroscópico) é uma escolha minha.
- Hoppers e automação no slot da antena (não há capability exposta).

## Limitações conhecidas

- Um RCU colocado sem jogador (sem dono) só aceita antena de operador.
- O tooltip lê a config como o lado local a tem: num cliente conectado a um servidor remoto mostra os padrões.
- Com a vista aberta o jogador não abre o menu de upgrades (regra existente do PRD 10.3).
- Em jogo, o atraso entre sair do alcance e a vista cair é de um tick de servidor mais a latência do pacote de status.

## Como reproduzir

```powershell
$env:GRADLE_USER_HOME = "$PWD\.gradle-create_rc"
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
.\gradlew.bat runGameTest -Pintegrations=tweaked,curios,ftbchunks
```

Em jogo (`.\gradlew.bat runClient`): instalar cada antena com o botão direito, pilotar com a vista aberta e se afastar até a zona de degradação e além, trocar e tirar a antena com a sessão aberta, quebrar o RCU com a antena e montar e desmontar o veículo com ela.

## Visual

- `blockbench/rcu-antennas.mjs` gera, para os 4 tiers, `models/block/rcu_antenna_t<N>.json`, o LED (`_led`), o anel da Ender (`rcu_antenna_t4_ring`), as texturas 64×64, os `.bbmodel` em `blockbench/remote-control-unit/` e os sprites 16×16 dos itens. A marca de tier segue DESIGN-CONTROLE D4 (1 pino de cobre, 2 de latão, 3 de quartzo rosa, 4 da Antena Ender). **Desde 23/12/2026** esse gerador saiu: cada antena vem do seu `.bbmodel`, por `blockbench/tools/export_block.py` ([relatório](polimento/antenas_estudo.md)).
- `client/rcu/RcuAntennaRenderer`: block entity renderer que lê a propriedade `antenna`. Na troca, a antiga sobe e encolhe (6 ticks), a nova cai no encaixe com um pequeno overshoot (10 ticks) e o LED pisca 3 vezes; em repouso o LED acompanha `powered`. A Ender tem 3 anéis girando e oscilando.
- `client/rcu/RcuUpgradesScreen`: tela do menu de container, sem textura, com o slot de antena ao centro, nome e alcance (da config local) à esquerda e prévia 3D girando à direita, com a mesma animação de troca.
- `RcuAccessScreen`: botão Upgrades no rodapé, que envia `OpenUpgrades`.
- `FpvHud`: terceira linha no canto superior direito (`ANT nn%` com 4 barras, âmbar na zona de degradação, vermelho na última barra, `SEM ANTENA · NATIVO` sem antena), aviso piscando sob o modo e interferência (pontos claros e linhas rasgadas) proporcional à queda da qualidade. Fora do alcance, a tela de sinal diz "Fora do alcance da antena".
- Verificação: `compileJava` passou. Nada foi aberto no cliente.
