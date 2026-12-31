# Matriz de polimento visual

Diagnóstico de 23/12/2026, no commit `ed1622d`. Todas as peças foram promovidas em 23/12/2026: o veredito e o problema descrevem o desenho antigo. A régua é o [guia visual](../GUIA-VISUAL.md) e a ordem de trabalho está no [plano](../PLANO-REMODELAGEM-VISUAL.md).

| Peça | Relatório | Veredito | Principal problema | Fase | Andamento |
| --- | --- | --- | --- | --- | --- |
| Remote Control Unit | [Relatório](remote_control_unit.md) | Remodelagem parcial | Contorno preto e nenhum tom quente | 1, piloto | Opção B, promovida |
| RC Transmitter T1 e base comum | [Relatório](basic_controller.md) | Retextura e ajuste | Tampa ruidosa, contraste quase o dobro do Linked Controller | 1, piloto | Promovido, com os ajustes pedidos |
| Copper Antenna | [Relatório](copper_antenna.md) | Ajuste | Peças de meio pixel | 2 | [Família B](antenas_estudo.md), promovida |
| Brass Antenna e item incompleto | [Relatório](brass_antenna.md) | Remodelagem parcial | Parece uma espada | 2 | [Família B](antenas_estudo.md), promovida |
| Dish Antenna | [Relatório](dish_antenna.md) | Retextura e redução | 43% de rosa | 2 | [Família B](antenas_estudo.md), promovida |
| Ender Antenna | [Relatório](ender_antenna.md) | Remodelagem | 1% nas rampas comuns, 25 cubos | 2 | [Família B](antenas_estudo.md), promovida |
| GPS Module | [Relatório](gps_module.md) | Refazer a peça montada | Fora da grade, seis faces coplanares | 2 | Anel de rumo, promovido |
| FPV Camera | [Relatório](fpv_camera.md) | Remodelagem | Lente pequena, estado com 2 texels | 3 | Opção C, promovida |
| FPV Goggles e slot | [Relatório](fpv_goggles.md) | Remodelagem | Lê como orelhas, 87% neutro | 3 | Opção C, promovida |
| RC Transmitter T2 | [Relatório](intermediate_controller.md) | Retextura | Latão sem brilho | 4 | Promovido, com os ajustes pedidos |
| RC Transmitter T3 | [Relatório](advanced_controller.md) | Remodelagem parcial | Teclado fechado vira dentes, 53 cubos | 4 | Maleta, opção B da segunda rodada |
| Label Gun | [Relatório](label_gun.md) | Peça nova, de 30/12/2026 | — | — | Opção A do [estúdio](../studio/label-gun.html), no jogo |
| Ícones | [Relatório](icones.md) | Refazer, menos o do GPS | 64% a 73% de pixels escuros nos controles | 5 | Promovidos |

**Retextura de 31/12/2026:** todas as peças foram repintadas com os materiais do Create como régua. O que mudou em cada uma está em [retextura_materiais.md](retextura_materiais.md).

## Como o diagnóstico foi feito

1. **Pranchas offline** com os mesmos JSON e texturas do jogo: [`review_sheets.py`](../../blockbench/tools/review_sheets.py) e [`review_context.py`](../../blockbench/tools/review_context.py).
2. **Medidas** iguais para o mod e para blocos do Create 6.0.10 e do Simulated 1.3.2. Os números ajudam a localizar problemas, e os limites dos aceites são metas propostas.
3. **Captura no cliente** em mundo descartável, 1280 × 720, Minecraft 1.21.1, NeoForge 21.1.265, sem shader e sem mods opcionais.

## O que falta verificar

- RCU `powered` no jogo.
- Veículo montado, shaders, noite e visão de um segundo jogador.
- Contorno de seleção desenhado no jogo. As medidas de seleção vêm da comparação entre a forma no código e a malha.
