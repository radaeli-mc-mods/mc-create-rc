# Validação — Transmissor T1: modelo, mastro dobrável e animações

> **Mudou em 24/12/2026.** O mastro não fica mais em pé: gira no plano da tampa e aponta para longe do jogador. A pintura também mudou. O estado atual está no [relatório visual](polimento/basic_controller.md#quarta-rodada-luz-e-sombra--24122026). O texto abaixo registra a primeira versão.

**Estado:** implementado; falta conferir em jogo
**Data:** 2026-12-10

Segue todos os padrões do T2 (`VALIDACAO-CONTROLE-T2.md`): mesmo item vestível, mesma alça, mesmo equipar, mesma tecla `U`, mesma HUD retrátil e mesma rede. Só o visual e as animações; ainda não vincula nem pilota.

## O que mudou

- **Item** `create_rc:basic_controller` (id provisório), "Transmissor RC (T1)", na aba de blocos funcionais e na tag `body` do Curios.
- **Modelo** (`DESIGN-CONTROLE.md` §2, proposta B do studio T1): corpo de andesito 12 × 4 × 8 com bochechas de cobre listradas, 1 pino de cobre, 1 stick à esquerda, d-pad à direita, 4 chaves de latão na borda de trás, tela de sinal e LED. 16 cubos (orçamento até 18), em 3 grupos: `body`, `stick_l` e `ant_mast` (mastro e ponta de latão).
- **Alça:** a mesma do T2. As orelhas ficam no vão entre o corpo (que começa em z 4) e a bochecha (que começa em z 5), nas duas quinas traseiras da borda de cima.
- **Na mão:** pende de pé pela lateral, como o primeiro quadro do equipar; as transformações de exibição são as de `node blockbench/transmitter-held-display.mjs basic` (a lateral do T1 fica 1 unidade mais para dentro que a do T2).

### Animações

| Movimento | Duração | O que acontece |
|---|---|---|
| `EQUIP` | 44 ticks | Igual ao T2. |
| `ACTIVATE` | 30 ticks | A esquerda pega pela bochecha e levanta, polegar no stick. A direita pega o mastro perto da ponta (deitado para a esquerda, ao longo da traseira) e o gira para cima em torno da dobradiça do canto traseiro direito até ficar em pé (clique). Depois a direita vai para a bochecha, ao lado do d-pad. |
| `DEACTIVATE` | 30 ticks | A direita sai do d-pad, pega o mastro no alto e o deita de novo para a esquerda (clique). A esquerda abaixa e solta, e ele balança. |

- **Em uso:** a esquerda fica na bochecha com o polegar no stick (que o acompanha); a direita fica na bochecha ao lado do d-pad. O T1 tem um stick só: WASD o movem (e o d-pad responde a IJKL, desde a 0.2.1), as setas não movem nada.
- **Mastro:** gira 90° em torno de z, no plano da traseira. Em pé, forma um L com as costas do controle. Como o controle em uso fica inclinado com a face para os olhos, o mastro em pé se inclina para o rosto e aparece no alto da tela em primeira pessoa.

## Código

- `transmitter/TransmitterShape`: o que muda por tier (peças, sticks, antenas, teclado, orelhas, pegadas), com `BASIC` e `INTERMEDIATE`. A antena é `Telescopic` (T2) ou `Folding` (T1).
- `TransmitterRig.handTarget`: para onde cada mão vai em um quadro, da pegada de levantar para a de uso e daí para a antena que ela abre.
- `TransmitterMotion`: `sample`, `length` e `cues` (sons) recebem o tier; o quadro ganhou `antennaLeft`, `keypad`, `leftPilot`, `rightPilot`, `leftAntenna` e `rightAntenna` (o antigo `rightOnStick` virou `rightAntenna`). O cliente guarda o tier de cada animação; o servidor usa a duração do tier vestido.
- `blockbench/transmitter-t1/basic_controller.bbmodel`, semeado do studio por `blockbench/transmitter-t1/seed-from-studio.mjs` (não rodar de novo depois de editar no Blockbench). Exportar com `node blockbench/export-transmitter.mjs blockbench/transmitter-t1/basic_controller.bbmodel`. **Desde 23/12/2026** o script de semente saiu do repositório: a fonte é o `.bbmodel`.
- `blockbench/transmitter-held-display.mjs <basic|intermediate|advanced>` substitui o `held-display.mjs` do T2.

## Verificações automáticas

| Verificação | Comando | Resultado |
|---|---|---|
| Build e testes unitários | `build --console=plain` | Passou. `AssetsTest` cobre as partes de cada tier e o orçamento de cubos; `TransmitterMotionTest` confere que cada tier começa pendurado e termina nas poses estáveis; `TransmitterRigTest` cobre orelhas, alça e pegadas de cada tier, o mastro dobrável e o caminho da mão |
| GameTests | `runGameTest` | "All 79 required tests passed". Novo: `theBasicTransmitterGoesOnAndUpWithItsOwnTiming` |

## Roteiro em jogo

Rode com `runClient -Pintegrations=tweaked,curios,ftbchunks`.

| # | Cenário | Esperado |
|---|---|---|
| 1 | Item no inventário e na mão | Ícone com o mastro deitado na traseira; na mão, pende pela lateral sem salto quando o equipar começa |
| 2 | Botão direito com a mão principal e com a secundária (F5) | Mesmo equipar do T2; a alça termina nas quinas traseiras do T1 |
| 3 | `U` (F5) | A esquerda levanta; a direita pega o mastro perto da ponta e o leva para cima, a mão acompanhando o arco; clique; a direita vai para o lado do d-pad |
| 4 | Em uso: WASD | O stick e o polegar esquerdo acompanham; a mão direita fica parada |
| 5 | `U` de novo | A direita sobe ao alto do mastro e o deita para a esquerda; clique; a esquerda abaixa e solta |
| 6 | Primeira pessoa, passos 3 e 5 | Mastro subindo e descendo atrás do controle; braços vindo das laterais |
| 7 | Alça de frente e de lado, pendurado e em uso | Nada atravessa o corpo; orelhas nas quinas de trás |
| 8 | Óculos, `Y` com o T1 em uso | A direita sai do d-pad, baixa os óculos e volta |
| 9 | Outro jogador olhando (`runClient2`) | Vê o mastro girar e as mãos certas |
