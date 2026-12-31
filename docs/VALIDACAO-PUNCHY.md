# Validação da compatibilidade com Punchy!, Punchy! Moves e Fluid & Foolish

**Estado:** implementado — conferido num cliente automatizado com capturas de tela; aguardando validação em jogo.
**Data:** 2026-12-30
**Pedido:** compatibilidade com os mods da linha Punchy, em primeira e terceira pessoa, e com o resource pack Fluid & Foolish: nossas animações têm de funcionar com eles, e os itens e equipamentos têm de ficar na posição certa enquanto o jogador os segura.

## Ambiente

- Linux, Java 21, renderização por software (Mesa), janela de 960x600
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.15.0
- Punchy! 3.2c (primeira pessoa), Punchy! Moves 1.1 (terceira pessoa), Fluid & Foolish 1.0.2 (pack do Moves)
- Para rodar com eles: pôr os jars do Punchy! e do Punchy! Moves em `runs/client/mods` e o Fluid & Foolish em `runs/client/resourcepacks`, e rodar a task do VS Code como está. A compatibilidade vai em todo build e só liga quando o jogo encontra os mods; sem os jars, o cliente roda sem eles. Conferido nos dois casos, com Sodium e Iris na pasta
- `-Pintegrations=punchy` faz o Gradle carregar os dois mods fixados em toda execução, sem usar a pasta (se os jars também estiverem nela, o cliente abre do mesmo jeito)

## Revisão com os modelos da 0.2.1

A remodelagem visual trocou os modelos dos transmissores, o T3 virou uma maleta segurada pela alça, e vestir os óculos ganhou animação própria. Tudo abaixo foi refeito e conferido com eles:

- **Maleta do T3, primeira pessoa:** presa pela alça na mão do Punchy!, ela pendia para fora da tela. O arquivo de compatibilidade agora ergue o braço que a segura (`armTransforms`, `PUNCHY_CASE_LIFT`).
- **Transmissores, terceira pessoa:** com o braço reto do Fluid & Foolish, eles ficavam 18° tortos. Agora pendem a prumo e acompanham 35% do balanço do braço (`TransmitterRig.heldLean`, `ItemInHandLayerMixin`).
- **Maleta do T3, terceira pessoa:** a mão pegava a ponta de trás da alça, porque o Minecraft prende o item na frente da mão. A alça agora fica no centro da palma (`TransmitterShape.InHand.palm`), com e sem o Punchy! Moves, e a animação de vestir parte dali. Para rever: `python blockbench/tools/compare_in_game.py transmitter_hand`.
- **Vestir o transmissor:** a mão largava o item no primeiro quadro, porque o Punchy! já baixava o braço da mão vazia. O braço agora parte da pose de repouso, junto do item, e o clipe de "usar" do Punchy!, que inclinava o item antes, é cancelado (`onMoment`).
- **Vestir os óculos:** os dois braços da animação nova são desenhados pelo Punchy! em primeira pessoa e saem do ombro certo em terceira.
- **Braços que se inclinam** até a maleta e o mastro do T1 (`TransmitterRig.lean`) valem também com o Punchy!.

## O que acontecia antes

- **Primeira pessoa:** o Punchy! desenha as mãos por conta própria e não olha o `RenderHandEvent`. Aparecia um terceiro braço enquanto o transmissor ou os óculos se moviam, o item da mão ficava duplicado e os transmissores eram segurados de lado, com a face virada para a esquerda.
- **Terceira pessoa:** a nossa pose já valia por último, mas os clipes do pack movem também os ombros, e o braço era apontado a partir de um ombro fora do corpo.

## O que mudou

**Primeira pessoa (`integration/punchy/PunchyHands`).** Os braços continuam sendo do Punchy!, com pele, manga e armadura; nós dizemos onde eles vão pela API pública dele (`externalArmPose`), e o braço sai da pose dele e volta para ela. Nós desenhamos o transmissor e a alça.

| Chamada da API | Para quê |
|---|---|
| `externalArmPose` | leva cada braço à pose da animação; na hora de vestir, a palma acompanha o transmissor até o peito |
| `onMoment` | cancela o clipe da tecla de usar quando ela veste o transmissor ou os óculos |
| `claimArm` | nenhum clipe do Punchy! começa num braço ocupado |
| `hideLayers` (`LAYER_ITEM`) | guarda o item da mão ocupada, como na terceira pessoa |
| `offArmVisibility` | mostra a mão secundária vazia enquanto ela trabalha; ela entra pela borda da tela |
| `hideHands` | nenhuma mão por cima da visão FPV |

Se o jogador desligar o nosso suporte nas opções do Punchy!, ele deixa de perguntar e nós voltamos a desenhar os nossos braços (`FirstPersonArms`). Sem o Punchy!, nada muda.

**Itens na mão, primeira pessoa (dados).** `assets/punchy/compat/create_rc.json` traz a pose dos três transmissores, do RCU e da câmera FPV, nas duas mãos, e `assets/create_rc/punchy_rules/held.json` pede o display de primeira pessoa deles. O T1 e o T2 ficam com a face para o jogador e a mão na lateral, e o T3 pende da alça, no mesmo lugar onde a animação de vestir começa. As poses são calculadas por `node blockbench/punchy-held-poses.mjs`; mudar o display de um transmissor ou `TransmitterRig.viewInPunchyHand` exige rodar o script de novo (`PunchyHeldPosesTest` acusa a diferença). O óculos, que ganhou modelo 3D na mão, fica com a lateral da armação na palma do Punchy!, com o braço um pouco erguido, onde a animação de vestir começa (`GogglesHold.viewInPunchyHand`). Módulo GPS e antenas são sprites e já ficavam certos.

**Terceira pessoa (`client/ThirdPersonArms`).** Com o Punchy! Moves instalado, o ombro do braço ocupado volta para o corpo junto com o alcance da animação, e a animação de vestir começa onde o braço de fato segura o item. O transmissor na mão pende a prumo, qualquer que seja a pose de repouso do pack.

## O que foi conferido

Capturas de tela do cliente automatizado, com o Punchy!, o Moves e o Fluid & Foolish ligados:

| Cenário | 1ª pessoa | 3ª pessoa |
|---|---|---|
| T1, T2, T3, óculos, RCU e câmera na mão principal | certo | certo |
| Os mesmos na mão secundária | certo | certo |
| Vestir o transmissor (T2 e T3), quadro inicial incluído | certo | certo |
| Vestir os óculos, de cada mão, com uma tocha na outra | certo | certo |
| Andando com T1, T2 ou T3 na mão | – | certo |
| Levantar, usar e baixar T1, T2 e T3 | certo | certo |
| Óculos sozinhos, com espada e tocha nas mãos | certo | certo |
| Óculos com o transmissor em uso | certo | certo |
| Virando a câmera com o transmissor em uso (o corpo fica parado, porque o transmissor toma as teclas) | certo | – |
| Andando e agachado, com o transmissor pendurado | – | certo |
| Montado num carrinho | certo | certo |
| Mão principal esquerda | certo | não conferido |
| Visão FPV aberta: nenhuma mão na tela, e tudo volta ao sair | certo | certo |
| Sem o Punchy!: vestir, usar, óculos, canhoto, montado | igual a antes | igual a antes |

Testes: `PunchyHeldPosesTest`, os novos casos de `TransmitterRigTest` e `GogglesRigTest`, e `OptionalIsolationTest` com o pacote do Punchy!. GameTests com `tweaked,curios,ftbchunks`: todos os obrigatórios passando.

## A validar em jogo

- [ ] O movimento em tempo real, sobretudo a mão levando o transmissor ao peito.
- [ ] Com shaders (Iris): a mão do Punchy! com o transmissor.
- [ ] As mãos na primeira pessoa enquanto o jogador anda ou corre e baixa os óculos.
- [ ] Atacar ou minerar logo antes de levantar o transmissor: um clipe do Punchy! que já tinha começado continua por baixo da nossa pose.
- [ ] Multijogador: outro jogador com Punchy! Moves vendo as nossas animações.
- [ ] A posição do RCU e da câmera na mão, que é uma escolha estética: `blockView` em `blockbench/punchy-held-poses.mjs`.

## Limitações conhecidas

- **Só no cliente.** O Punchy! 3.2c não carrega num servidor dedicado, então `-Pintegrations=all` não o inclui e ele não entra nos GameTests. O nosso mod não precisa dele no servidor.
- **Versão mínima:** Punchy! 3.2. As versões anteriores não têm as chamadas de braço, e o NeoForge as recusa ao carregar.
- **Outros packs.** Os ajustes de primeira pessoa partem do braço em repouso do Punchy!; um pack que mude muito essa pose desloca o transmissor no primeiro instante da animação.

## Licenças

O Punchy!, o Punchy! Moves e o Fluid & Foolish são "All Rights Reserved", e a licença do Moves proíbe expressamente a análise do código. Nada deles é copiado nem distribuído: usamos a wiki oficial, a API pública `punchy.api.PunchyApi` (compilada contra o jar, como a documentação pede) e o comportamento observado em jogo. Os números medidos no script vêm de `armMatrix` e `itemMatrix`, que são dessa API.
