# Validação da HUD editável do FPV (fase H1)

**Estado:** implementado — conferido num cliente de desenvolvimento por um roteiro automático e descartado depois; aguardando validação em jogo (óculos, contraption em movimento, mouse e teclado de verdade).
**Data:** 2026-12-12
**Plano:** [PLANO-HUD-E-GPS.md](PLANO-HUD-E-GPS.md), fase H1 (decisão D1 fechada; D5 adotada como recomendada: tecla `H`)

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.14.0

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build` | BUILD SUCCESSFUL; 347 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 110 required tests passed" |
| HUD padrão contra a anterior, pixel a pixel | `runClient` com probe temporário | 1280×720, escala 2: só mudam os pixels do dígito da latência (câmera e sinal, link, FOV, teclas de câmera, altitude, controle e velocidade iguais) |
| Editor num cliente | `runClient` com probe temporário | Arrastar, roda, clique direito, `Esc`, Cancelar, Restaurar padrão, restaurar um elemento, recolher o painel, escala de GUI 3 e fim da sessão com o editor aberto |

No roteiro, o FPV foi aberto com `/create_rc fpv view`, sem óculos, numa instalação estática; o aviso de sinal fraco não apareceu fora da prévia do editor, e `+`/`-`, `Shift` e os mods opcionais não foram exercitados no cliente. Ele mostrou dois defeitos do editor, corrigidos e conferidos de novo: o botão de restaurar de cada linha saía do painel, e o texto da HUD aparecia por cima dele.

## O que mudou

**Elementos.** A HUD do FPV passou a ser um conjunto de elementos (`fpv/hud/HudElement`): retículo, câmera e sinal, link e latência, aviso de sinal fraco, modo e FOV, velocidade, altitude, teclas de câmera e controle em uso. Cada um tem ligado/desligado, âncora (nove pontos), deslocamento em pixels de GUI para dentro da tela e escala de 50% a 200% em passos de 25%. O retículo só liga e desliga. A moldura, a cortina dos óculos, a estática, a placa de sinal e a mensagem de conexão perdida continuam fixas: são a própria tela.

**Regras puras.** `fpv/hud/HudLayout` resolve a caixa de um elemento numa tela, prende à tela, arredonda a escala, escolhe a âncora do terço em que o elemento foi solto e encaixa numa grade de 2 px (e nas linhas centrais, a até 4 px).

**Desenho.** `client/fpv/FpvHudElements` mede e desenha cada bloco em escala 1 na origem; `HudContent.draw` aplica posição e escala. O `TransmitterHud` deixou de ler a posição do SPD e usa o elemento `CONTROLLER`, cujo padrão fica logo acima da velocidade.

**Arquivo.** `config/create_rc-fpv-hud.json` (`fpv/hud/HudLayoutFile`, `client/fpv/HudLayoutStore`): um só por cliente, com `version` 1. Só os elementos diferentes do padrão são escritos. Um valor inutilizável derruba só o seu elemento para o padrão; um arquivo ilegível ou de versão desconhecida derruba o layout inteiro, com aviso no log, e não é sobrescrito enquanto o jogador não editar. Na primeira carga sem arquivo, o retículo vem de `fpv.showReticle`, que ficou marcada como obsoleta no `create_rc-client.toml`.

**Editor.** `client/fpv/HudEditorScreen` (R-UI), aberto com `H` durante uma sessão FPV. Não pausa, não escurece nem desfoca. Arrastar move (`Shift` desliga a grade); roda do mouse ou `+`/`-` muda a escala; clique direito liga e desliga. O painel à direita lista os elementos (ligar, escala, restaurar o elemento), recolhe, e tem "Restaurar padrão" (habilitado só com o layout editado), "Cancelar" e "Concluir". `Esc` e "Concluir" gravam; o fim da sessão fecha e grava. Elementos sem dados aparecem como prévia; desligados, esmaecidos.

**Controles enquanto o editor está aberto.** Como em qualquer tela: o `TransmitterController` envia zero, e o Linked Controller do Create e o Tweaked Controller voltam a ocioso (conferido no bytecode dos dois mods). Depois de fechar, o Linked Controller precisa ser reativado.

## Cenários automatizados

| Teste | O que cobre |
|---|---|
| `HudLayoutTest` (unitário) | Padrões iguais à HUD fixa em quatro telas e nas duas paridades; as nove âncoras; prender à tela; seguir o tamanho da tela; passos de escala; soltar em cada terço; grade e linha central; arraste com escala; retículo fixo; restaurar um e todos; `isDefault` antes e depois |
| `HudLayoutFileTest` (unitário) | Ida e volta; padrão grava só a versão; valor inválido derruba só o elemento; escala arredondada e campo ausente; versão desconhecida e arquivo ilegível; migração do retículo |

Sem GameTest: tudo é cliente.

## Para validar em jogo

1. Entrar no FPV sem arquivo de layout: a HUD está igual à anterior. Existe agora `config/create_rc-fpv-hud.json` com só a versão.
2. `H`: o editor abre com a imagem viva atrás, sem desfoque. Todos os elementos têm contorno; o nome aparece ao passar o mouse.
3. Arrastar a velocidade para o meio do topo, aumentar o bloco da câmera com a roda, desligar a altitude com clique direito. "Concluir": a HUD mostra o mesmo.
4. Recolher o painel e mover um elemento que estava sob ele.
5. `H`, mexer, "Cancelar": nada muda. `H`, "Restaurar padrão", "Concluir": volta ao original; o botão fica desabilitado.
6. Mudar a escala da GUI e o tamanho da janela: os elementos continuam nos seus cantos e dentro da tela.
7. Sair do FPV, trocar de óculos, de mundo e reiniciar o jogo: mesmo layout.
8. Com o Linked Controller ou um transmitter ativo, abrir o editor: os receptores soltam os sinais.
9. Com o editor aberto, tirar os óculos pelo servidor (ou `/create_rc fpv stop`): o editor fecha.
10. Corromper o JSON e entrar no FPV: a HUD aparece no padrão e o log avisa.
