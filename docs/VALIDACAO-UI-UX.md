# Validação do retrabalho de UI/UX

**Estado:** implementado e revisado por capturas no jogo — aguardando uso real.
**Data:** 2026-12-25
**Plano:** [PLANO-UI-UX.md](PLANO-UI-UX.md)
**Regras de tela:** [GUIA-VISUAL.md](GUIA-VISUAL.md), seção 10

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5
- R-UI 0.15.0 **local, ainda não publicada**: o jar fica em `libs/r-ui-lib-neoforge-0.15.0.jar`, que o Git ignora, e o Gradle o usa no lugar da fixação em todo comando fora do CI. O mod já declara `[0.15.0,)`. Falta trocar a fixação (coordenada e sha1) quando a versão sair; até lá, um checkout sem esse jar, como o do CI, não compila.

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build --no-daemon --no-parallel` | BUILD SUCCESSFUL; 439 testes unitários, 0 falhas. `verifyPinnedDependencies` confere os outros artefatos e avisa que a R-UI local não foi conferida |
| GameTests sem mods opcionais | `runGameTest` | 119 de 119 em cinco de seis execuções; em uma falhou `aVehicleFlownFarAwayStaysUnderControl`, intermitente já registrado em VALIDACAO-CONTROLE-T2 |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 119 required tests passed", três execuções |
| Telas no jogo | `compare_in_game.py screens` | 150 capturas (3 tamanhos, 2 idiomas), nenhum controle coberto nem texto cortado sem tooltip |
| Arrastar um sinal para outro comando e de volta | na mesma execução | 36 de 36 trocas gravadas no transmissor vestido |
| Arrastar um botão para um analógico, parando sobre a aba | na mesma execução, em inglês | 9 de 9: a aba abriu durante o arraste e a troca foi gravada |
| Preencher o comando escolhido com itens do inventário | na mesma execução, em inglês | 9 de 9. Chama o que o Shift + clique chama, sem a tecla Shift de verdade |
| R-UI 0.15.0 | `runClient -PuiValidation` | 137 checagens em cada loader |

## O que mudou

**RCU.** Uma tela só, com os slots de upgrade de verdade, o acesso, a saída de redstone e o inventário. Substitui a home, o menu de upgrades, a tela de acesso e a da saída. A lista de jogadores aparece ao lado no modo Compartilhado. Quem não é dono abre a mesma tela com tudo travado; o servidor confere a permissão a cada clique.

**Transmissor.** Uma aba para os botões, uma para o teclado do T3 e uma por analógico, mais os gatilhos.

- Arrastar pela alça, pelo nome ou pelo par leva a frequência inteira. Soltar num comando ocupado troca os dois; parar sobre uma aba durante o arraste abre a aba.
- "Buscar links" marca com "novo" o que acabou de entrar.
- Sensibilidade, zona morta e espera são sliders, com um teste ao vivo do analógico no centro.
- "Limpar sinal" e "Tirar tecla" são ações separadas. Uma tecla que sai de outro comando avisa de qual.
- "Copiar de…" lista os controles que você carrega e mostra o que ficou de fora.

**Textos.** Os dois idiomas foram reescritos juntos. O id do RCU só aparece na tooltip com F3+H.

**Controle na mão.** Tecla, chave ou gatilho apertado só se move, sem ficar vermelho; no teclado do T3, que não afunda, a tecla apertada fica um tom mais escura. O destaque em vermelho que restava na tela de configuração saiu com o modelo 3D dela. Conferido nas capturas `transmitter_controls` e `transmitter_keypad`.

**R-UI 0.15.0.** A barra de rolagem ganhou uma faixa própria em todos os temas, que era a causa do X escondido. Entraram também as telas com slots, o arraste entre componentes e o verificador de layout.

## Defeitos que a revisão no jogo achou e que foram corrigidos

- As duas telas novas não abriam: o painel entrava na raiz sem posição.
- As abas escondidas calculavam uma largura negativa e fechavam o jogo.
- Arrastar pelo nome ou pela alça não fazia nada; só funcionava pelos slots. Corrigido na R-UI.
- A quantidade dos itens aparecia por cima dos diálogos, e a dica do campo de nome não aparecia. Corrigidos na R-UI.
- O que ficava de fora de uma cópia era listado pelo nome interno, como `tweaked.axis.3`.

## Limitações conhecidas

- Por ser um container, a tela do RCU não abre durante o FPV.
- Numa das execuções o jogo parou ao iniciar com "Found unused register callbacks", com outro jogo abrindo ao mesmo tempo. Não se repetiu nas execuções seguintes e a causa não foi investigada.

## Para validar em jogo

1. Tirar e pôr a antena e o GPS na primeira tela: clique, Shift + clique, Q e teclas da hotbar.
2. Limpar um comando com a lista rolada até o fim: nada fica atrás da barra.
3. "Buscar links" perto de receptores e reorganizar arrastando.
4. Shift + clique num item do inventário com um comando selecionado, com a tecla de verdade.
5. Comparar o quadrado de teste do analógico com a pilotagem real, com teclas, mouse e gamepad.
6. Mudar o acesso e a lista de jogadores com um segundo jogador olhando a mesma tela.
7. Conferir as telas com o JEI aberto.
