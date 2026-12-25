# Validação do ajuste A4 — visual do equipamento e HUD dos controles

**Estado:** implementado — aguardando validação em jogo. O cliente foi iniciado só até a tela de título, para conferir que os modelos carregam; nenhum mundo foi aberto, então ícones, indicadores, o esquema no FPV e os sons não foram vistos nem ouvidos em jogo.
**Data:** 2026-12-11
**Plano:** [PLANO-AJUSTES-POS-FASE-12.md](PLANO-AJUSTES-POS-FASE-12.md), fase A4 (itens 9, 8, 10 e 11; decisões D4 e D5)

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.14.0
- GameTests em servidor de teste sem interface (`runGameTest`), jogadores `FakePlayer`

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build` | BUILD SUCCESSFUL; 315 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 109 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 109 required tests passed" |
| Cliente até carregar recursos | `runClient` | Modelos, texturas e sons carregados sem erro ou aviso do create_rc |

## O que mudou

**Ícones dos transmitters (item 9).** `models/item/<id>.json` passou a ser um `neoforge:separate_transforms`: na GUI, um sprite 16×16 de frente (`<id>_icon`); na mão, no corpo, no chão e em moldura, o modelo detalhado, que foi para `models/item/<id>/full.json` (o `export-transmitter.mjs` agora escreve lá). Os sprites saem de `blockbench/transmitter-icons.mjs` (retângulos e contorno automático): T1 compacto com um mastro curto e um stick, T2 gamepad com alças e uma antena alta, T3 com duas antenas e as metades do teclado dobradas nas laterais; acento do tier (cobre, latão, rosa). O modelo de topo leva `"gui_light": "front"`: a luz da GUI vem dele, e sem isso o sprite era iluminado como o modelo 3D, de lado, e saía escurecido (visto em jogo na hotbar). Vinculado a um RCU, o sprite troca para `<id>_icon_bound` (LED e tela acesos) pela propriedade `create_rc:bound`, agora registrada também para os três transmitters. Óculos e antenas já eram sprites planos de 16×16 e ficaram como estavam. **Desde 23/12/2026** os ícones saem de `blockbench/tools/icons.py` ([relatório](polimento/icones.md)).

**Indicadores à esquerda (item 8).** `client/hud/EquipmentIndicators` desenha, à direita da hotbar da HUD do jogo, lado a lado e na altura dos slots, um quadro para os óculos vestidos e outro para o transmitter vestido, com o ícone do item. Estados pela regra pura `client/hud/IndicatorState`: não vinculado (apagado), vinculado (normal), em uso (moldura cobre e luz verde: transmitter levantado, ou visão FPV aberta). Sem o item vestido, o quadro não aparece. Somem com F1 e enquanto a HUD do FPV está na tela: são da HUD do jogo, não da do FPV.

**Esquema dos controles no FPV (item 10, D5).** `TransmitterHud` desenha o esquema plano (`TransmitterSchematic` + `SchematicPainter`) no lugar do modelo 3D: o transmitter de qualquer tier (o T3 com o teclado aberto), aceso pela entrada ao vivo (botões pela pressão, direções dos sticks pelo sinal do eixo); o Linked Controller com as seis teclas na ordem do Create (`TransmitterSchematic.LINKED`); o Tweaked Controller como gamepad (`TransmitterSchematic.TWEAKED`: 15 botões GLFW e 10 direções de eixo, lidos de `TweakedControlsUtil.output` por `TweakedClientMode`). O SPD foi para a quina inferior esquerda, sem margem além da sombra do texto (`FpvHud.speedTop`), e o esquema fica logo acima. A altitude continua no canto inferior direito.

**Esquema em linhas (ajuste posterior).** O esquema do HUD é desenhado só com contornos: tudo em branco, com uma sombra escura deslocada 1 px para ler sobre qualquer imagem, e o contorno do controle apertado em verde (sem fundo, sem cores de peça). A escala é metade da anterior: 3,5 px de GUI por pixel de modelo, igual para todos os controles (antes 7 a 8, e 3 no T3); o desenho é feito em meio pixel de GUI (`SchematicPainter.drawOutline`, linha de 1 px de GUI). Os traços saem de `transmitter/SchematicOutline` (puro, testado): o chassi é uma silhueta única (corpo mais as laterais, ou as empunhaduras do Tweaked, sem as arestas que dividem), o d-pad é uma cruz de cinco células (`Kind.PAD` no centro e `Kind.PAD_ARM` nos braços, que só aparecem em verde quando apertados), o stick é a tampa de cantos cortados com a haste no centro (a haste acende com o clique, e cada direção acende como uma célula), os botões redondos (face, select, start, WASD) têm cantos cortados e os demais (ombros, gatilhos, paddles, teclas do teclado, chaves) são retângulos. As antenas telescópicas do T2 e T3 aparecem recolhidas (`Kind.MAST`: cinco células de 1 unidade, a altura de cada seção recolhida) e ficam atrás do chassi, dos gatilhos e dos paddles: o que eles cobrem não é traçado (`SchematicOutline.hide`), então a luva (o quadrado do pivô) some e só se vê o mastro saindo por trás da borda; a tela de escolha do transmitter não as desenha (`boundsWithoutMasts`). Para dar clareza, no T2 e T3 o desenho afasta 0,5 pixel de modelo (`SchematicOutline.spread`) os sticks para cima e o d-pad e os botões de face para baixo, e o select e o start para os lados, de modo que nenhum encosta no vizinho; o esquema e os cubos do modelo seguem com as posições reais. A geometria de cada peça continua sendo a dos cubos dos modelos.

**Sons de conexão (item 11, D4).** `transmitter_connect` (clique e dois tons subindo) e `transmitter_disconnect` (descendo), sintetizados em `blockbench/generate-assets.mjs` (`--sounds` regenera só os sons), com entradas em `sounds.json`, `ModSounds` e legendas nos dois idiomas. Quem toca é `TransmitterPilot`: só quando uma sessão de piloto de fato abriu (subida) ou existia (descida), só com uma sessão FPV aberta e só para o próprio jogador (`playNotifySound`).

## Cenários

| Teste | O que cobre |
|---|---|
| `ControllerSchematicTest` (unitário) | Linked com as seis teclas; Tweaked com os 15 botões e as 10 direções, sem zonas sobrepostas; stick do Tweaked com -y em cima e +x à direita |
| `IndicatorStateTest` (unitário) | Sem item, nada; vestido com e sem vínculo; em uso vence o vínculo |
| `AssetsTest.transmitterParts…` (unitário) | `full.json` com todos os cubos; sprites 16×16 e os dois modelos `separate_transforms` apontando para o sprite na GUI e para o `full` no resto |

## Limitações conhecidas

- No T3 a escala igual à dos outros deixa o desenho (com o teclado aberto, 32 unidades de largura) com 112 px de GUI de largura, mais largo que os 96 de antes: meia escala daria 1,5 px por unidade e as 40 teclas virariam borrões. O corpo tem o mesmo tamanho nos três tiers.
- As antenas telescópicas são desenhadas recolhidas; estendidas (25 unidades) o desenho ficaria três vezes mais alto que o corpo.

- O sentido do eixo y do Tweaked (cima = `axis_3`, "-Y") segue a convenção GLFW; se o mod inverter, o esquema acende a direção oposta. Conferir em jogo.
- Os sons não têm GameTest: o pacote sai para o cliente e o servidor de teste não o observa.
- Os indicadores são da linha da hotbar na retração da HUD (`RetractingHud.hotbarOffset`): descem e voltam com ela, e não são desenhados enquanto ela está fora da tela. Desviam do slot da mão secundária (destro/canhoto) e do indicador de ataque no estilo hotbar.

## Para validar em jogo

1. Inventário e JEI: T1, T2 e T3 se distinguem num olhar; vincular um ao RCU acende LED e tela do sprite. Na mão (primeira e terceira pessoa), no peito e no chão, o modelo 3D detalhado continua.
2. Vestir os óculos e um transmitter sem vínculo: dois quadros apagados à direita da hotbar. Vincular: ficam normais. Levantar o transmitter: moldura cobre e luz verde. F1 esconde. Tirar o item: o quadro some.
3. Abrir o FPV: os indicadores somem; SPD colado na quina inferior esquerda.
4. No FPV, levantar o transmitter de cada tier: o esquema aparece acima do SPD e acende cada botão, gatilho e direção de stick; no T3, as teclas do teclado.
5. No FPV, Linked Controller ativo: as seis teclas acendem; Tweaked Controller ativo com gamepad: botões, gatilhos e sticks (conferir cima/baixo).
6. Levantar o transmitter: os indicadores descem junto com a hotbar e voltam com ela ao baixar; trocar de slot (a hotbar sobe um instante) traz os indicadores junto.
7. No FPV, levantar e baixar o transmitter vinculado: "conecta" e "desconecta", só para quem pilota. Com o transmitter sem vínculo: nada. Fora do FPV: nada.
