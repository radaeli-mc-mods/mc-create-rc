# Validação: wrench, câmera virada, RCU em paredes e novas texturas

**Estado:** implementado, aguardando validação em jogo.
**Data:** 2026-12-31
**Pedido:** todo bloco do mod sai com SHIFT e botão direito da wrench; câmera sem antena e com a imagem sempre em pé; antena de prato que só segue quem está conectado; RCU em paredes e tetos; texturas mais próximas do Create ([relatório](polimento/retextura_materiais.md)).

## O que mudou

**Wrench.** O RCU e a câmera usam a própria remoção do Create: o bloco vai para o inventário, toca o som da wrench e respeita claims. As melhorias do RCU caem no chão, como quando ele é quebrado. O clique sem SHIFT não gira nenhum dos dois; o menu de rotação do Create gira. Um GameTest percorre todos os blocos registrados e falha se um novo não tiver isso.

**Câmera.** A antena saiu. No chão ou no teto, virada para trás em qualquer ângulo, a imagem é girada meia volta e fica em pé. A lente e o contorno não mudam. Exatamente em 0° a câmera do chão olha para cima e nada é girado.

**Antena de prato.** Segue quem pilota por aquele RCU, com o transmissor ou com o Linked Controller. Com dois pilotos, segue quem conectou primeiro. Sem piloto, volta à posição de descanso.

**RCU em paredes e tetos.** Fica na face clicada. Antenas, dipolos, anel do GPS, contorno e colisão acompanham. Na parede, as marcas do anel do GPS continuam apontando para o norte; numa parede que está de frente para o norte ou para o sul, onde isso não é possível, apontam para cima. RCUs de mundos antigos continuam em pé.

## Verificado aqui

- **Testes unitários:** todos passam, com os novos de `RcuMountTest`, `CameraPoseTest`, `AntennaMotionTest`, `CompassMotionTest` e `AssetsTest`.
- **GameTests** (`runGameTest -Pintegrations=tweaked,curios,ftbchunks`): 134, todos passam. Os novos (`BlockTests`) tiram cada bloco do mod com a wrench pelo caminho do clique do jogador, conferem que um claim impede, que as melhorias caem e que o RCU se prende à face clicada.
- **Capturas no jogo** (`compare_in_game.py`): `rcu_mounts` (as seis faces, sem nada e com cada antena, a mira do prato de todas elas e uma sessão real do T1 num veículo), `fpv_angles` (a imagem do FPV a 5° e 60°, para a frente e para trás, no chão, no teto e na parede), `rcu_antennas`, `remote_control_unit`, `rcu_gps`, `fpv_camera`, os três controles, `fpv_goggles`, `label_gun`, `icons` e `tooltips`.
- **Não visto:** o som da wrench foi conferido só no código, que é o do Create. Faltam dois jogadores, shaders e um veículo em movimento.

## Para validar em jogo

| # | Cenário | Resultado |
| --- | --- | --- |
| 1 | SHIFT e botão direito com a wrench no RCU e na câmera, no mundo e num veículo: vão para o inventário, com som | |
| 2 | O mesmo num RCU com antena e GPS: as melhorias caem | |
| 3 | O mesmo num claim de outra pessoa: nada acontece | |
| 4 | Girar o RCU e a câmera pelo menu de rotação do Create | |
| 5 | Câmera no chão e no teto virada para trás, com o veículo parado e em curva | |
| 6 | Antena de prato: parada, seguindo ao ligar o transmissor, de volta ao desligar | |
| 7 | Dois jogadores no mesmo RCU: segue o primeiro, e o segundo quando o primeiro sai | |
| 8 | RCU na parede e no teto de um veículo, com cada antena e com o GPS; montar e desmontar | |
| 9 | Texturas de dia, à noite e com shaders, ao lado de blocos do Create | |
