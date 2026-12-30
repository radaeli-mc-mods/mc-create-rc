# Validação do ajuste A6 — óculos, nome do RCU, HUD do FPV e padrões (0.2.1)

**Data:** 2026-12-30
**Pedido:** lista do usuário depois da remodelagem, com as respostas de alinhamento do mesmo dia.

## O que mudou

| Assunto | Regra | Código |
|---|---|---|
| Vestir o óculos | Vestido da mão, principal ou secundária: um braço leva o óculos do peito à testa, com a faixa aberta à frente; o outro passa a faixa por cima e prende atrás. A faixa estica no caminho para não atravessar a cabeça. Terceira e primeira pessoa. Com o controle nas mãos, não há animação | `fpv/goggles/GogglesPutOn`, `client/fpv/GogglesArms`, `FpvGogglesLayer` |
| Criativo | Vestir da mão move o item, ou troca com o que estava no slot | `equipment/HandEquip` |
| Nome do RCU | O título da tela é o campo, com um lápis à direita, só para o dono ou um operador. Enter ou clique fora salva; vazio volta a "RC Unit"; até 24 caracteres; quebrar o bloco perde o nome. Aparece na dica dos itens vinculados e no HUD do FPV | `rcu/RcuName`, `client/ui/TitleField`, `client/rcu/RcuNames` |
| Descrições | Em 11 itens, nos dois idiomas, no estilo do Create: o resumo aparece sempre, sob o nome; o modo de usar, com Shift | `client/ItemTooltips` |
| Controles padrão | Stick esquerdo em WASD nos três controles, sempre com retorno ao centro. D-pad em IJKL no T1; no T2 e no T3 o d-pad segue em TFGH, porque IJKL são os botões da direita. A cópia de um Linked Controller vai para o stick esquerdo | `transmitter/control/ControlLayout`, `ImportMapper` |
| Transição | 1 s | `FpvService.DEFAULT_TRANSITION_MILLIS` |
| FOV | Manda o do bloco; o ajuste feito na visão vale até sair do FPV. Caixa do bloco em todas as faces em que há superfície para ela. Sons de aumentar, diminuir e limite | `client/fpv/FovOverrides`, `CameraOutline.fovSpots` |
| Mira | Some enquanto há visão FPV e volta com o HUD | `client/hud/RetractingHud` |
| HUD | Um só link, o menor entre imagem e antena; cantos inferiores dentro das cantoneiras; bússola com oito letras em pé; coordenadas com a caixa justa; o stick do controle se desloca nos dois eixos | `fpv/LinkReading`, `client/fpv/FpvHudElements`, `transmitter/SchematicOutline` |
| Indicadores | Seguem só a linha da hotbar. Antes, um deslocamento negativo (a linha subindo antes de descer, ou passando do lugar ao voltar) era lido como "fora da tela", e eles sumiam por um instante em cada ponta | `HudRetraction.place` |

## Verificações

| Verificação | Comando | Resultado |
|---|---|---|
| Testes unitários | `test` | Passaram. Novos: `GogglesPutOnTest`, `RcuNameTest`, casos do link único em `HudMeasuresTest`, um caso em `HudRetractionTest` (a linha sai uma vez e volta uma vez), um em `AssetsTest` (a caixa de FOV encosta no modelo em cada face) |
| GameTests | `runGameTest`, sozinho e com `-Pintegrations=tweaked,curios,ftbchunks` | 126 de 126 nas duas. Novos: `equippingFromTheHandInCreativeNeverDuplicates`, `onlyTheOwnerRenamesAnRcuAndTheNameLastsAsLongAsTheBlock` |
| Capturas em jogo | `compare_in_game.py` com `fpv_goggles`, `fpv_hud`, `fpv_camera`, `tooltips` e `screens` | Vistas: a vestimenta em primeira e terceira pessoa, o HUD inteiro, a entrada e a saída do FPV, a caixa de FOV em três orientações e cinco lados cada, as descrições, e o nome editado por Enter, por clique fora e apagado |

## Validação em jogo

O usuário validou todos os itens em 2026-12-30: sons de FOV, a vestimenta em movimento, o nome do RCU nas dicas e o resto da lista. O resumo das descrições passou a aparecer sem Shift depois disso, a pedido dele.

**Limitação conhecida:** num servidor com latência, até a mensagem do servidor chegar, os óculos aparecem por um instante já na testa em terceira pessoa.
