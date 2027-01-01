# Media kit

Gera o hero e as três vitrines da página do mod (`docs/gallery/media-kit/`) a partir dos modelos do repositório, com o mesmo tema do Fly By Instruments. Só as capturas do jogo precisam do Minecraft.

## Pré-requisitos

- Node 22 ou mais novo no `PATH`.
- O motor [`mc-mods-media-kit`](https://github.com/radaeli-mc-mods/mc-mods-media-kit) ao lado deste repositório (`../mc-mods-media-kit/` ou `../media-kit/`) ou em `MEDIA_KIT_HOME`, com `npm ci` e `npx playwright install chromium` executados nele.

## Comandos

Na raiz do repositório:

```sh
node tools/media-kit/cli.mjs prepare-assets   # renders 1024x1024 + provenance.json
node tools/media-kit/render-title.mjs         # título com as peças em volta
node tools/media-kit/render-hero.mjs          # grupo do hero: T1, RCU e T3
node tools/media-kit/render-logo.mjs          # logo do CurseForge e do Modrinth
node tools/media-kit/cli.mjs render --all     # PNGs + preview.html
node tools/media-kit/verify.mjs               # critérios de aceite
```

Em máquina sem GPU, use `MEDIA_KIT_GL=swiftshader`. Depois de mudar um modelo, uma textura ou um texto do manifesto, rode todos e versione o resultado.

As capturas do jogo são tiradas à parte:

```sh
python blockbench/tools/compare_in_game.py media_kit   # abre o jogo num mundo descartável
node tools/media-kit/captures.mjs                      # recorta para docs/gallery/in-game/
```

A captura do FPV usa 32 chunks de distância de renderização e espera o terreno terminar de chegar e de ser desenhado, o que leva alguns minutos. As outras revisões visuais continuam com 6.

## Arquivos

| Caminho | Conteúdo |
| --- | --- |
| `tools/media-kit/manifests/media-kit.json` | Textos, lineup do hero, vitrines e receitas dos renders |
| `tools/media-kit/stage-resources.mjs` | Monta cada peça na pose do jogo: antenas para fora, tampa do T3 aberta, antenas e GPS na RCU, câmera no chão com a cabeça para a frente, ícone do GPS Module |
| `tools/media-kit/theme/` | Tema dos mods Radaeli, cópia do Fly By Instruments; não edite só neste mod |
| `docs/gallery/create_remote_control.mctitle` | Fonte editável do título, do gerador de títulos do Minecraft |
| `docs/gallery/create_remote_control.png` | O título exportado em tamanho cheio (8192 px) |
| `tools/media-kit/render-title.mjs` | Compõe o título com o T2, a câmera FPV e os FPV Goggles, renderizados pela câmera do próprio título |
| `tools/media-kit/title-scene.mjs` | A cena do título: a câmera e a posição, o tamanho, o ângulo e a pose de cada peça |
| `tools/media-kit/render-hero.mjs` | Renderiza o grupo do hero numa cena só, com o mesmo chão, a mesma câmera e sombras projetadas |
| `tools/media-kit/hero-scene.mjs` | A cena do hero: câmera, luz e a posição, o giro e a pose do T1, da RCU e do T3 |
| `tools/media-kit/render-logo.mjs` | Renderiza o logo: o T2 no centro do disco de blueprint do Fly By Instruments (redesenhado em vetor), com os FPV Goggles pendurados na antena e saindo um pouco do disco. As peças têm a mesma borda branca do disco. A pose fica em `SCENE` |
| `docs/gallery/logo.png` | O logo, 512x512, para o CurseForge e o Modrinth. O ícone do JAR é outro, feito por `blockbench/tools/logo.py` |
| `tools/media-kit/scene.mjs` | O renderizador de cenas livres que os três scripts usam |
| `docs/gallery/create_remote_control_pieces.png` | Essa composição em tamanho cheio, para usar em outros lugares |
| `tools/media-kit/assets/title.png` | A mesma composição com 1400 px de largura, usada no hero |
| `tools/media-kit/assets/renders/` | Renders transparentes e proveniência |
| `docs/gallery/media-kit/` | `hero.png`, `transmitters.png`, `antennas.png`, `gear.png` e `preview.html` |
| `docs/gallery/in-game/` | Tela da RCU, configuração do T2 e a visão FPV |
| `docs/gallery/section-titles/` | Títulos das seções do README, iguais aos dos outros mods |

As poses repetem números de `TransmitterShape` (dobradiças do mastro do T1 e da tampa do T3): se mudarem lá, mude em `stage-resources.mjs`.

## Trocar o título

Edite o `.mctitle`, exporte o PNG para `docs/gallery/create_remote_control.png` e rode:

```sh
node tools/media-kit/render-title.mjs
node tools/media-kit/cli.mjs render --section hero
```

As posições em `title-scene.mjs` são pixels desse PNG. Para ajustar a composição sem gravar nada no repositório, `render-title.mjs --draft <arquivo.png>` desenha uma prévia pequena. Se o texto, a profundidade ou o enquadramento mudarem no gerador, confira `CAMERA` (os pontos de fuga das letras), `CREATE` e `PATCHES`.

O README carrega as imagens da `main` pelo GitHub, então elas só aparecem no CurseForge com o repositório público.
