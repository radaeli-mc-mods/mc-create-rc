# Discovery técnico — Fase 0

Estado da fase: **parcialmente implementada — aguardando validação.** As POCs de servidor (01, 02 e metade servidor da 06) estão implementadas e passam nos GameTests. As POCs de cliente (03, 04, 05 e a captura de entrada da 06) **não foram executadas**: o desenho está decidido (seção 6), mas não há código nem evidência. O critério de saída da fase **não está cumprido** enquanto isso não for feito.

## 1. Builds fixados

Coordenadas e SHA-1 ficam em `gradle/pinned-artifacts.properties` e são conferidos por `.\gradlew.bat verifyPinnedDependencies`. Repositórios Modrinth e CurseMaven são exclusivos para seus grupos.

| Componente | Versão | Origem | Licença | Uso |
|---|---|---|---|---|
| Create | 6.0.10 | Modrinth | Licença própria do Create | obrigatório |
| Sable | 2.0.5 | Modrinth (oficial) | PolyForm Shield | obrigatório |
| Create Aeronautics | 1.3.2 | Modrinth | Simulated Project License | obrigatório |
| Create: Tweaked Controllers | 1.21.1-1.2.7 | Modrinth | MIT | opcional |
| Curios | 9.6.1 (9.5.1 até a fase 7) | Modrinth | LGPL | opcional |
| FTB Chunks / Library / Teams | 2101.1.24 | CurseMaven | All Rights Reserved | opcional |
| Architectury | 13.0.11 | Modrinth | (dep. do FTB) | só dev |
| Sodium / Iris | 0.8.13 / 1.8.14-beta.1 | Modrinth | verificação de renderer | só dev |

Atenção: o JAR local do Sable no workspace difere do oficial 2.0.5; o projeto usa o oficial. Nenhum JAR é redistribuído; nenhum fonte decompilado entra no repositório. Licenças All Rights Reserved (FTB) e PolyForm Shield (Sable) exigem apenas integração por API/dependência opcional, nunca cópia de código.

Ambiente: NeoForge 21.1.236 (21.1.265 desde a fase 8), ModDevGradle 2.0.144, Gradle 8.11.1, Java 21, mappings Mojang. Execuções: `runClient`, `runServer`, `runPocGameTest`, `runPocClient`. Integrações: `-Pintegrations=curios,tweaked|all`.

## 2. Linked Controller e sinais (POC 01)

- Entrada do servidor: `LinkedControllerServerHandler.receivePressed`. Create guarda entradas manuais por jogador/frequência com expiração de 30 ticks.
- Entrega de sinal: `RedstoneLinkNetworkHandler.updateNetworkOf` chama `setReceivedStrength` para cada receptor da rede.
- Escolha: **a contribuição remota fica fora das redes do Create** e é somada apenas na entrega (dois `@WrapOperation`), e só para receptores cujo sublevel contentor é o alvo. O comportamento local do Create não é tocado. Atualização via `updateNetworkOf` sobre cópia de `networksIn(level).get(freq)`; expiração de 30 ticks espelha o Create.
- Tweaked Controllers: mesmo ponto de entrada, via `ReceivePressed`/`ReceiveAxis`; botões, eixos analógicos (4 bits por eixo) preservam precisão.
- Achado: duas sessões na mesma frequência no mesmo tick colidem no conjunto de entradas manuais nativo; a contribuição remota é por sessão, então não sofre disso. Fechar uma sessão remove só a contribuição dela.

Mixins justificados (3, todos em `create_rc_poc.mixins.json`): `LinkedControllerServerHandlerMixin` (observa a entrada, não altera), `RedstoneLinkNetworkHandlerMixin` (único ponto de composição de sinal; não há API pública), `TweakedControllerServerHandlerMixin` (condicional à presença do mod).

## 3. Carregamento dinâmico (POC 02)

Mecanismo: tickets vanilla de região (distância = ceil(meiaExtensão/16) + raio + 2) + ticket de antecipação ao longo da velocidade + ticket de force-load do Sable com codec não decodificável (não sobrevive a restart). `level.resetEmptyTime()` a cada tick. Localização do sublevel descarregado: ponteiro de tracking do Sable, com fallback para último chunk conhecido. Graça de 100 ticks; encerramento limpa tudo.

Resultados (GameTest, servidor ritmado a 20 TPS; ver `build/poc-gametest.log`):

- Voo de 1601 blocos a 40 m/s, 101 chunks cruzados: 0 ticks não carregados; tick mediano 1,2 ms, p95 128,6 ms, máx 523,1 ms. Raio 2 e raio 1: 0 ticks não carregados também.
- Retorno por terreno já gerado: p95 2,4–7,5 ms. Os picos vêm da **geração de terreno**, não do churn de tickets.
- Recuperação de estrutura descarregada: 80 ticks via `LAST_KNOWN`; após voo, 50 ticks via `TRACKING_POINT`.
- Liberação: sem tickets restantes; descarrega em 1 a 12 ticks.
- Estrutura destruída falha de forma limpa (requests, tickets e force tickets em zero).
- Block entities seguem ticando 440 ticks sem jogadores (itens 47 → 57). Controle: sem `resetEmptyTime`, o funil congelou em 39 itens.
- Achado: o ponteiro de tracking do Sable continua nulo se o sublevel descarrega antes do primeiro save; a RCU deve persistir o último chunk conhecido.

## 4. Tracking, persistência e eventos do Sable

Tracking do Sable atende só jogadores no mesmo mundo e perto; **não serve** espectadores remotos ou de outra dimensão sem mixin. Desenho: mini-tracker próprio enviando os registros de pacote do Sable, aplicados no cliente com contexto próprio. O observador de sublevel do Sable fornece criação, remoção e posição, usado pelo `SubLevelLoader`. Split/merge: tratados só como "identidade pode mudar"; validação adiada para a fase 1 (RCU com UUID persistente).

## 5. Integrações opcionais

- Tweaked: ver seção 2. Referências de classe ficam atrás de plugin de mixin e checagem `ModList`; o mod inicia sem ele.
- Curios e FTB Chunks: dependências resolvem e compilam (`-Pintegrations=all`); **a investigação de proteção do FTB Chunks durante deslocamento e o slot Curios não foi executada** nesta rodada. Fica para a fase 8, com a restrição do PRD de não contornar proteção. Feito na fase 8 (ver `ARQUITETURA.md`, F8-04 a F8-06).

## 6. Contexto físico + remoto no cliente (POCs 03–05) — NÃO EXECUTADO

Desenho decidido, sem código:

- Segundo `ClientLevel` + `LevelRenderer` (construtores confirmados nas fontes) mantidos junto ao mundo físico; troca em torno de `GameRenderer.renderLevel`; pacotes do mundo remoto aplicados trocando o `level` do `ClientPacketListener`.
- Câmera: pose = transformação de render do sublevel × transformação local da câmera, sem conversão por Euler, via mixin em `Camera`. Entidade principal não é teleportada; listener de áudio segue a câmera.
- Alternativa se o segundo `ClientLevel` falhar com Sodium/Iris: renderizar só o raio de visão remoto num mundo-sombra e documentar a perda.

## 7. Hardware pendente

Gamepad real: sem hardware. Este requisito **permanece aberto** e não pode ser declarado validado.

## 8. Mixins — resumo e protótipo vs. reutilizável

Reutilizável como base da fase 3/4: `RemoteSignalRouter`, `SubLevelLoader` e os três mixins. Descartável: `PocScene`, GameTests, `TickTimer`, `PocMixinPlugin`. Tudo vive em `src/poc` e não entra no JAR do mod.
