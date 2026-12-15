# Validação — alcance dos links remotos

**Estado:** implementado — aguardando validação em jogo (o cliente não foi executado)
**Data:** 2026-12-06
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Alcance dos links remotos" (R-01 a R-05)

## Problema relatado

Com uma contraption pilotada remotamente, ao sair do alcance padrão do Linked Controller / Redstone Link, a conexão caía e o último input ficava ativo para sempre.

Causa confirmada em GameTest: o Create só entrega a soltura (ou a expiração) de um input de controller aos receptores dentro do alcance de onde o botão foi apertado. Um receptor que recebeu 15 enquanto estava perto e saiu desse alcance com o botão apertado nunca recebe o 0. Sem a correção, o teste `aReleaseReachesAReceiverThatLeftTheNativeRange` termina com o receptor em 15 depois da soltura; com ela, em 0 no tick seguinte.

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Testes unitários | `test` | Passaram, incluindo `LinkRangeTest` e `ReachRulesTest` (novos) |
| GameTests | `runGameTest` | 59 testes registrados (56 anteriores e 3 novos de alcance); os 59 passaram |

Os testes de pilotagem que dependiam do roteamento (`PilotRoutingTests`, `PilotLifecycleTests`, `LoadingTests`) passaram a abrir uma sessão FPV pelo caminho diagnóstico (`PilotScene.awaitView`), e o `Rig` agora monta uma câmera no veículo.

## Cenários automatizados (`PilotReachTests`)

| # | Cenário | O que o teste verifica | Resultado |
|---|---|---|---|
| 1 | Só com FPV | Piloto ativo a 600 blocos sem FPV: não é roteado e o receptor fica em 0. Com o FPV aberto: 15. Fechar o FPV com o botão apertado: 0 no mesmo tick, e a pilotagem continua ativa. Reabrir: 15. Soltar: 0 | Passou |
| 2 | Soltura fora do alcance nativo | Controller sem vínculo nem sessão, a 20 blocos: o receptor do veículo e o do chão vão a 15. O jogador vai para 600 blocos com o botão apertado e solta: os dois receptores voltam a 0 | Passou |

| 3 | Voo para longe de tudo | Piloto com FPV; o teste solta os próprios chunks forçados e o ticket de force-load do fixture, e o veículo voa 1200 blocos a 40 blocos/s. Só o carregamento do mod o mantém: continua carregado, o piloto segue `ACTIVE` e roteado, o botão acende o receptor (15) e a soltura o apaga (0) | Passou |

## Revisão do carregamento (relato "perco o controle fora dos chunks carregados")

Fluxos revisados, sem defeito encontrado no servidor:

- Toda sessão (piloto ou FPV) numa instalação em sublevel pega uma referência, mesmo com a instalação já carregada, e o `SublevelLoader` põe o ticket de force-load do Sable no sublevel, além de tickets de região em volta dele e à frente do movimento.
- Com o force-load, o próprio Sable (`PhysicsChunkTicketManager`) carrega de forma síncrona os chunks por onde o sublevel passa, com ticket `ENTITY_TICKING`, em vez de mandá-lo para o armazenamento. A física continua longe dos jogadores.
- Os chunks do plot (onde ficam os blocos do veículo, incluindo os Redstone Links) sempre tickam enquanto existem (`ServerChunkCacheMixin.isPositionTicking` do Sable). Os links não saem da rede do Create por isso.
- O tracker FPV segura os chunks em volta da câmera com um ticket de região próprio.

O cenário 3 reproduz o relato no servidor e passa. Até agora não se confirmou nenhuma causa ligada ao carregamento. Para o próximo teste em jogo, foram adicionados:

- **HUD:** uma linha com os receptores no sublevel do RCU e os receptores em outros sublevels próximos (até 64 blocos). O alcance estendido só atinge o sublevel do RCU (PRD 5.4). Uma peça montada em rolamento ou dobradiça, que vira outro sublevel, responde só no alcance nativo: perder o controle dela perto de 256 blocos é esperado pelas regras atuais.
- **Log `create_rc.range`:** cada vez que o link estendido de um piloto liga ou desliga, com o motivo (sem FPV ativo, pose desconhecida, fora do alcance).

## Roteiro em jogo

1. Veículo com RCU, câmera FPV e Redstone Link receptor; Linked Controller e óculos vinculados ao RCU.
2. Com os óculos na cabeça (sem FPV), o HUD mostra a distância, "Alcance: nativo (256 blocos)" e "Link: só nativo".
3. Pilotar perto, sem FPV: funciona pelo alcance nativo. Afastar o veículo além de 256 blocos com uma tecla apertada e soltar: a saída do receptor deve desligar.
4. Abrir o FPV (tecla `Y`): o HUD mostra "Alcance: ilimitado" e "Link: estendido" enquanto o controller está ativo. Pilotar a qualquer distância.
5. Com uma tecla apertada e o veículo longe, fechar o FPV: o input remoto deve sumir na hora.
6. Voar para além do alcance nativo e da distância de visão com o FPV aberto. Se o controle cair, anotar o HUD (distância, "Link", contagem de receptores) e procurar no log por `extended link off`.

## Não exercitado

- Cliente: o HUD não foi visto em jogo.
- Alcance em blocos (`LinkRange.blocks`): coberto só por testes unitários; nenhum equipamento o fornece ainda.
