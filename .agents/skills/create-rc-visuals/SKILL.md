---
name: create-rc-visuals
description: >-
  Diagnosticar, estudar, prever e promover o visual de blocos, itens e equipamentos do Create: RC. Use para modelo,
  textura, UV, ícone, seleção ou conferência no jogo de uma peça deste mod.
---

# Visual do Create: RC

Leia antes: `docs/GUIA-VISUAL.md` (régua), `docs/PLANO-REMODELAGEM-VISUAL.md` (fase e decisões) e `docs/polimento/<id>.md` (relatório da peça). Trabalhe em uma peça por vez.

## Regras

- As peças atuais, promovidas em 23/12/2026, são as aprovadas. Numa nova remodelagem, o original só muda na promoção, e a promoção só acontece quando o usuário pedir para substituir aquela peça. Aprovação visual, testes ou commit não autorizam.
- Remodelagem começa por três opções em prancha, e o usuário escolhe. Retextura vai direto para a prévia.
- A fonte de cada peça é o seu `.bbmodel`; a dos ícones, `blockbench/tools/icons.py`. Prévia é temporária: um bloco `new_<id>` ou o item com `custom_model_data=1`, que saem do mod na promoção.
- Assets do Create são All Rights Reserved: imagens com eles ficam em `runs/visual-review/`, nunca no Git.
- Simplificar não é apagar o brilho: cada superfície contínua mantém um reflexo curto.

## Exportar

| Peça | Como |
| --- | --- |
| Controle | `node blockbench/export-transmitter.mjs <arquivo.bbmodel>`. A pintura comum aos três níveis e a alça estão em `blockbench/tools/controller_paint.py`, que repinta o `.bbmodel` com `--force` |
| Label Gun | `python blockbench/tools/export_block.py blockbench/label-gun/label_gun_held.bbmodel --item`, e o ícone em `icons.py`. É a proposta A de `docs/studio/label-gun.html`, escolhida em 30/12/2026 |
| Pintura de blocos, antenas, GPS, óculos, Label Gun e T3 | `python blockbench/tools/piece_paint.py <id>` ou `all`, com `--force`, e depois exportar. Os materiais (andesito, madeira, latão, cobre) estão em `blockbench/tools/materials.py`, usados também por `controller_paint.py`: mudar a receita lá muda todas as peças |
| Bloco, antena e GPS | `python blockbench/tools/export_block.py <arquivo.bbmodel>`: o grupo `body` vira o bloco e cada estado, os outros grupos viram modelos do renderizador. Faces sempre encobertas podem ser omitidas |
| Óculos | `python blockbench/tools/export_block.py <arquivo.bbmodel> --item`. A pose na cabeça está em `GogglesRig`; a da mão, no display do `.bbmodel` e em `GogglesHold`, que têm de ser iguais |
| Ícone | `python blockbench/tools/icons.py --export`, que grava também os modelos de item e o slot do Curios |

O jogo lê da textura vinculada a cor das teclas apertadas do T3 (`TransmitterControls.HELD`, o lado escuro das teclas): não mova esse texel. Peça que muda de lugar no controle muda também em `TransmitterShape` e `TransmitterSchematic`, e os testes cobram.

## Verificar

1. Medidas e pranchas offline: `python blockbench/tools/review_sheets.py`. `CREATE_JARS` aponta os jars do Create usados como referência.
2. No jogo: `python blockbench/tools/compare_in_game.py <id>` para controles, `remote_control_unit`, `rcu_antennas`, `rcu_mounts`, `rcu_gps`, `rcu_selection`, `fpv_camera`, `fpv_angles`, `fpv_goggles`, `fpv_goggles_hand`, `transmitter_keypad` e `icons`, `blocks` para a bancada. Abre uma janela por cerca de um minuto. O carregamento do Create falha às vezes com "unused register callbacks": repita.
3. `gradlew test`. `AssetsTest` cobra densidade, planos compartilhados, orçamento de cubos e arquivos referenciados.
4. Abra as imagens e olhe antes de concluir. Métrica boa não substitui a leitura a quatro blocos, na mão e em primeira pessoa.

## Relatório

Atualize `docs/polimento/<id>.md` e a matriz: medidas antes e depois, o que foi visto no jogo e o que ficou pendente. Achado novo vira ponto numerado com evidência e aceite.
