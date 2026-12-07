# Estudo comparativo: câmeras remotas em outros mods

Data: 2026-12-07. Fontes: JARs descompilados (Vineflower 1.11.2) de Camera Monitoring 1.6.11, Vista 1.21.1-6.0.3 e CameraCraft 2.1, todos NeoForge 1.21.1. A comparação é com a arquitetura FPV das fases 5 a 7 (`docs/ARQUITETURA.md`, F5-xx a F7-xx). O critério principal é o nosso caso de uso: **câmera presa a um sublevel do Sable em movimento, com o piloto segurando o Linked Controller ao mesmo tempo**.

> O link "cctv-camera" do CurseForge não foi conferido; o JAR estudado é o CameraCraft (`cameracraft`).

## Resumo em uma tabela

| | **Create: RC (nosso)** | **Camera Monitoring** | **Vista** | **CameraCraft** |
|---|---|---|---|---|
| Modelo | Segundo `ClientLevel` + `LevelRenderer`, alimentado por um mini-tracker por observador | "Possessão": o jogador vira espectador e é teleportado para a câmera | Zonas extras no *chunk tracking* do próprio jogador; render para textura (TV) | Teleporte do jogador (espectador) para coordenadas fixas |
| Corpo do jogador | Fica onde está, tickando, com o controle na mão | Sai do lugar; um `CameraDecoyEntity` fica no lugar | Fica onde está (a TV é vista de perto) | Sai do lugar, sem substituto |
| Pose em sublevel | `renderPose(partial)` × pose local, quaternion completo (com rolagem) | Posição pela `logicalPose` no servidor; só o **yaw** do sublevel é aplicado | `renderPose(partialTicks)`, quaternion completo | Nenhuma (não conhece Sable) |
| Chunks/entidades remotos | Tracker próprio, recentrado a cada tick pela pose lógica | Naturais: o jogador está lá | Zona quadrada de raio 4 (máx. 16) no chunk da câmera, recalculada a cada **40 ticks** | Naturais: o jogador está lá |
| Outra dimensão | Sim, isolada por construção | Sim, movendo o jogador de dimensão | Não (só força carga) | Não |
| Carregamento | Ticket de região só para câmera em sublevel | Ticket do próprio jogador | `setChunkForced` opcional (desligado por padrão) | Ticket do próprio jogador |
| Iris/Sodium | Não avaliado | Trabalho explícito (`IrisFeedPass`, `IrisCompat`) | Trabalho explícito (8 mixins de compat Iris, Sodium, DH) | Irrelevante |
| Complexidade | Alta (~1,2 mil linhas em `RemoteView` + `RemoteViewTracker`, mais mixins de servidor e cliente) | Média | Alta (mixins em `ChunkMap`, `ViewArea`, `SectionOcclusionGraph`...) | Muito baixa (MCreator) |

## Camera Monitoring

**Como funciona.** `CameraViewManager.open` grava um ponto de retorno (posição, dimensão, modo de jogo) no NBT persistente do jogador, cria uma `CameraViewEntity` invisível na lente, põe um `CameraDecoyEntity` onde o corpo estava, muda o jogador para `SPECTATOR`, teleporta-o para a lente e chama `player.setCamera(anchor)`. Ao fechar, desfaz tudo e teleporta de volta; se o servidor cair no meio, `restoreAfterCrash` usa o NBT no próximo login. Câmeras em outra dimensão movem o jogador de dimensão.

**Sublevel.** `SableCompat` é todo por reflexão (`SableCompanion`, sem dependência dura). A âncora segue a lente no tick do servidor (`SableCompat.follow`, pela `logicalPose`) e chega ao cliente pelo tracking normal de entidade (`updateInterval(1)`). A orientação do sublevel entra só como yaw (`SableCompat.yaw`); pitch e rolagem do navio são ignorados.

**Monitores.** `LiveFeedRenderer` desenha feeds em `RenderTarget` com o `LevelRenderer` do jogador, trocando o frustum. Só funciona para câmeras em chunks que o cliente já tem (`OUT_OF_RANGE` caso contrário).

**Prós**
- Simples e robusto: todo o pipeline vanilla (chunks, entidades, luz, sons, partículas, Sable) funciona sem nada novo, porque o jogador está fisicamente lá.
- Compatível com Iris por construção, com um passe dedicado para shaders.
- Recuperação de queda bem pensada (ponto de retorno persistido).

**Contras para o nosso caso**
- **O corpo sai do lugar.** O piloto deixa de estar ao lado do RCU e do controle: o alcance nativo do Linked Controller passa a ser medido da câmera, o corpo vira um *decoy*, e o modo de jogo muda para espectador. Isso contradiz o PRD (corpo fica, controle na mão) e a decisão F5-10.
- **Jitter em movimento.** A âncora anda pela `logicalPose` do servidor, uma vez por tick, e o cliente ainda interpola a entidade; o navio é desenhado pela `renderPose` interpolada. Os dois relógios não batem, e a câmera "escorrega" em relação ao casco quanto maior a velocidade.
- **Sem rolagem/arfagem.** Um avião inclinando não inclina a imagem; o horizonte fica sempre nivelado.
- Teleportar um jogador a cada tick para dentro de um sublevel em movimento pode interagir com a física/colisão do Sable de formas que não estudamos.

## Vista

**Como funciona.** Não há FPV em tela cheia remoto: o `ViewFinderController` só troca a câmera local quando o jogador opera o visor de perto. O "remoto" é a TV: `ServerCameraChunkManager` descobre, a cada 40 ticks, quais *view finders* estão sendo mostrados por TVs perto do jogador e acrescenta uma zona quadrada em volta de cada um ao *chunk tracking* do próprio jogador. Mixins fazem isso valer em todo lugar:
- `ChunkTrackingViewMixin` e `ChunkMapMixin`: a zona entra em `forEach`, `isChunkTracked` e `dropChunk`, então chunks e mudanças de bloco chegam pelo caminho vanilla.
- `ChunkMapTrackedEntityMixin`: entidades na zona são pareadas com o jogador.
- `CompatSableTrackingMixin`: `SubLevelTrackingSystem.shouldLoad` devolve `true` para sublevels dentro da zona.
- No cliente, `ClientChunkCacheStorageMixin` e `PinnedSections` mantêm esses chunks e suas seções compiladas fora do raio normal, e `VistaLevelRenderer` desenha cada feed no **mesmo** `LevelRenderer`, salvando e restaurando o estado de frustum/oclusão (`LevelRendererFrustumState`) por textura.

**Sublevel.** `SubLevelReferenceFrame` usa `renderPose(partialTicks)` no cliente e `lastPose.lerp(logicalPose)` no servidor, com quaternion completo. É o mesmo princípio da nossa decisão D07/F5-09. O centro da zona é o chunk do visor projetado para fora do sublevel (`projectChunkOutOfSubLevel`).

**Prós**
- Um único `ClientLevel` e um único `LevelRenderer`: sem chunks duplicados, sem segundo pool de buffers, sem a classe de problemas que tivemos em F5-13 e F5-14.
- Reusa os caminhos vanilla de envio, em vez de embrulhar pacotes; menos superfície para divergir do vanilla.
- Pose em sublevel correta e suave, inclusive rolagem.
- Investimento real em compatibilidade com Iris, Sodium e Distant Horizons.

**Contras para o nosso caso**
- **Zona lenta para objetos rápidos.** A zona é recalculada a cada 40 ticks em volta de um chunk fixo, com raio padrão 4. Um sublevel a 40 m/s anda 80 blocos (5 chunks) entre duas atualizações e sai da própria zona. Dá para encurtar o intervalo, mas cada mudança de zona refaz o `ChunkTrackingView`.
- **Só a mesma dimensão** recebe chunks; nossa decisão F5-04 exige isolamento entre dimensões.
- Feito para render-to-texture pequeno com taxa adaptativa (`AdaptiveUpdateScheduler`), não para substituir a tela inteira a cada frame.
- Os chunks remotos entram no nível do jogador. Para FPV em tela cheia, isso mistura o mundo do corpo com o da câmera (luz, entidades, sons no mesmo nível), que é exatamente o que separamos para rotear áudio (F7-05).

## CameraCraft

**Como funciona.** Gerado por MCreator. Até 6 câmeras **por mundo**, guardadas em variáveis globais (`XCAM1`, `ROTCAM1`...). Abrir a câmera salva a posição no `PersistentData`, muda para espectador e teleporta o jogador para as coordenadas gravadas, com yaw fixo e pitch 0; um menu aberto todo tick prende o jogador. Fechar teleporta de volta.

**Para o nosso caso:** não serve. Não conhece Sable, então uma câmera colocada num sublevel grava coordenadas do *plot* e o jogador seria teleportado para lá, longe do navio no mundo. Fica como contraexemplo: estado global por mundo, sem posse por jogador, sem recuperação de queda.

## O que isso diz sobre a nossa arquitetura

**Onde a nossa escolha se sustenta**
1. **Corpo parado é requisito, não detalhe.** Nenhum dos modelos de "possessão" (CM, CameraCraft) permite pilotar com o controle na mão enquanto se vê pela câmera. Só o nosso e o do Vista mantêm o corpo, e o Vista não tem FPV remoto em tela cheia.
2. **Pose pela `renderPose` interpolada com quaternion completo** está certa: o Vista chegou à mesma solução; o CM mostra o custo de não fazer isso (jitter e horizonte travado).
3. **Tracker que segue a pose lógica a cada tick** resolve o ponto fraco do Vista (zona que fica para trás a cada 40 ticks).
4. **Isolamento por dimensão e roteamento de áudio** dependem do segundo nível; nenhum dos outros tem isso.

**Onde os outros apontam riscos nossos**
1. **Compatibilidade com Sodium/Iris.** Os dois mods sérios investiram muito nisso; nós não avaliamos. Trocar `Minecraft.levelRenderer` por uma segunda instância é exatamente o tipo de coisa que o Sodium (que substitui o interior do `LevelRenderer`) pode não aceitar. Recomendo um teste cedo com Sodium, antes da fase 8.
2. **Custo de manter um transporte paralelo.** O Vista mostra que dá para obter chunks, mudanças de bloco e entidades pelo caminho vanilla com poucos mixins (`isChunkTracked`, `forEach`, `dropChunk`, `TrackedEntity.updatePlayer`) e um hook em `SubLevelTrackingSystem.shouldLoad`. O nosso `RemoteViewTracker` replica parte disso à mão (F5-06) e tem a limitação conhecida de `ChunkHolder` só registrar mudanças em chunks que tickam.
3. **Chunks duplicados** entre corpo e câmera: o Vista não tem esse problema; nós mitigamos parcialmente com a ordem de cópia (F5-12).

**Ideias aproveitáveis, sem mudar o modelo**
- Usar o hook do Vista em `SubLevelTrackingSystem.shouldLoad` como referência para comparar com o nosso plugin de tracking de sublevel; é uma via mais estreita e menos sujeita a mudanças internas do Sable.
- Taxa adaptativa e "sinal" de feed (`AdaptiveUpdateScheduler`, `LiveFeedRenderer.Signal`) se um dia houver monitores/telas no RCU (render-to-texture). Nesse caso, o estilo do Vista (mesmo renderer, estado de frustum por feed) é melhor que um segundo nível por tela.
- Passe dedicado para shaders do Iris (`IrisFeedPass` do CM) como ponto de partida se o teste com Iris falhar.

## Conclusão

Para FPV em tela cheia de uma câmera num sublevel em movimento, com o corpo parado pilotando, **o nosso modelo é o único dos quatro que atende ao caso de uso completo**. A possessão (CM, CameraCraft) é mais simples e mais compatível, mas tira o corpo do lugar e, no CM, ainda erra a pose em movimento. O modelo do Vista é o mais elegante na transmissão de dados, mas é preso à mesma dimensão, mistura os mundos no mesmo nível e reage devagar a objetos rápidos.

O maior risco do nosso lado não é a escolha do modelo, e sim a compatibilidade com Sodium/Iris do segundo `LevelRenderer`, que ainda não foi testada.
