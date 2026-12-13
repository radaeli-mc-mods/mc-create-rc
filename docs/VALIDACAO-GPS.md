# Validação do upgrade GPS (fase H2)

**Estado:** implementado — conferido num cliente de desenvolvimento por um roteiro automático e descartado depois; aguardando validação em jogo (óculos, contraption em movimento, mouse e teclado de verdade). Item, textura e peça no bloco são placeholders.
**Data:** 2026-12-12
**Plano:** [PLANO-HUD-E-GPS.md](PLANO-HUD-E-GPS.md), fase H2 (decisões D2, D3, D4 e D6 adotadas como recomendadas)

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.14.0

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build` | BUILD SUCCESSFUL; 361 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 112 required tests passed" |
| HUD, editor, home e menu de upgrades num cliente | `runClient` com probe temporário | 854×480, escala 2 (427×240 de GUI, o mínimo): capturas conferidas |

No roteiro, o FPV foi aberto com `/create_rc fpv view` numa instalação estática, em inglês. Ele mostrou dois defeitos, corrigidos e conferidos de novo: o GPS congelado ficava ilegível sobre a estática, e a posição padrão cobria o fim da linha das teclas de câmera. Não foram exercitados no cliente: uma contraption em movimento, a rosa girando com ela, dimensões diferentes, os textos em `pt_br`, outras escalas de GUI e os mods opcionais (os GameTests também não foram rodados com eles).

## O que mudou

**Item e receita.** `create_rc:gps_module` (empilha até 1, com tooltip, na aba do mod). Receita com formato: tubo de elétron em cima, chapa de latão, bússola, chapa de latão no meio e mecanismo de precisão embaixo (D4).

**Upgrade.** `UpgradeType.GPS`, com slot próprio. Instala pelo menu de upgrades ou com o item na mão, com a mesma permissão da antena. O card da home mostra "Navegação: No FPV" e o que aparece, ou "Sem navegação no FPV".

**Menu de upgrades.** Os dois slots ficam um sobre o outro. Os rótulos acima dos slots viraram tooltips nos slots vazios, e a coluna de informação mostra a antena, ou o GPS enquanto o mouse está no slot dele.

**Índice.** `RcuEntry` guarda um `UpgradeMirror` (nível da antena e GPS), gravado na chave nova `Gps` (ausente lê como `false`; versão 6 do arquivo). No merge, o RCU que fica leva os seus upgrades e os aliases não somam nada.

**Rede.** O `Status` do FPV leva um booleano do GPS; com ele, um booleano de posição e, só então, `x`, `y`, `z` e se o jogador está na mesma dimensão. **A posição só é enviada com a visão conectada**, para um link perdido nunca contar onde a instalação foi parar (o plano previa posição sempre que houvesse GPS). Ela vem de `RemoteReach.worldPositionOf`, o mesmo ponto em que o alcance é medido, e é a do RCU, não a da câmera (D3).

**Cliente.** `fpv/gps/GpsTrack` guarda a última posição e o último rumo; sem sinal ou conectando, o GPS congela neles, apagado, com "SEM FIX" e fundo quase sólido (D2). `fpv/gps/GpsReadout` calcula rumo, distância 3D em blocos (`350 bl` até 1000, depois `1.2k bl`), o rumo da câmera e o ponto cardeal. Exatamente em cima da contraption não há marcador nem ponto cardeal; em outra dimensão aparecem só as coordenadas.

**Elementos da HUD.** Três, empilhados no canto inferior direito acima da altitude, cada um ligado, movido e escalado à parte no editor: `GPS_DISTANCE` (ícone do jogador do atlas `rc_icons.png` e "1.2k bl to you", 46 px acima do fundo), `GPS_COORDINATES` (84 px) e `GPS_COMPASS` (101 px). As coordenadas e a rosa ficam acima da linha das teclas de troca de câmera (71 a 80 px), para não cobri-la em telas pequenas; a distância é estreita e cabe abaixo dela. A rosa tem fundo redondo, anel com marcas a cada 5° (maiores a cada 10° e 30°), só os pontos cardeais N/L/S/O girando com o cartão e, no centro, uma seta fixa apontando para cima, para onde a câmera olha; o jogador é o mesmo ícone da distância, em verde, de pé logo fora do anel. "SEM FIX" e "requer upgrade GPS" aparecem só sobre a rosa; distância e coordenadas apenas apagam. Sem o upgrade nada é desenhado na HUD; no editor os três aparecem como amostra. Um layout salvo com o antigo elemento `gps` perde só essa entrada.

**Bloco (D6, placeholder).** O estado do RCU ganhou a propriedade `gps`; o blockstate virou `multipart` e soma `models/block/rcu_gps.json`, uma peça pequena num canto do topo, ao lado da antena. É um modelo de bloco comum, sem renderer próprio.

## Para trocar os placeholders

| O quê | Arquivo |
|---|---|
| Sprite do item | `assets/create_rc/textures/item/gps_module.png` (e `models/item/gps_module.json`) |
| Peça no bloco | `assets/create_rc/models/block/rcu_gps.json` e `textures/block/rcu_gps.png` |

## Cenários automatizados

| Teste | O que cobre |
|---|---|
| `GpsReadoutTest` (unitário) | Oito rumos nos quatro quadrantes; jogador em cima e distância zero; yaw do Minecraft; rumo da câmera, inclusive olhando para cima e para baixo; rosa girada; pontos cardeais; formatação em blocos |
| `GpsTrackTest` (unitário) | Sem módulo; antes do primeiro fix; congelar sem sinal; remover o módulo; linhas do card |
| `HudLayoutTest` (unitário) | Posições padrão dos três elementos do GPS |
| `GpsTests.theGpsGoesIntoItsSlotTheIndexAndTheSave` | Instalar pela mão, card, segundo GPS recusado, junto com a antena, salvar e recarregar bloco e índice, save antigo, remover |
| `GpsTests.theStatusCarriesThePositionOnlyWithTheModuleAndASignal` | Espelho após a montagem, posição igual à do alcance, sem posição fora de alcance, remover com o FPV aberto, ida e volta do `Status` pelo codec |
| `RcuUpgradeTests` | Menu com dois slots; o GPS cai ao quebrar o bloco |
| `StructureChangeTests.aMergeLeavesOneRcuAndBringsEveryoneToIt` | O merge e a desmontagem não somam nem perdem o GPS |

## Para validar em jogo

1. Fabricar o módulo e instalar no RCU, uma vez pela mão e uma pelo menu. A peça aparece no bloco e o card na home.
2. Montar a contraption e entrar no FPV: rosa dos ventos com o N, a seta fixa no centro, ícone verde do jogador na borda, do seu lado, coordenadas do RCU e a distância com o ícone do jogador ("… bl to you").
3. Girar a contraption: a rosa gira junto e o marcador continua apontando para você. Com uma câmera olhando para baixo, o topo da rosa é o topo da imagem.
4. Andar em volta: a distância e o ícone na borda acompanham; passar de 1000 blocos mostra `1.0k bl`.
5. Sair do alcance: "SEM FIX" com a última posição, legível sobre a estática. Voltar: o GPS atualiza.
6. Tirar o GPS com o FPV aberto: o elemento some sem fechar a sessão.
7. `H`: recolher o painel (ele cobre o canto do GPS), mover, escalar e desligar cada um dos três elementos do GPS. Sem o upgrade, a amostra diz "requer upgrade GPS".
8. Desmontar, remontar, salvar e recarregar o mundo, e juntar duas contraptions: o GPS segue o RCU que fica.

## Limitações conhecidas

- O painel do editor fica sobre o canto padrão do GPS; recolhê-lo dá acesso ao elemento.
- Na menor tela (427×240 de GUI), o card do GPS na home do RCU só aparece rolando a lista.
