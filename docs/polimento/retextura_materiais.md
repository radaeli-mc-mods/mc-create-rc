# Retextura dos materiais · 31/12/2026

**Pedido.** As peças de 23/12/2026 ficaram chapadas, com pouco sombreamento. Aproximar tudo do Create, com base no bloco de Andesite Alloy, no Andesite Casing, no bloco e no lingote de latão, no Fluid Pipe e no Fluid Tank, sem encher de ruído.

![Cada peça antes, em cima, e depois, embaixo](img/retextura.png)

A forma das peças não mudou, menos a da câmera, que perdeu a antena. O que mudou foi a pintura, agora com uma receita só por material ([guia, seção 3](../GUIA-VISUAL.md#3-pintura)) em `blockbench/tools/materials.py`.

| Peça | O que mudou |
| --- | --- |
| RCU | Tampo e gabinete com contorno, bisel e veios da Andesite Alloy. Miolo com as tábuas do Andesite Casing. Bobina em três faixas de cobre, com o centro claro. Dipolos com sulco sob a ponteira. A luz desceu 1 px para ficar no meio da madeira |
| Câmera | Contorno só na placa traseira. Garfo e moldura da cabeça com bisel e veios. Madeira do Casing. Aro da lente em cobre com o claro no meio. A luz da placa desceu 1 px |
| Copper Antenna | Mastro como um cano, escuro entre as espiras, que têm o claro à esquerda |
| Brass, Dish e Ender Antenna | Latão puxado para o bronze, com sombra marrom nas pontas e um brilho curto. Luva com sulco |
| GPS | Aro de latão na mesma receita. O mostrador não mudou |
| T1 e T2 | Tampa com os veios da liga e a placa do meio com aresta. Paredes com tábuas em pé. Bochechas com bisel e veio. Mastros em segmentos |
| T3 | Maleta com as tábuas do Casing deitadas, cantoneiras e cintas de latão com bisel. Teclas, gema e antenas não mudaram |
| Óculos | Aro de cobre com a testa clara, ferro com degradê. A luz de vínculo ficou só no rádio, na lateral. A alça de couro não mudou |
| Label Gun | Corpo de liga, cabo com as tábuas do Casing, bico de cobre com bisel, latão no gatilho e na base. Sem o rolo de papel |
| Ícones | Os mesmos desenhos nos tons novos: cobre e latão do claro à esquerda para o escuro à direita, tábuas na madeira |

**T3 fechado**, antes e depois:

![T3 fechado, antes e depois](img/t3-fechado.png)

**Contorno.** Um tom mais suave que o do Create. No RCU há cinco arestas em 12 px de altura, e com o tom original as linhas pesavam mais que o material.
