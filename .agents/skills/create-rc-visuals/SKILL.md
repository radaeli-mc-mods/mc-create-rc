---
name: create-rc-visuals
description: >-
  Diagnosticar, estudar, prever e promover o visual de blocos, itens e equipamentos do Create: RC. Use para modelo,
  textura, UV, ícone, seleção ou comparação no jogo entre o original e a prévia de uma peça deste mod.
---

# Visual do Create: RC

Leia antes: `docs/GUIA-VISUAL.md` (régua), `docs/PLANO-REMODELAGEM-VISUAL.md` (fase e decisões) e `docs/polimento/<id>.md` (relatório da peça). Trabalhe em uma peça por vez.

## Regras

- O original só muda na promoção, e a promoção só acontece quando o usuário pedir para substituir aquela peça. Aprovação visual, testes ou commit não autorizam.
- Remodelagem começa por três opções em prancha, e o usuário escolhe. Retextura vai direto para a prévia.
- A fonte da prévia é `new_<id>.bbmodel`. O script que cria a primeira versão recusa sobrescrever. Se a prévia já existir, continue nela.
- Assets do Create são All Rights Reserved: imagens com eles ficam em `runs/visual-review/`, nunca no Git.
- Simplificar não é apagar o brilho: cada superfície contínua mantém um reflexo curto.

## Prévia

| Peça | Como aparece |
| --- | --- |
| Controle | `/give @s create_rc:<id>[custom_model_data=1]`. Inclua o nível em `TransmitterLook.hasPreview` e em `PREVIEWS` de `blockbench/transmitter-icons.mjs` |
| Óculos | `/give @s create_rc:fpv_goggles[custom_model_data=1]`. `GogglesLook` escolhe os modelos `new_fpv_goggles_worn_*` e a pose. Exporte com `export_block.py <arquivo.bbmodel> --item` |
| Bloco | `create_rc:new_<id>`, só por `/give`, sem receita e fora da aba criativa |

Blocos são exportados com `python blockbench/tools/export_block.py <arquivo.bbmodel>`: o grupo `body` vira o bloco e cada estado, os outros grupos viram modelos do renderizador. Faces sempre encobertas podem ser omitidas. O bloco de prévia usa a mesma classe do original e entra no mesmo `BlockEntityType`; compare por classe, não por bloco.

Controles são exportados com `node blockbench/export-transmitter.mjs <arquivo.bbmodel>`. O jogo lê texels da textura vinculada pela posição (`TransmitterControls`, `Screen`): não os mova.

## Verificar

1. Percentuais de cor contam só texels visíveis (`shares` em `rcu_study.py`). Medidas e pranchas offline: `python blockbench/tools/review_sheets.py`. `CREATE_JARS` aponta os jars do Create usados como referência.
2. No jogo: `python blockbench/tools/compare_in_game.py <id>` para controles, `remote_control_unit`, `rcu_antennas`, `rcu_gps`, `rcu_selection`, `fpv_camera` e `fpv_goggles`, `blocks` para a bancada. Abre uma janela por cerca de um minuto. O carregamento do Create falha às vezes com "unused register callbacks": repita.
3. `gradlew test`. `AssetsTest` cobra densidade, partes iguais, planos compartilhados e orçamento de cubos.
4. Abra as imagens e olhe antes de concluir. Métrica boa não substitui a leitura a quatro blocos, na mão e em primeira pessoa.

## Relatório

Atualize `docs/polimento/<id>.md` e a matriz: medidas antes e depois, o que foi visto no jogo e o que ficou pendente. Achado novo vira ponto numerado com evidência e aceite.
