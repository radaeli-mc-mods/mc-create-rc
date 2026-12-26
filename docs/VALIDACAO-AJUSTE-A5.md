# Validação do ajuste A5 — saída de redstone configurável do RCU

> **Atualizado em 2026-12-25.** A tela própria da saída virou um interruptor na tela do RCU; a regra continua a mesma. Para a tela, vale [VALIDACAO-UI-UX.md](VALIDACAO-UI-UX.md).

**Estado:** implementado — aguardando validação em jogo. GameTests e testes unitários passam; a tela nova não foi aberta num cliente.
**Data:** 2026-12-13
**Pedido:** poder desligar a saída de redstone que o RCU emite com uma sessão aberta, porque, conforme a posição, ela aciona os controles da contraption. A saída vem desligada e uma tela nova, com a mesma regra de acesso da tela de acesso, permite ligá-la.

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.14.0
- GameTests em servidor de teste sem interface (`runGameTest`), jogadores `FakePlayer`

## Resultado resumido

- `runGameTest`: 113 testes obrigatórios, todos passando, incluindo o novo `theOutputIsOffUntilTheOwnerTurnsItOn`.
- `test`: `PilotOutputRuleTest` cobre as quatro combinações de piloto ativo e saída ligada.

## O que mudou

**Onde fica a opção.** No block entity do RCU (`RemoteControlUnitBlockEntity.redstoneOutput`, chave `RedstoneOutput` no NBT). Ela viaja com o bloco quando a contraption é montada, desmontada ou salva. Ausente lê como `false`, então **todo RCU, inclusive os de mundos antigos, passa a vir sem saída** até o dono ligá-la.

**Regra.** O sinal é força total em todos os lados enquanto houver piloto ativo **e** a saída estiver ligada (`PilotOutputRule.strengthFor(activePilot, outputEnabled)`). Quem só assiste no FPV continua sem acionar nada. A propriedade `powered` do bloco passa a seguir só os pilotos: o bloco continua aceso e com o LED da antena ligado enquanto alguém pilota, mesmo com a saída desligada.

**Mudar a opção.** `RcuAccessPayloads.SetRedstoneOutput`, tratado por `RcuAccessService.setRedstoneOutput` com as mesmas checagens da tela de acesso (`resolveForEdit`): RCU indexado e carregado, jogador ao alcance, e só o dono ou um operador. A mudança atualiza os vizinhos na hora (`PilotOutput.refresh`), então vale no meio de um voo. O `Snapshot` ganhou `redstoneOutput`, e a versão do protocolo dos payloads do RCU subiu para `2`.

**Telas.** A home ganhou uma seção "Saída de redstone" abaixo do modo de acesso, com o estado (Ligada/Desligada) e o botão para a tela nova, `client/rcu/RcuOutputScreen`. É uma tela de fluxo como a de acesso: abre para quem abre o RCU, fica "SOMENTE LEITURA" para quem não é dono, tem um `Toggle` aplicado assim que é trocado, dois textos explicando a regra e o padrão, o retorno do servidor, e o botão de voltar para a home. Se o servidor recusar, ou outra pessoa mudar a opção, o toggle volta para o que o servidor diz.

## Cenários

| Cenário | Onde |
|---|---|
| RCU novo vem com a saída desligada; pilotado, o bloco acende mas não dá sinal; ligar no meio do voo dá 15 na hora; desligar volta a 0 sem encerrar o piloto | `PilotRedstoneTests.theOutputIsOffUntilTheOwnerTurnsItOn` |
| Com a saída ligada: sem piloto 0, conectando 0, ativo 15, parado 0 | `PilotRedstoneTests.theRcuPowersItsNeighboursOnlyWhileAPilotIsActive` |
| Com a saída ligada: dois pilotos mantêm o sinal até o último parar | `PilotRedstoneTests.twoPilotsOnOneInstallationKeepThePowerUntilTheLastOneStops` |
| A regra pura nas quatro combinações | `PilotOutputRuleTest` |

## Limitações conhecidas

- Não há comando equivalente em `/create_rc rcu access`; a opção só muda pela tela.
- Outra pessoa com a home aberta só vê a mudança quando a tela recebe o próximo snapshot (ao reabrir ou depois de outra edição).

## Para validar em jogo

1. Colocar um RCU novo ao lado de uma lâmpada de redstone e pilotar: o RCU acende, a lâmpada não.
2. Abrir o RCU: a home mostra "Saída de redstone: Desligada". Entrar em "Saída de redstone", ligar o toggle: retorno "Saída de redstone ligada" e a lâmpada acende enquanto alguém pilota. Desligar: apaga na hora, e o piloto continua.
3. Com outro jogador (não dono): a tela abre "SOMENTE LEITURA" e o toggle não muda.
4. Longe do RCU, ou num RCU numa contraption: a regra de alcance é a mesma da tela de acesso.
5. Montar e desmontar a contraption, salvar e recarregar: a opção continua como estava.
6. Um mundo de antes deste ajuste: os RCUs vêm sem saída até serem ligados.
