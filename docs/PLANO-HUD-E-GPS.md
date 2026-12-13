# Plano: HUD editável do FPV e upgrade GPS — Create: RC

**Data:** 2026-12-12
**Status:** H1 implementada, aguardando validação em jogo ([VALIDACAO-HUD-FPV.md](VALIDACAO-HUD-FPV.md)); H2 implementada, aguardando validação em jogo ([VALIDACAO-GPS.md](VALIDACAO-GPS.md)), com o modelo final da bússola e os dipolos retráteis. D1 fechada; D2 a D6 adotadas como recomendadas (ver o fim do documento).
**Relação com os outros planos:** entra depois dos ajustes A1 a A5 ([PLANO-AJUSTES-POS-FASE-12.md](PLANO-AJUSTES-POS-FASE-12.md)) e antes de profiling (13) e release (14) do [plano de implementação](PLANO-IMPLEMENTACAO.md). Cada fase fecha com o seu `docs/VALIDACAO-<FASE>.md`.

## Visão geral

| Fase | Tema | Depende de |
|---|---|---|
| H1 | Customização da HUD do FPV: ligar, desligar, mover e escalar cada elemento, com layout persistido | — |
| H2 | Upgrade GPS no RCU: rosa dos ventos, coordenadas e distância até o jogador no FPV | H1 (o GPS nasce como mais um elemento editável) |

H1 vem primeiro porque transforma o `FpvHud` num conjunto de elementos com posição e escala próprias. O GPS de H2 entra nesse catálogo, sem precisar de outra posição fixa no código.

---

## Fase H1 — Customização da HUD do FPV

### Estado atual

- `client/fpv/FpvHud.renderHud` desenha tudo com posições fixas calculadas a cada frame a partir de `INSET` e do tamanho da GUI:
  - **Canto superior esquerdo:** câmera (`CAM 01/03`), estado do sinal e `CTRL` quando pilotando, num único scrim.
  - **Canto superior direito:** latência, link (ícone de sinal) e antena (barras), num único scrim.
  - **Centro superior:** o modo (`FPV`) e, por 2 s após mudar, o FOV.
  - **Abaixo do modo:** o aviso piscante de sinal fraco.
  - **Canto inferior esquerdo:** velocidade, colada na borda (`speedTop`).
  - **Canto inferior direito:** altitude, a 40 px do fundo.
  - **Acima da hotbar:** a dica das teclas de troca de câmera.
  - **Centro:** o retículo opcional, ligado em `ClientConfig.showReticle` (`create_rc-client.toml`).
- `client/transmitter/TransmitterHud` desenha o controle em uso logo acima da linha de velocidade, lendo `FpvHud.speedTop`.
- Ficam de fora da edição, porque são a própria tela e não widgets: moldura e cantoneiras (`frame`, `drawBrackets`), cortina dos óculos (`drawCurtain`), estática e placa de sinal (`drawSignal`, `drawInterference`), e a mensagem `CONNECTION_LOST` fora de sessão.
- Persistência de preferência do FPV no cliente já existe em um caso: `FovOverrides` grava `config/create_rc-camera-fov.json` com Gson.

### Tarefas

1. **Catálogo de elementos (puro, `fpv/hud`).**
   - `HudElement` enum: `CAMERA_STATUS`, `LINK`, `SIGNAL_WARNING`, `MODE`, `SPEED`, `ALTITUDE`, `CONTROLLER` (o desenho do `TransmitterHud`), `CAMERA_HINT`, `RETICLE`. Cada constante sabe a sua chave de tradução (nome no editor), a âncora padrão, o deslocamento padrão e se pode ser escalada. O retículo não escala nem move: só liga e desliga.
   - `HudPlacement` record: `enabled`, `anchor` (`Anchor`, nove pontos: cantos, meios das bordas e centro), `offsetX`, `offsetY` (pixels de GUI a partir da âncora, para dentro da tela) e `scale`.
   - `HudLayout`: o mapa elemento → posicionamento, com os padrões que reproduzem exatamente a HUD atual. Regras puras: resolver a caixa de um elemento numa tela `w × h` a partir do tamanho medido, prender a caixa dentro da tela (com qualquer escala de GUI ou resolução), arredondar a escala aos passos permitidos (0,5 a 2,0, de 0,25 em 0,25), reiniciar um elemento ou o layout inteiro, e dizer se o layout é o padrão (`isDefault`), para o botão de restaurar.
   - A âncora faz o elemento acompanhar mudanças de resolução e de escala de GUI: um elemento no canto inferior direito continua lá em 1080p e em 4K.
2. **Persistência (`client/fpv/HudLayoutStore`).**
   - Arquivo `config/create_rc-fpv-hud.json`, no mesmo molde do `FovOverrides`: carregado na primeira leitura, gravado ao fechar o editor, com campo `version` para migrações futuras.
   - Valores inválidos ou de elementos desconhecidos são ignorados elemento a elemento; um arquivo ilegível cai inteiro no padrão e é logado, sem quebrar a HUD.
   - Migração do retículo: na primeira carga sem arquivo, `RETICLE.enabled` vem de `ClientConfig.showReticle`. Depois disso a chave `fpv.showReticle` sai do `create_rc-client.toml` (ou fica marcada como obsoleta por uma versão).
   - Escopo do layout (D1, fechada): um único arquivo por cliente, global. O mesmo layout vale em qualquer mundo e servidor e com qualquer par de óculos FPV: trocar de óculos não muda nada, porque o layout não é guardado no item. Layouts por servidor, por óculos ou perfis nomeados ficam fora por agora; o campo `version` deixa espaço para isso depois.
3. **Refatorar o `FpvHud` para desenhar por elemento.**
   - Cada elemento vira um par medir/desenhar: mede o seu tamanho natural em escala 1 a partir do estado atual e desenha na origem (0, 0). O `renderHud` resolve a caixa com o `HudLayout`, faz `pose().pushPose()`, `translate` e `scale`, e chama o desenho. Elemento desligado não é medido nem desenhado.
   - O scrim de cada bloco fica dentro do próprio elemento, para escalar junto.
   - `CAMERA_STATUS` e `LINK` continuam blocos de várias linhas. Separá-los em linhas independentes (latência, link e antena soltos) fica como opção futura e não entra agora.
   - O `TransmitterHud` deixa de ler `FpvHud.speedTop` e passa a ser desenhado pelo elemento `CONTROLLER`, com o padrão logo acima da velocidade. A camada de GUI dele continua registrada, mas pega a caixa no `HudLayout`.
   - A velocidade hoje encosta na borda sem margem. O padrão mantém isso com a âncora inferior esquerda e deslocamento zero.
   - O resultado com o layout padrão tem que ser idêntico, pixel a pixel, à HUD atual. É o critério de aceite da refatoração, antes do editor existir.
4. **Editor (`client/fpv/HudEditorScreen`, R-UI).**
   - Abre com uma tecla nova em `FpvKeys` (padrão em D5), só com uma sessão FPV aberta, porque a imagem remota e a HUD real precisam estar atrás.
   - A tela não pausa, não desenha fundo escurecido nem blur, e a imagem FPV continua viva atrás. Ao abrir, os inputs de piloto são soltos como em qualquer tela aberta: conferir que o `TransmitterController` e os controles do Create param de enviar enquanto o editor está aberto.
   - Cada elemento aparece com o seu contorno. Arrastar move; a roda do mouse (ou `+`/`-`) muda a escala do elemento sob o cursor; clique direito ou um botão no painel liga e desliga.
   - Painel lateral recolhível com a lista de elementos: caixa de ligar/desligar, escala atual e "Restaurar" por elemento.
   - Botão "Restaurar padrão" para o layout inteiro, habilitado só quando o layout difere do padrão (`HudLayout.isDefault()`), e desabilitado quando não há nada a restaurar. Restaurar volta todos os elementos à posição, escala e estado padrão, ainda dentro do editor: "Cancelar" desfaz, "Concluir" grava. Com o padrão gravado, o arquivo pode ser apagado ou reescrito só com `version`.
   - Ao soltar, o elemento se prende à âncora mais próxima (o canto, meio de borda ou centro do terço da tela onde ficou) e o deslocamento é recalculado a partir dela. Encaixe em grade de 2 px com `Shift` para desligar. Guias aparecem nas bordas, no centro e na faixa da hotbar vanilla.
   - Elementos que não têm dados no momento (aviso de sinal fraco, dica de troca de câmera com uma câmera só, controle sem nada em uso, e o GPS em H2 sem upgrade) aparecem como prévia com textos de exemplo, para poderem ser posicionados.
   - Elementos desligados aparecem esmaecidos no editor e somem da HUD.
   - `Esc` ou "Concluir" grava e fecha. "Cancelar" descarta as mudanças da sessão do editor.
   - Encerrar a sessão FPV com o editor aberto fecha o editor e grava.
5. **Textos.** Nome de cada elemento, botões e dicas do editor, e o nome da tecla, em `en_us` e `pt_br`.

### Saída

- Com o layout padrão, a HUD do FPV fica igual à atual.
- No FPV, a tecla do editor abre a edição com a imagem viva atrás. Cada elemento pode ser ligado, desligado, arrastado e escalado; "Restaurar" volta um elemento ao padrão, e "Restaurar padrão", habilitado só com o layout editado, volta todos.
- Trocar de óculos FPV, de mundo ou de servidor mantém o mesmo layout.
- O layout sobrevive a sair do FPV, trocar de mundo e reiniciar o jogo, e se ajusta ao mudar a escala da GUI ou o tamanho da janela, sem sair da tela.
- Um `create_rc-fpv-hud.json` corrompido não quebra a HUD.
- Testes: unitários de `HudLayout` (resolver âncoras, prender à tela, passos de escala, encaixe na âncora mais próxima, reiniciar, `isDefault` antes e depois de editar e de restaurar) e do leitor/gravador do JSON (ida e volta, campos inválidos, versão desconhecida, migração do retículo). Sem GameTest: tudo é cliente.
- `docs/VALIDACAO-HUD-FPV.md` com o roteiro em jogo.

---

## Fase H2 — Upgrade GPS

### Estado atual

- `rcu/UpgradeType` tem só `ANTENNA`. O slot é o `ordinal()`, e o container (`RcuUpgradeContainer`), o menu, o salvamento e a home do RCU (`RcuHomeScreen`, um card por tipo a partir de `UpgradeType.impact`) seguem do enum. Adicionar uma constante aumenta o container; o `ContainerHelper` grava o índice de cada slot, então um RCU salvo com um slot só carrega sem perda.
- O nível da antena é espelhado no índice (`RcuEntry.antennaTier`) em seis pontos do `RcuRegistry` (troca de upgrade, colocação, relocação, reconciliação e merge), para o servidor ler sem tocar o bloco.
- A posição de mundo de um RCU já é calculada em `range/RemoteReach.positionOf`: a pose lógica do sublevel quando carregado, ou a posição que o Sable salvou quando não.
- O `FpvPayloads.Status` vai ao observador a cada 5 ticks com sinal, velocidade, piloto e link.
- O cliente já sabe a pose da câmera remota (`RemoteView.pose`, usada na altitude) e a posição do próprio jogador.

### Tarefas

1. **Item e receita.**
   - Item `create_rc:gps_module`, tier único, empilha até 1 (como a antena). Modelo e textura no estilo dos itens de upgrade existentes, com sprite de inventário.
   - Receita com peças do Create (proposta em D4).
   - Entra na aba criativa do mod e ganha tooltip no padrão de A5 (se A5 já tiver saído).
2. **Tipo de upgrade.**
   - `UpgradeType.GPS`: `accepts` aceita só o `gps_module`; `impact` descreve "Navegação no FPV: bússola, coordenadas e distância" instalado, e "Sem navegação no FPV" com o slot vazio. A home do RCU e o menu de upgrades ganham o card e o slot sem mudança própria.
   - Conferir o layout do `RcuUpgradesScreen` com dois slots.
   - Decidir se o GPS aparece no modelo do bloco do RCU, como a antena (D6). Se sim, segue o caminho do `RcuAntennaRenderer` com um modelo gerado.
3. **Espelho no índice.**
   - `RcuEntry` ganha `gps` (boolean), gravado em `RcuSavedData` com uma chave nova (ausente lê como `false`).
   - Para não repetir os seis pontos do `RcuRegistry`, o par antena + GPS passa a ser um record `UpgradeMirror` lido do block entity (`unit.upgradeMirror()`) e comparado de uma vez (`entry.withUpgrades(...)`). O `antennaTier` existente migra para dentro dele.
   - Merge (`RcuMergeRules`): o RCU escolhido leva os seus upgrades; os aliases não somam nada.
4. **Dados para o cliente.**
   - O `Status` ganha um bloco opcional do GPS: `boolean gps` e, quando verdadeiro, a posição de mundo do RCU (três `double`). Sem GPS instalado, nada além do boolean é enviado.
   - A posição vem de `RemoteReach.positionOf`, a mesma usada para o alcance, para os dois números nunca discordarem.
   - O que é mostrado é a posição do RCU, que fica na contraption, e não a da câmera, que pode estar estática fora dela (D3).
   - Distância e direção são calculadas no cliente a partir da posição recebida e da posição local do jogador, que se move a cada frame. O servidor não precisa mandar a posição do jogador.
   - Jogador e contraption em dimensões diferentes: o servidor manda `gps` verdadeiro com a posição, mais um `sameDimension` falso; o cliente mostra as coordenadas e troca distância e marcador por `--`.
5. **Regras puras (`fpv/gps`).**
   - `GpsReadout`: rumo do jogador visto da contraption (graus a partir do norte), rumo relativo à direção da câmera, distância horizontal e 3D, formatação (`m` até 1000, `km` com uma casa depois) e o ponto cardeal de 8 direções.
   - Testes unitários com os quatro quadrantes, jogador exatamente em cima, distância zero e a convenção de yaw do Minecraft (sul = 0°, oeste = 90°).
6. **Elemento `GPS` na HUD.**
   - Nova constante em `HudElement`. O padrão fica no canto inferior direito, acima da altitude. Pode mover, escalar e desligar como os outros.
   - Desenho: uma rosa dos ventos circular girando com o yaw da câmera (N em destaque), a contraption no centro e um marcador na borda apontando para o jogador. Embaixo, as coordenadas `X Y Z` da contraption e a distância até o jogador.
   - Traço em linhas brancas finas, no estilo do esquema do controle (`SchematicPainter.drawOutline`), para manter a HUD coerente e escalar sem serrilhar.
   - Sem o upgrade, o elemento não é desenhado na HUD, mas continua no editor como prévia marcada "requer upgrade GPS".
   - Sem sinal (`SIGNAL_LOST`) ou conectando, o GPS congela na última posição recebida, em cor apagada e com a marca "SEM FIX" (D2). Antes da primeira posição, mostra `--`.
   - Tirar o GPS do RCU com o FPV aberto some com o elemento no próximo `Status`.
7. **Textos.** Item, tooltip, linhas de impacto, marca "SEM FIX", "requer upgrade GPS" e pontos cardeais, em `en_us` e `pt_br`.

### Saída

- Instalar o GPS no RCU faz aparecer, no FPV daquela instalação, a rosa dos ventos girando com a câmera, apontando para o jogador, com as coordenadas da contraption e a distância até o jogador.
- Remover o GPS some com o elemento sem fechar a sessão. A home do RCU mostra o card do GPS com o impacto.
- O GPS sobrevive a salvar e recarregar o mundo, a desmontar e remontar a contraption e a merges.
- O elemento do GPS se move, escala e desliga no editor da H1.
- Testes: unitários de `GpsReadout`; GameTests de espelho do GPS no `RcuEntry` (instalar, remover, salvar e recarregar, merge) e de `Status` com e sem o bloco do GPS.
- `docs/VALIDACAO-GPS.md` com o roteiro em jogo.

---

## Decisões abertas

| # | Pergunta | Recomendação |
|---|---|---|
| D1 | Onde o layout da HUD fica salvo? | **Fechada (2026-12-12):** um único arquivo no cliente, global. Trocar de óculos FPV carrega o mesmo layout. O editor tem um botão para restaurar o padrão quando o layout foi editado. |
| D2 | O que o GPS mostra sem sinal? | Congela na última posição, apagado, com "SEM FIX". Esconder tira a única pista de onde a contraption ficou; atualizar sem sinal anula o sentido do alcance. |
| D3 | O GPS mostra a posição do RCU ou da câmera? | Do RCU: é a contraption. A câmera pode ser estática e distante dela. |
| D4 | Receita do GPS. | Bússola no centro, mecanismo de precisão, tubo de elétron e chapas de latão em volta, no padrão das antenas. |
| D5 | Tecla padrão do editor da HUD. | `H`, configurável. Conferir conflito com o `O` do FPV, o `R` do transmitter e as teclas de câmera e FOV. |
| D6 | O GPS aparece no modelo do RCU quando instalado? | Sim, uma peça pequena ao lado da antena, se couber sem colidir com os modelos de antena. Pode ficar para depois sem bloquear o resto. |
