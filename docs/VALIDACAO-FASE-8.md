# Validação da fase 8 — integrações opcionais

**Estado:** implementada — aguardando validação em jogo (o cliente não foi executado; sem gamepad)
**Data:** 2026-12-09
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 8
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 8 — integrações opcionais" (F8-01 a F8-07)

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265 (o projeto usava 21.1.236; subiu nesta fase por causa do Curios 9.6.1)
- Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- Create: Tweaked Controllers 1.21.1-1.2.7; Curios 9.6.1; FTB Chunks 2101.1.24 (com FTB Library, FTB Teams e Architectury fixados)
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução
- O cliente do jogo **não** foi executado, e não havia gamepad disponível

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build | `build --console=plain` | Passou |
| Testes unitários | incluídos no `build` | Todos passaram. A fase 8 acrescentou `OptionalIsolationTest` (2), `GogglesSlotsTest` (3) e um teste dos dados do Curios em `AssetsTest` |
| Dependências fixadas | `verifyPinnedDependencies` | Passou |
| POCs (inclui o POC 06, Tweaked) | `runPocGameTest -Pintegrations=tweaked` | "All 7 required tests passed" |
| Matriz: nenhuma integração | `runGameTest` | "All 62 required tests passed" |
| Matriz: só Tweaked | `runGameTest -Pintegrations=tweaked` | "All 62 required tests passed" |
| Matriz: só Curios | `runGameTest -Pintegrations=curios` | "All 62 required tests passed"; o Curios carrega 11 slots (os 10 dele mais `fpv_goggles`) e 1 atribuição de entidade (a deste mod) |
| Matriz: só FTB Chunks | `runGameTest -Pintegrations=ftbchunks` | "All 62 required tests passed"; o log mostra a política registrada ("FTB Chunks claims apply to remote control and FPV") |
| Matriz: as três juntas | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 62 required tests passed" |
| Curios 9.6.1 no NeoForge 21.1.236 | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | **Não subia:** "Mod curios requires neoforge 21.1.265 or above". Resolvido subindo o NeoForge para 21.1.265 (F8-07); toda a tabela acima foi executada já em 21.1.265 |

Os GameTests existentes cobrem pilotagem, FPV, carregamento e permissões. Nesta matriz eles mostram que cada combinação inicia, que o mixin condicional do Tweaked não quebra o servidor e que a política do FTB não muda nenhum cenário sem claims. Não há GameTest novo com Tweaked, Curios ou claims (ver "Não exercitados").

## Cenários

### Regras puras (testes unitários)

| # | Regra | Teste | Resultado |
|---|---|---|---|
| 1 | Nenhuma classe fora de `integration/tweaked`, `integration/curios` e `integration/ftbchunks` referencia pacotes dos mods opcionais; as classes de cada integração e o mixin do Tweaked existem no build | `OptionalIsolationTest` | Passou |
| 2 | O slot dedicado ganha do slot de cabeça; no mesmo tipo, o menor índice; outros slots (`curio`, `charm`...) nunca contam | `GogglesSlotsTest` | Passou |
| 3 | Slot `fpv_goggles` com ícone 16×16, atribuído a `player`; os óculos nas tags `curios:fpv_goggles` e `curios:head`; nome do slot traduzido nas duas línguas | `AssetsTest.curiosGogglesSlotHasIconTagsAndName` | Passou |

### Não exercitados (precisam do cliente, de hardware ou de cenário próprio)

- **Tweaked Controllers com gamepad real:** pendente por falta de hardware. O plano exige registrar isso: entradas simuladas não fecham o requisito.
- **Tweaked no cliente:** teclado, mouse, eixos analógicos chegando ao receptor remoto com intensidade 0..15; o modo do atril não abrir sessão; Linked e Tweaked ativos ao mesmo tempo (vale o Linked); vincular o Tweaked Controller com Shift + botão direito no RCU sem abrir o menu do controle.
- **Curios em jogo:** o slot dedicado aparecer na tela do Curios com o ícone e o nome; equipar os óculos nele e num slot de cabeça dado por um pack; ligar o FPV pela tecla com os óculos só no Curios; tirar ou trocar o par durante a sessão (deve encerrar); o botão de renderização do slot escondendo o modelo no jogador; dois pares com vínculos diferentes (vale um só).
- **FTB Chunks em jogo:** abrir sessão num veículo dentro de claim de outro time (nega com "território protegido"); membro e aliado (permitido); voar para dentro de uma claim que nega (a sessão encerra com `PROTECTED_AREA`); claim feita embaixo do veículo durante a sessão; remover o jogador do time durante a sessão; reconectar um veículo descarregado dentro de uma claim que nega (não carrega); bypass de admin e `disable_protection`.

## Problemas encontrados durante a implementação

1. **Curios 9.6.1 exige NeoForge 21.1.265.** O JAR fornecido não carregava no NeoForge 21.1.236. O projeto subiu para 21.1.265, o mínimo necessário, que passa a ser também o requisito mínimo do mod. O código também compila com o Curios 9.5.1 (mesma API), mas o `mods.toml` pede 9.6.1 ou mais novo, a versão testada.
2. **O check de interação do FTB não serve para checagens remotas.** `shouldPreventInteraction` lê o bloco na dimensão do jogador e manda aviso ao jogador, o que numa checagem a cada tick numa instalação em outro lugar carregaria chunks errados e encheria o chat. A política usa a mesma regra (configuração de interação com blocos do time) só pela API.
3. **Sem o mod, o item do Tweaked não tem classe para comparar.** O tipo de controle é reconhecido pelo nome de registro, para não carregar classes do mod.

## Limitações conhecidas

- As da seção "Limitações desta fase" da fase 8 em `ARQUITETURA.md`: sem gamepad; instalação descarregada julgada pelo chunk da origem do sublevel; `no_wilderness` do FTB não aplicado; um só par de óculos conta; com os dois controles ativos, só o Linked pilota.
- **Política de claims a confirmar em jogo:** entrar numa claim que nega encerra a sessão (não interrompe). Sem input, o veículo não consegue sair sozinho da claim.

## Como reproduzir

```powershell
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
.\gradlew.bat runGameTest -Pintegrations=tweaked
.\gradlew.bat runGameTest -Pintegrations=curios
.\gradlew.bat runGameTest -Pintegrations=ftbchunks
.\gradlew.bat runGameTest -Pintegrations=tweaked,curios,ftbchunks
```

Em jogo: `.\gradlew.bat runClient -Pintegrations=tweaked,curios,ftbchunks`. Vincule um Tweaked Controller ao RCU com Shift + botão direito, ligue-o e abra o FPV para pilotar com alcance estendido. Os óculos podem ir no capacete, no slot "Óculos FPV" do Curios ou num slot de cabeça. Para claims, use `/ftbchunks` com dois jogadores em times diferentes.
