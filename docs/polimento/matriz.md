# Matriz de polimento visual

Diagnóstico de 23/12/2026, no commit `ed1622d`. Os originais continuam sem mudança. O andamento está na última coluna. A régua é o [guia visual](../GUIA-VISUAL.md) e a ordem de trabalho está no [plano](../PLANO-REMODELAGEM-VISUAL.md).

| Peça | Relatório | Veredito | Principal problema | Fase | Andamento |
| --- | --- | --- | --- | --- | --- |
| Remote Control Unit | [Relatório](remote_control_unit.md) | Remodelagem parcial | Contorno preto e nenhum tom quente | 1, piloto | Opção B no jogo, aguarda avaliação |
| RC Transmitter T1 e base comum | [Relatório](basic_controller.md) | Retextura e ajuste | Tampa ruidosa, contraste quase o dobro do Linked Controller | 1, piloto | Prévia no jogo, aguarda avaliação |
| Copper Antenna | [Relatório](copper_antenna.md) | Ajuste | Peças de meio pixel | 2 | [Família B no jogo](antenas_estudo.md), aguarda avaliação |
| Brass Antenna e item incompleto | [Relatório](brass_antenna.md) | Remodelagem parcial | Parece uma espada | 2 | [Família B no jogo](antenas_estudo.md), aguarda avaliação |
| Dish Antenna | [Relatório](dish_antenna.md) | Retextura e redução | 43% de rosa | 2 | [Família B no jogo](antenas_estudo.md), aguarda avaliação |
| Aether Antenna | [Relatório](aether_antenna.md) | Remodelagem | 1% nas rampas comuns, 25 cubos | 2 | [Família B no jogo](antenas_estudo.md), aguarda avaliação |
| GPS Module | [Relatório](gps_module.md) | Refazer a peça montada | Fora da grade, seis faces coplanares | 2 | Posição escolhida: anel de rumo. Prévia depois das antenas |
| FPV Camera | [Relatório](fpv_camera.md) | Remodelagem | Lente pequena, estado com 2 texels | 3 | Diagnóstico |
| FPV Goggles e slot | [Relatório](fpv_goggles.md) | Remodelagem | Lê como orelhas, 87% neutro | 3 | Diagnóstico |
| RC Transmitter T2 | [Relatório](intermediate_controller.md) | Retextura | Latão sem brilho | 4 | Diagnóstico |
| RC Transmitter T3 | [Relatório](advanced_controller.md) | Remodelagem parcial | Teclado fechado vira dentes, 53 cubos | 4 | Diagnóstico |

## Como o diagnóstico foi feito

1. **Pranchas offline** com os mesmos JSON e texturas do jogo: [`review_sheets.py`](../../blockbench/tools/review_sheets.py) e [`review_context.py`](../../blockbench/tools/review_context.py).
2. **Medidas** iguais para o mod e para blocos do Create 6.0.10 e do Simulated 1.3.2. Os números ajudam a localizar problemas, e os limites dos aceites são metas propostas.
3. **Captura no cliente** em mundo descartável, 1280 × 720, Minecraft 1.21.1, NeoForge 21.1.265, sem shader e sem mods opcionais.

## O que falta verificar

- Óculos abaixados, teclado do T3 aberto e RCU `powered` no jogo.
- Câmera voltada para oeste, sul e baixo.
- Veículo montado, shaders, noite e visão de um segundo jogador.
- Contorno de seleção desenhado no jogo. As medidas de seleção vêm da comparação entre a forma no código e a malha.
