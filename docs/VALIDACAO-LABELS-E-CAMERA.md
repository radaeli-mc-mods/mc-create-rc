# Validação: labels de sinal, ângulo da câmera e óculos

**Estado:** implementado, aguardando validação em jogo. Modelo da Label Gun escolhido em 30/12/2026: a proposta A ([relatório](polimento/label_gun.md)).
**Data:** 2026-12-30
**Pedido:** óculos FPV com as informações dos óculos do Create; labels de sinal com um item novo, a Label Gun; "Pick signal" na tela dos transmissores; câmera que inverte com SHIFT e tem o ângulo regulável.

## O que mudou

**Óculos FPV.** Vestidos, contam como óculos do Create, no capacete ou num slot do Curios. Com a vista de uma câmera ligada não mostram nada, porque o jogador está olhando para outro lugar. O tooltip do item diz isso.

**Label.** Fica no próprio Redstone Link, não na frequência: dois links do mesmo sinal podem ter nomes diferentes. É salva, copiada em schematic e levada quando o veículo é montado ou desmontado. Até 24 caracteres.

**Label Gun.** O botão direito num Redstone Link abre um dialog com o sinal e o nome. Enter salva. O servidor confere de novo a cada gravação: arma na mão, alcance, permissão de construir e claims.

**Pick signal.** Abre a lista de sinais para o comando selecionado: com etiqueta em ordem alfabética, depois os sem etiqueta, cada um com o bloco em que o link está colocado ("Em Tábuas de Carvalho"; vários blocos, se o sinal tem vários links) e as frequências nos ícones e no tooltip. Entram os links do veículo vinculado, a qualquer distância, e os que estão a até 64 blocos do jogador, no mundo ou em outro veículo (`signals.nearbyRange` em `create_rc-server.toml`; 0 desliga). Um sinal que tem etiqueta em algum link não aparece de novo como "sem etiqueta". Link sem frequência não entra.

**Câmera.** Sem SHIFT, como antes: a lente aponta para onde o jogador olha. Com SHIFT, o contrário: a base fica no bloco clicado. Uma câmera no chão ou no teto guarda para que lado o jogador olhava, e o ângulo "Frente" gira a cabeça para lá com o horizonte reto. As caixas dos dois braços, com a chave inglesa, regulam o ângulo de −90° a 90°, de 5 em 5. O campo de visão fica na placa de trás e na frente, em cima e embaixo da cabeça. Câmeras de mundos antigos continuam com a mesma imagem.

## Verificado aqui

- **Testes unitários:** todos passam, com os novos de `CameraPoseTest`, `SignalCatalogTest` e os contratos da câmera em `AssetsTest`.
- **GameTests** (`runGameTest -Pintegrations=tweaked,curios,ftbchunks`): 130, todos passam. Os novos cobrem nomear um link no mundo e guardar a etiqueta, a etiqueta indo com o veículo, a lista de sinais respeitando um RCU privado, e a câmera com SHIFT e ângulo.
- **Capturas no jogo** (`compare_in_game.py`): `label_gun`, `fpv_camera`, `tooltips`, `icons` e `screens` nos dois idiomas e nos três tamanhos, sem textos cortados nem controles escondidos.
- **Não visto:** veículo de verdade em movimento, dois jogadores, shaders, Curios na tela e a Label Gun com o Punchy! (a pose foi calculada e o teste confere só os números).

## Para validar em jogo

| # | Cenário | Resultado |
| --- | --- | --- |
| 1 | Óculos FPV na cabeça e olhar para um eixo, um tanque e um link com etiqueta | |
| 2 | O mesmo com os óculos no slot do Curios | |
| 3 | Label Gun num link de um veículo em movimento | |
| 4 | Desmontar e montar o veículo: as etiquetas continuam | |
| 5 | Pick signal no T1, T2 e T3, em botão e em direção de analógico, e pilotar com o sinal escolhido | |
| 6 | Pick signal longe do veículo: só os sinais dele e os que estão perto de você | |
| 7 | Câmera no chão com SHIFT, ângulo "Frente" em 90°, e abrir o FPV: imagem reta, para onde você olhava | |
| 8 | Mudar o ângulo com o FPV de outro jogador aberto nessa câmera | |
| 9 | Câmera inclinada com shaders e com o veículo girado | |
| 10 | Label Gun na mão com o Punchy! | |
