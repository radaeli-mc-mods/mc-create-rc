# Análise: FPV num modpack pesado (Voxy + Iris) e alternativas de arquitetura da câmera

Data: 2026-12-15. Fonte: `latest.log` do cliente de teste (Prism Launcher, NeoForge 21.1.265, Java 25, servidor dedicado remoto), com Voxy 1.1.0, Iris 1.8.14-beta.1, Sodium, Flywheel + colorwheel, Veil e o shader Complementary Reimagined r5.10.1 + Euphoria 1.11.7. O código citado é o de `main` em `08b3ce9`. Este documento continua o `docs/ESTUDO-CAMERAS-REMOTAS.md`, cuja conclusão era: "o maior risco do nosso lado é a compatibilidade do segundo `LevelRenderer` com Sodium/Iris". O teste em modpack confirmou esse risco, e o gatilho foi o Voxy.

## 1. Resumo

- **As duas primeiras tentativas chegaram ao mod.** O cliente recebeu `Start` e montou o nível remoto às 01:53:03 e às 01:53:08 (`RemoteView.start`, `RemoteView.java:299`). O Create: RC não lançou exceção. Elas falharam por duas causas somadas:
  1. **Conflito de tecla.** As três teclas padrão do mod são as três teclas padrão do Iris (conferido no bytecode do Iris 1.8.14): `O` é a nossa tecla de FPV e a tela de seleção de shaders do Iris, `R` é levantar o transmissor e recarregar shaders, `K` é configurar o transmissor e ligar/desligar shaders. A tela de shaders do Iris abriu às 01:52:59, 4 s antes do primeiro `Start`.
  2. **O segundo `LevelRenderer` derruba Voxy e Iris.** Cada abertura chama `setLevel` no renderer remoto. O Voxy responde criando um segundo sistema de render inteiro. Esse sistema tenta se ligar à pipeline do Iris, que já está ligada ao sistema principal (`IllegalStateException: Pipeline data already bound`). Logo depois, o Iris desliga os shaders (`enableShaders=false`) e recarrega tudo, e o Voxy recria o sistema principal várias vezes seguidas. Foram 9 sistemas criados em 25 s, contra 3 na entrada no mundo. Essa é a queda de FPS e a espera antes da tela de transição.
- **A terceira tentativa, a que funcionou (01:53:48), teve o mesmo problema.** Os shaders foram desligados de novo e ficaram desligados até o fim do log (01:56). As aberturas seguintes (01:54:41 e 01:55:03) já rodaram sem shaders.
- **O "recarregamento do LOD" visto no FPV é o segundo sistema do Voxy começando do zero.** Toda abertura cria um sistema novo para o renderer remoto, que carrega o LOD de novo (`Large amount of copies, lag will probably happen`). Todo fechamento o destrói.
- **Não dá para saber pelo log se a imagem chegou a aparecer** nas tentativas 1 e 2: o mod registra abertura e fechamento só em `DEBUG`. Ver H0-3.

## 2. Linha do tempo do log

| Hora | Linha | O que aconteceu |
|---|---|---|
| 00:49:43 – 00:49:59 | 6775 – 7734 | Entrada no servidor: 3 sistemas do Voxy criados com `IrisVoxyRenderPipeline`. Normal. |
| 01:52:59.450 | 16637 | Abre a `ShaderPackScreen` do Iris (tecla `O`, que também é a nossa). |
| 01:53:03.2 | 16638 – 16656 | **`Start` nº 1.** `RemoteView.start` → `LevelRenderer.setLevel` → `allChanged` → `voxy$reloadVoxyRenderer` → `new VoxyRenderSystem` → `IrisVoxyRenderPipeline.<init>`: `Pipeline data already bound`. |
| 01:53:03.4 – 03.7 | 16688 – 16691 | Iris destrói a pipeline e recria **sem shaders**: "Shaders are disabled because enableShaders is set to false". |
| 01:53:05 | 16697 – 16709 | Voxy acusa objetos de GPU não liberados (framebuffers, shaders, a própria `IrisVoxyRenderPipeline`) do sistema que falhou. |
| 01:53:06 – 01:53:12 | 16711 – 16852 | O Voxy é criado e destruído várias vezes. Cada destruição espera 400 ms pela GPU ("Failed to wait for gpu memory to be freed"), com cerca de 2 s entre um ciclo e outro. |
| 01:53:08.6 | 16735 – 16749 | **`Start` nº 2.** `GL_INVALID_OPERATION` dentro de `VoxyRenderSystem.<init>`, com `RemoteView.start` na pilha. |
| 01:53:13 – 01:53:15 | 16862 – 16868 | O Iris volta com o Complementary. É provável que alguém tenha apertado `K` (ligar shaders, que também é a nossa tecla de configurar o transmissor), mas o log não prova. |
| 01:53:19 – 01:53:29 | 16908 – 16982 | Mais 4 ciclos de criação/destruição do Voxy. |
| 01:53:32 – 01:53:35 | 16988 – 16999 | Menu de pausa → opções → controles → Controlling: o remapeamento das teclas. |
| 01:53:48.6 | 17003 – 17061 | **`Start` nº 3** (o que funcionou). Mesma falha e mesmos shaders desligados. Eles não voltam até o fim do log. |
| 01:54:41 / 01:54:52 | 17187 / 17245 | Sistema do Voxy criado e destruído, sem outra causa. É o padrão de uma abertura e um fechamento de FPV. |
| 01:55:03 / 01:55:16 | 17256 / 17310 | Idem. |

## 3. As duas primeiras tentativas falharam de fato?

Sim, e não foi só pelo conjunto de mods: o mod participou das duas falhas.

- **A parte do conjunto** é o conflito de tecla. Com `O` em comum, a tela de shaders do Iris abre por cima do jogo na mesma hora em que o FPV liga. `R` e `K` também colidem com o Iris: levantar o transmissor recarrega os shaders, e abrir a configuração do transmissor liga ou desliga os shaders.
- **A parte do mod** é o segundo `LevelRenderer`. Ele faz o Voxy tentar uma segunda ligação com a pipeline do Iris, que só aceita uma. Pela sequência do log, que se repetiu igual nas duas falhas com shader ligado, isso desliga os shaders do jogador. Leio essa sequência como causa: o código do Voxy não foi conferido. O desligamento dispara uma recarga global do Iris e do Voxy, com vários segundos de travamento. Isso acontece em **toda** abertura com Voxy e Iris ligados, não só nas duas primeiras.
- **Ruído com `create_rc` na pilha que não é nosso.** O `ClassNotFoundException: strm.touchnmotion.cape.CapeFollow` às 00:49:53 (linha 7327) é do Punchy Moves com o Touch & Motion. Nosso método `createRc$renderRemote` aparece na pilha só porque envolve todo `GameRenderer.renderLevel`, com ou sem FPV.
- **Ruído sem relação com o FPV.** As 8 648 linhas `Chunk not in map` do Voxy são de 00:51 a 01:51, antes de qualquer FPV. Também não são nossos os erros do ntgl, do Xaero, os blocos desconhecidos no Sable, os uniforms do Veil e o Lootr.

## 4. Por que o segundo renderer custa tanto num modpack

A decisão F5-12 deixa o renderer remoto "aquecido": ele é construído uma vez e só troca de nível entre uma visão e outra. Isso poupa os shaders vanilla, mas não poupa o que cada mod faz por renderer, e num modpack esse custo é o maior:

1. **Todo mod que se pendura no ciclo de vida do `LevelRenderer` duplica o próprio estado.** `setLevel(level)` chama `allChanged` (`RemoteView.java:299`) e `setLevel(null)` desmonta tudo (`RemoteView.java:606`), em todos os mods. O Voxy cria e destrói um sistema inteiro, com o LOD vindo do zero. O Flywheel registra a troca de backend (`colorwheel:indirect` → `flywheel:indirect`) a cada abertura. O Sodium mantém um segundo `SodiumWorldRenderer`.
2. **Peças globais supõem uma instância só.** A pipeline do Iris aceita um único sistema do Voxy: é a falha deste log. Já corrigimos duas peças desse tipo: o dispatcher do Sable (F5-15) e o pool de buffers de compilação (F5-14). Cada mod visual novo pode trazer outra.
3. **O segundo `ClientLevel` é anunciado a todos os mods** (`LevelEvent.Load`): minimapas, mods de LOD, mods de partículas e afins passam a ver um mundo que não existe para eles.
4. **Pacotes próprios de outros mods não chegam à vista remota.** O `RemoteViewTracker` só repassa pacotes vanilla e do Sable. Payloads enviados por chunk ou por entidade (`PacketDistributor.TRACKING_CHUNK`/`TRACKING_ENTITY`) vão para o nível do corpo. Na câmera, blocos e entidades modded que sincronizam por pacote próprio aparecem parados, mesmo perto do corpo.
5. **A troca de `Minecraft.level` e `Minecraft.levelRenderer` a cada frame** confunde qualquer mod que guarde esses valores no começo do frame.

Isso não se resolve corrigindo mod por mod: cada mod visual do modpack é uma nova chance de quebra.

## 5. Alternativas de arquitetura

### A0. Arquitetura atual, endurecida

Mantém o segundo nível e o segundo renderer, mais uma camada de compatibilidade: o Voxy (e o Distant Horizons, se aparecer) desligado só no renderer remoto, por integração opcional, sem mexer no renderer do jogador.

- **Prós:** pouca mudança, cobre outra dimensão, isola áudio e mundos como hoje.
- **Contras:** a FPV fica sem LOD além do raio transmitido (só névoa). Cada mod visual novo pede um gancho próprio. Os itens 3 a 5 da seção 4 continuam.

### A1. Ponto de vista extra no próprio nível do jogador (modelo do Vista) — **recomendada para a mesma dimensão**

Sem segundo `ClientLevel` nem segundo `LevelRenderer`. O servidor trata a câmera como um segundo ponto de vista do jogador, e o renderer do jogador desenha a partir da pose da câmera.

- **Servidor.** O `ChunkTrackingView` do jogador vira a união de duas áreas: em volta do corpo e em volta da câmera, recentrada a cada tick com histerese. `ChunkTrackingView` é uma interface, e `ChunkTrackingView.difference` já trata visões genéricas. Por esse caminho chegam, pela via vanilla, os chunks, as mudanças de bloco, a luz e **os pacotes de qualquer mod enviados por chunk** (`ChunkMap.getPlayers` consulta o tracking view). As entidades precisam de um mixin na distância de `TrackedEntity.updatePlayer`, os sons de um ajuste em `PlayerList.broadcast`, e o Sable de `SubLevelTrackingSystem.shouldLoad`. O Vista já faz tudo isso com poucos mixins (ver o estudo).
- **Cliente.** O `ClientChunkCache` guarda, além do quadrado em volta do corpo, uma "ilha" de chunks em volta da câmera (mixin no `Storage`, como o `ClientChunkCacheStorageMixin` do Vista). A ilha passa pelos mesmos métodos que os chunks normais, então Sodium, Voxy e o `ChunkEvent` do NeoForge a enxergam como chunks carregados comuns. A câmera principal assume a pose remota (o `CameraMixin` atual) e fica destacada, então o corpo do jogador aparece na imagem quando está no campo de visão.
- **O que isso resolve:**
  - Abrir o FPV não constrói nível, renderer, shaders nem sistema do Voxy. O custo se resume a malhar as seções da ilha. Quando a câmera está dentro do raio que o cliente já tem, que é o caso comum de drones de curto alcance, nem isso.
  - **O Voxy mantém um único sistema e desenha LOD em volta da câmera**, sem recarga. O Iris tem uma única pipeline, e entrar e sair é um corte de câmera, como um teleporte.
  - Somem os remendos que só existem por causa do segundo nível: F5-14 (pool de buffers), F5-15 (dispatcher do Sable), F5-16 (remoção das cópias de sublevel), `RemoteGear` para o jogador local, a ordem de cópia de chunks e o embrulho de pacotes para a mesma dimensão.
- **Riscos:**
  - O mixin no armazenamento de chunks do cliente pode conflitar com mods que mexem no mesmo lugar (Bobby, por exemplo).
  - O mixin de distância no tracking de entidades.
  - O alerta do estudo sobre "misturar mundos" é real, mas pequeno no nosso caso: o ouvinte de som já fica na câmera, e a regra F7-05 (sons a até 1,5 bloco do corpo tocam sem posição) continua valendo no mesmo nível.
  - O alerta sobre "zona lenta" é escolha do Vista (recalcula a cada 40 ticks), não do modelo: nós recentramos a cada tick, como o tracker atual já faz.
  - Sem Sodium, a grade vanilla (`ViewArea`) segue a câmera, e o entorno do corpo é recompilado ao sair (só no renderer vanilla).
  - **Não cobre outra dimensão**: o `ChunkMap` de outra dimensão não conhece o jogador.

### A2. Trocar o nível principal do cliente (o corpo vira o nível de fundo)

O nível remoto vira `Minecraft.level` durante o FPV, desenhado pelo único renderer. O nível do corpo fica de fundo, sem renderer, só aplicando pacotes e tickando.

- **Prós:** um renderer só. Em outra dimensão, entrar no FPV custa o mesmo que uma mudança de dimensão, caminho que todos os mods suportam.
- **Contras:** recarrega Voxy e Iris na entrada e na saída, que é justamente a queixa deste teste. E pior: payloads de mods de terceiros que escrevem em `Minecraft.getInstance().level` (muito comum) cairiam no nível errado. Esse risco não se controla de dentro do nosso mod. **Não recomendada.**

### A3. Renderer próprio e isolado (o "mundo-sombra" do discovery)

Malha os chunks remotos num nível virtual nosso (algo como o `VirtualRenderWorld` do Flywheel ou a cena do Ponder) e desenha com shaders vanilla num passe próprio.

- **Prós:** invisível para Voxy, Iris, DH e Flywheel, logo imune a esta classe de conflito. Custo previsível. O visual de "feed de câmera" (resolução menor, chiado) combina com a fantasia FPV.
- **Contras:** sem shader pack na imagem, uma diferença visual grande em modpack com shaders. É preciso refazer o desenho de entidades e, sobretudo, dos sublevels do Sable. Esforço alto. Só vale como plano B para outra dimensão.

### A4. Segundo passe para textura com o mesmo renderer

Não serve para tela cheia: dobra o custo do frame e o Iris não suporta dois passes de mundo por frame. Só faz sentido para monitores e telas no futuro, e aí o caminho é o do Vista sobre A1.

### Possessão (teleportar o jogador como espectador)

Descartada no estudo de 2026-12-07: o corpo sai do lugar e não dá para pilotar com o controle na mão.

### Comparação

| | A0 atual | A0 endurecida | **A1 ponto de vista extra** | A2 troca de nível | A3 renderer próprio |
|---|---|---|---|---|---|
| Custo de abrir | Alto: `allChanged` em todos os mods | Médio | **Baixo**: só malhar a ilha | Igual a mudar de dimensão | Baixo a médio |
| LOD (Voxy/DH) na FPV | Recarrega do zero | Nenhum | **Contínuo, sem recarga** | Recarrega | Nenhum |
| LOD do jogador ao voltar | Recarrega (com Iris) | Intacto | **Intacto** | Recarrega | Intacto |
| Shaders | Desligados pelo Voxy | Funcionam | **Funcionam, pipeline única** | Funcionam | Sem shaders na FPV |
| Pacotes de outros mods | Não chegam | Não chegam | **Chegam (via vanilla)** | Caem no nível errado | Não chegam |
| Outra dimensão | Sim | Sim | Não | Sim | Sim |
| Corpo atualizado (PRD 11.3) | Sim | Sim | Sim | Parcial | Sim |
| Esforço | — | Baixo | Médio a alto | Alto | Alto |
| Risco de compatibilidade | Alto | Médio, sem fim | Médio, concentrado em 2 ou 3 mixins | Alto | Baixo (mas visual pobre) |

## 6. Recomendação

**Imediato (H0), qualquer que seja a arquitetura.** São mudanças pequenas e independentes:

1. **Teclas padrão fora das do Iris.** Trocar `O`, `R` e `K`, evitando também as de Simple Voice Chat, JourneyMap e Xaero. Ao entrar no mundo, avisar (toast ou chat) quando uma tecla do Create: RC divide a mesma tecla com outro mapeamento.
2. **Não deixar o Voxy montar um sistema para o renderer remoto.** Por uma integração opcional `integration/voxy`, gated no `CreateRcMixinPlugin`. O ponto de gancho precisa ser achado no bytecode do Voxy 1.1.0: o handler `reloadVoxyRenderer`/`createRenderer` que ele injeta em `LevelRenderer.allChanged`. Com isso acabam a falha da pipeline do Iris, o desligamento dos shaders, a recarga do LOD principal e o travamento. A FPV perde o LOD além do raio transmitido. Isso é a A0 endurecida, como paliativo.
3. **Registrar o ciclo de vida do FPV em `INFO`, com tempos:** `Start` recebido, nível instalado (ms), primeiro frame mostrado e fechamento com motivo. Neste log, não foi possível dizer se as tentativas 1 e 2 chegaram a mostrar imagem.

**Estado do H0 (2026-12-15):** feito, falta validar em jogo. Novas teclas padrão: FPV `Y`, levantar o transmissor `U`, configurar o transmissor `I` (`Z` ficou de fora por ser o botão `m1` do layout de gamepad do T2/T3). O aviso de conflito vai para o chat no primeiro tick depois de entrar (`client/KeyConflictWarning`). O Voxy é contido por `integration/voxy/VoxyRemoteGate`, que zera `VoxyConfig.CONFIG.enabled` só durante o `setLevel` do renderer remoto: o `createRenderer` do Voxy (injetado no fim de `allChanged`, lido no bytecode do port voxy 1.1.0) desiste com "Not creating renderer due to disabled". O ciclo de vida da vista sai em `INFO` no logger `create_rc.fpv`.

**Estrutural.** A1 para a mesma dimensão, que cobre a imensa maioria dos usos (drones e aeronaves no mesmo mundo). A A0 endurecida fica só para câmeras em outra dimensão, documentada como modo de compatibilidade reduzida. Se mesmo assim for frágil demais, a A3 é o plano B. Isso pede reabrir a decisão F5-04 ("dimensões diferentes isoladas por construção") só para a mesma dimensão.

**Ordem sugerida de prova de conceito**, medindo em cada passo o tempo do `Start` ao primeiro frame, o FPS mínimo na transição, a VRAM, as linhas `Voxy render system created` (deveriam ser zero ao abrir) e se os shaders continuam ligados:

1. **P1. Câmera dentro do raio que o cliente já tem:** só a pose da câmera no renderer do jogador, sem streaming. Valida a metade de render com Sodium, Iris e Voxy: corpo visível, HUD, áudio e saída instantânea.
2. **P2. União no `ChunkTrackingView`** mais tracking de entidades, sons e `SubLevelTrackingSystem.shouldLoad` no servidor, e a ilha no `ClientChunkCache` do cliente. Valida câmera longe do corpo e sublevel rápido.
3. **P3.** Restringir o caminho do segundo nível a outra dimensão e apagar os remendos que deixaram de ser necessários.

## 7. Perguntas em aberto

- **Shaders depois do FPV:** o testador reparou que os shaders ficaram desligados depois da terceira abertura? O log diz que sim.
- **Distant Horizons:** algum modpack-alvo usa DH em vez do Voxy? Ele tem a mesma classe de problema e entra na lista do H0-2.
- **Outra dimensão:** qual o peso real de câmera em outra dimensão no jogo? Se for raro, aceitar a A0 endurecida ali é razoável. Se for central, a A3 sobe de prioridade.

## 8. POC A1, passo P1 (2026-12-15)

Implementado, falta validar em jogo.

- **Servidor:** a regra pura `fpv/LocalViewRule` decide o modo. A área é um círculo em chunks em volta do centro de rastreamento do jogador. A vista entra em modo local com distância até `viewDistance - 2` e sai acima de `viewDistance - 1`. Outra dimensão, ou `fpv.localView = false` em `create_rc-server.toml`, deixa a vista remota. `FpvService` decide o modo ao abrir a vista e de novo a cada tick e a cada troca de câmera. Quando o modo muda, manda um novo `Start` com `local` e abre ou fecha o `RemoteViewTracker`. Cada decisão sai em `INFO` (`FPV session ... view is local|remote`).
- **Cliente:** com `local`, `RemoteView` não cria `ClientLevel` nem usa o segundo `LevelRenderer`. O nível e o renderer do jogador desenham o quadro, só com a pose da câmera (`CameraMixin`, câmera destacada para o corpo aparecer). Não há limite de render distance, `setLevel` nem `Unload`. No áudio, os sons do corpo continuam sem posição e o resto toca normal.
- **Ainda não feito:** o renderer remoto continua pré-aquecido com os óculos vestidos (`FpvClient.warmRenderer`), mesmo quando a vista vai ser local. Os passos P2 (união de rastreamento no servidor e ilha de chunks no cliente) e P3 continuam abertos.

### Ajustes depois do primeiro teste (2026-12-15)

- **Corpo invisível:** o `CameraMixin` atribuía `detached = true` ao parâmetro do handler, que tem o mesmo nome do campo, e não ao campo. A câmera não ficava destacada, o vanilla pulava o jogador no passe principal e só a sombra do Iris aparecia. Agora é `this.detached`.
- **Tela de conexão na troca local → remota:** a vista remota abre por trás da local (`RemoteView.pending`), recebe e aplica o stream e, a cada quadro, o renderer remoto acha e compila as seções que a câmera vê, sem desenhar (`warmPending`, `LevelRendererInvoker`; o Sodium roda o próprio `setupTerrain`). Ela assume no mesmo quadro quando os chunks a até 2 da câmera chegaram e as seções da lente e duas à frente estão compiladas. Também assume se a vista local não consegue mais posicionar a câmera, ou depois de 4 s. Os sons do nível pendente ficam mudos, porque o nível do jogador já toca os mesmos. No teste automático, a troca levou 287 ms, sem tela de sinal e com o terreno completo no primeiro quadro remoto.
- **Margens:** a vista entra em local a até `viewDistance - 6` chunks e começa o stream remoto acima de `viewDistance - 4`. São uns 3 chunks de folga para o stream encher antes de a câmera sair do que o cliente tem.
- **Não testado:** a troca com shaders do Iris ligados e no modpack com Voxy (o preparo por trás usa o mesmo renderer remoto, ainda contido pelo `VoxyRemoteGate`).

### Validação em jogo

| # | Passo | Esperado |
|---|---|---|
| 1 | Modpack com Voxy e shaders, câmera a menos de `render distance - 2` chunks, `Y` | Log `view is local` e `Local view ... opened`, nenhuma linha `Voxy render system created`, shaders continuam ligados, LOD do Voxy não recarrega |
| 2 | Medir a transição | `Local view ... first frame shown N ms` bem menor que o da vista remota, sem queda de FPS perceptível |
| 3 | Olhar o próprio corpo pela câmera | Corpo visível, com óculos e transmissor; nenhuma mão em primeira pessoa; nenhum contorno de bloco |
| 4 | Pilotar o veículo da câmera até sair da área | Log `view is remote`, `opened behind the local view` e `took over (ready)`; nenhuma tela de sinal, nenhum terreno sumindo na troca |
| 5 | Voltar para perto | Log `view is local`, volta sem recarregar o nível do jogador |
| 6 | Câmera num sublevel em modo local | Sublevel desenhado e a câmera acompanhando o movimento dele |
| 7 | Sons | Passos e sons do próprio corpo sem posição; sons perto da câmera posicionados nela |
| 8 | `fpv.localView = false` | Tudo como antes (vista remota sempre) |
| 9 | Câmera em outra dimensão | Vista remota, como antes |

## 9. POC A1, passo P2: ilha de chunks em volta da câmera (2026-12-15)

Implementado e testado no cliente de desenvolvimento (Sodium e Iris, shaders desligados), sem modpack.

- **Regra:** a vista é local em toda a mesma dimensão até `fpv.localViewMaxDistance` chunks entre a câmera e o jogador (padrão 256, em `create_rc-server.toml`). Entra a até `max(máx - 16, máx / 2)` e sai acima do máximo. A vista remota fica para outra dimensão, para além desse limite e para `fpv.localView = false`.
- **Servidor (`fpv/island`):**
  - Em vista local, o `ChunkTrackingView` do jogador vira a união do círculo do corpo com o círculo da câmera (`UnionTrackingView`), de raio `min(fpv.viewDistance, view distance do jogador)`.
  - `mixin/ChunkMapMixin` refaz o `applyChunkTrackingView` do vanilla para essa união, com diferença incremental (`AreaDiff`, puro e testado) e os mesmos eventos de watch e unwatch do NeoForge. Por esse caminho chegam, pela via vanilla, os chunks, os blocos, a luz e os pacotes por chunk de qualquer mod.
  - As entidades usam a mais próxima entre o corpo e a câmera (`TrackedEntityMixin`). Os sons e eventos de nível saem por `PlayerListMixin` e as partículas por `ServerLevelMixin`. Os sublevels do Sable perto da câmera continuam rastreados (`SubLevelTrackingSystemMixin`).
  - A ilha segura um ticket de região só para câmera em sublevel com `loading.remoteLoading` ligado, como o stream remoto. O raio é o da ilha mais 2, porque o vanilla só envia chunks em ticking (`ChunkHolder.getChunkToSend`), e um ticket de raio r só deixa em ticking até r − 1. Com o raio igual ao da ilha, o anel de fora nunca chegava.
- **Cliente (`client/fpv/ChunkIsland`, `mixin/client/ClientChunkCacheMixin`):**
  - O servidor manda `FpvPayloads.Island` antes dos chunks. O cliente então centraliza o armazenamento de chunks entre o corpo e a câmera e o aumenta em degraus de 8, só enquanto a ilha existe. Os valores de centro e raio que o servidor pede são guardados e devolvidos quando a ilha some.
  - Os chunks que saem de todas as áreas são esquecidos pelo próprio handler vanilla, porque o redimensionamento do vanilla os descartaria sem `unload`.
- **Trocas:**
  - **Local → remoto** (passou do limite): como no P1, a remota abre por trás e assume quando pronta. A ilha fica mais 60 ticks e depois some.
  - **Remoto → local:** a local abre por trás da remota (`pendingLocal`) e assume quando os chunks em volta da câmera chegaram e a seção da lente compilou, ou 1,5 s depois de os chunks chegarem.
- **Teste automático** (jogador a 600, 4800 e 300 blocos da câmera):
  - A 600 blocos a vista fica local com terreno completo e `LINK 100%`.
  - A 4800 blocos vira remota: assumiu em 366 a 396 ms e a ilha fechou depois.
  - De volta a 300 blocos, a local assumiu em cerca de 1,5 s, sem tela de sinal.
- **Achado no caminho remoto:** um aldeão na frente do RCU aparece na vista local e falta na remota. Era o "objeto marrom" do vídeo do teste. O `RemoteViewTracker` não entrega essa entidade, e isso ficou em aberto.
- **Riscos:**
  - Mods que mexem no `ClientChunkCache` (Bobby, por exemplo) ou que contam com o centro do armazenamento no jogador.
  - O `WrapOperation` em `TrackedEntity.updatePlayer`.
  - O custo de reavaliar todas as entidades rastreadas quando a ilha muda de chunk.
  - A ilha enche por último, porque o vanilla envia primeiro os chunks mais perto do corpo.

### Validação em jogo do P2

| # | Passo | Esperado |
|---|---|---|
| 1 | Modpack com Voxy e shaders, câmera a uns 100 chunks, `Y` | `view is local`, `FPV island of ... opened`, `Chunk island applied`; terreno em volta da câmera completo, LOD do Voxy em volta dela, shaders ligados |
| 2 | Voar com o veículo da câmera para longe do corpo | `FPV island of ... moved` de tempos em tempos; terreno chegando à frente sem buracos |
| 3 | Mobs e jogadores perto da câmera | Visíveis e se mexendo; sons posicionados na câmera |
| 4 | Ir além de 256 chunks (ou mudar o limite) | `view is remote`, `took over (ready)`, depois `FPV island of ... closed` |
| 5 | Voltar | `Local view ... opened behind the remote view` e `took over`, sem tela de sinal |
| 6 | Fechar o FPV | `FPV island of ... closed` e `Chunk island removed`; nada de chunks presos longe do corpo (F3: contagem de chunks volta ao normal) |
