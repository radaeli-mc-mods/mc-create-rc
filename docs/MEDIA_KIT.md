# Media kit

Gera o hero e as três vitrines da página do mod (`docs/gallery/media-kit/`) a partir dos modelos do repositório, com o mesmo tema do Fly By Instruments. Só as capturas do jogo precisam do Minecraft.

## Pré-requisitos

- Node 22 ou mais novo no `PATH`.
- O motor [`mc-mods-media-kit`](https://github.com/radaeli-mc-mods/mc-mods-media-kit) ao lado deste repositório (`../mc-mods-media-kit/` ou `../media-kit/`) ou em `MEDIA_KIT_HOME`, com `npm ci` e `npx playwright install chromium` executados nele.

## Comandos

Na raiz do repositório:

```sh
node tools/media-kit/cli.mjs prepare-assets   # renders 1024x1024 + provenance.json
node tools/media-kit/cli.mjs render --all     # PNGs + preview.html
node tools/media-kit/verify.mjs               # critérios de aceite
```

Em máquina sem GPU, use `MEDIA_KIT_GL=swiftshader`. Depois de mudar um modelo, uma textura ou um texto do manifesto, rode os três e versione o resultado.

As capturas do jogo são tiradas à parte:

```sh
python blockbench/tools/compare_in_game.py media_kit   # abre o jogo num mundo descartável
node tools/media-kit/captures.mjs                      # recorta para docs/gallery/in-game/
```

## Arquivos

| Caminho | Conteúdo |
| --- | --- |
| `tools/media-kit/manifests/media-kit.json` | Textos, lineup do hero, vitrines e receitas dos renders |
| `tools/media-kit/stage-resources.mjs` | Monta cada peça na pose do jogo: antenas para fora, tampa do T3 aberta, antenas e GPS na RCU, câmera no chão com a cabeça para a frente, ícones dos itens |
| `tools/media-kit/theme/` | Tema dos mods Radaeli, cópia do Fly By Instruments; não edite só neste mod |
| `tools/media-kit/assets/title.png` | Título do hero. **Provisório**: o nome em texto, até a arte final chegar |
| `tools/media-kit/assets/renders/` | Renders transparentes e proveniência |
| `docs/gallery/media-kit/` | `hero.png`, `transmitters.png`, `antennas.png`, `gear.png` e `preview.html` |
| `docs/gallery/in-game/` | Tela da RCU, configuração do T2 e a visão FPV |
| `docs/gallery/section-titles/` | Títulos das seções do README, iguais aos dos outros mods |

As poses repetem números de `TransmitterShape` (dobradiças do mastro do T1 e da tampa do T3): se mudarem lá, mude em `stage-resources.mjs`.

## Trocar o título

Salve a arte em `tools/media-kit/assets/title.png` (cerca de 1400 px de largura, fundo transparente) e rode `node tools/media-kit/cli.mjs render --section hero`.

O README carrega as imagens da `main` pelo GitHub, então elas só aparecem no CurseForge com o repositório público.
