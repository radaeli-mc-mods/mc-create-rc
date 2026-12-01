# Arquitetura proposta e registro das POCs

Complementa `DISCOVERY-TECNICO.md`. Pacotes só são criados quando a fase correspondente precisar deles.

## Decisões (propostas, aguardando validação)

| ID | Decisão | Base |
|---|---|---|
| D01 | Sinal remoto fica fora das redes do Create e é somado na entrega, só para receptores do sublevel alvo | POC 01 |
| D02 | Hook de entrada apenas observa `receivePressed` (e Tweaked) | POC 01/06 |
| D03 | Carregamento por tickets vanilla + antecipação + force-load Sable não persistente, liberado ao fim da última sessão | POC 02 |
| D04 | RCU persiste UUID e último chunk conhecido (tracking do Sable pode ser nulo) | POC 02 |
| D05 | Servidor é autoritativo para identidade, permissão, sessão e carregamento | PRD |
| D06 | Espectadores remotos usam mini-tracker próprio, não o tracking do Sable | inspeção; POC 03 pendente |
| D07 | Câmera remota = transformação de render do sublevel × transformação local, sem Euler | PRD; POC 04 pendente |
| D08–D10 | Integrações opcionais ausentes-seguras (plugin de mixin + `ModList`) | POC 06 servidor |

## Parâmetros que dependem de profiling (fase 10)

Raio de simulação (4 propostos; 1 e 2 testados sem falha), distância FPV (8), limite de 2 sublevels/jogador e 16 global, antecipação (2 chunks), graça (5 s = 100 ticks). Picos de tick medidos vêm da geração de terreno novo (p95 até ~139 ms, máx ~523 ms a 40 m/s); mitigação possível é pré-geração por antecipação, a avaliar.

## Registro das POCs

Ambiente: Windows 11, Java 21, NeoForge 21.1.236, GameTest server ritmado a 20 TPS. Comando: `.\gradlew.bat runPocGameTest [-Pintegrations=tweaked]` (`runs/poc-gametest`, mundo apagado a cada execução). Última execução: 7 testes obrigatórios passaram (`build/poc-gametest.log`). `.\gradlew.bat build verifyPinnedDependencies` passa.

| POC | Estado | Resultado / limitação |
|---|---|---|
| 01 Roteamento de sinal | implementada — aguardando validação | Alvo isolado de vizinho e solo, sinais nativos intactos, dois pilotos, fechamento e timeout, entre dimensões. Reutilizável: `RemoteSignalRouter`. Limite: FakePlayer, sem cliente real |
| 02 Carregamento dinâmico | implementada — aguardando validação | Números em DISCOVERY seção 3. Reutilizável: `SubLevelLoader`. Limite: servidor de teste, sem jogadores reais nem restart real do servidor dedicado |
| 03 Streaming remoto | não iniciada | Desenho em DISCOVERY seção 6 |
| 04 Câmera Sable | não iniciada | idem |
| 05 Sessão integrada | não iniciada | idem; inclui FPV entre dimensões |
| 06 Tweaked Controllers | em andamento | Servidor: botões e eixos analógicos passam. Falta captura de entrada no cliente (teclado/mouse) e gamepad real, **bloqueado por falta de hardware** |

## Pendências para fechar a fase 0

1. Implementar e executar POCs 03, 04, 05 (harness de cliente `runPocClient`, screenshots e relatório).
2. Captura de entrada do ciclo original e gamepad real.
3. Investigar proteção do FTB Chunks e slot Curios (apenas leitura nesta fase).
4. Smoke de servidor dedicado: `runServer` exige aceitar o EULA; não foi aceito em nome do usuário.
5. Matriz de integrações `curios`, `ftbchunks`, `all` rodando o jogo (hoje só resolve/compila).
