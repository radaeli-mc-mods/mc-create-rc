# RC Transmitter T3 · diagnóstico visual

**Veredito: remodelagem parcial e retextura completa.** Segue os pontos 1 a 5 do [T1](basic_controller.md#comum-aos-três-níveis). É a peça com mais excesso de modelagem do mod, a mesma crítica que as horns receberam no lançamento.

![Prancha](img/advanced_controller.png)

## Maleta · 23/12/2026

O desenho com gavetas não agradou no jogo. Entre três propostas novas, a escolhida foi a **B, maleta**. É o desenho atual do jogo.

![Fechada](img/maleta.png)

![Aberta](img/maleta_aberta.png)

| Pedido | Como ficou |
| --- | --- |
| Base rasa, tampa funda | Base de 3 px com os controles 1 px abaixo da borda. Tampa de 4 px |
| Teclado bem acabado | 40 teclas de 1,5 px em relevo, com face, lateral e luz próprias, sobre fundo escuro com moldura |
| Luz e sombra sem ruído | Faixas largas do mesmo material, aresta clara em cima e à esquerda, sombra de contato. Contraste médio 9,2 |
| Antenas sem base verde | A seção larga sai direto da cantoneira de latão. O verde ficou só na ponta |
| Antenas retráteis | 3 seções, de 2, 1,5 e 1 px de largura, 8 de comprimento cada |
| Alça | Na traseira, entre as dobradiças. Desequipado, o jogador carrega a maleta por ela |
| Botões de latão juntos | 4 no meio, cada um com canto claro e escuro, separados por uma fresta de 0,25 px |
| Gema da tampa | Os tons do cristal da Ender Antenna. Virou o [botão de ligar](#botão-de-ligar--23122026) |

| Medida | Gavetas | Maleta |
| --- | ---: | ---: |
| Cubos, aberto | 59 | 102, sendo 40 teclas |
| Cubos desenhados na mão, fechado | 59 | 32 |
| Cores | 21 | 42 |
| Pares de faces coplanares, fechado | 0 | 0 |

- **Orçamento.** Sem as teclas são 62 cubos, 6 acima da referência: o aro do botão usa 8. Fechada, a maleta não desenha controles, sticks nem teclas.
- **Primeira pessoa.** A maleta fica mais longe que o T1 e o T2: cabem na tela todos os controles e as 5 fileiras, com a tampa abaixo da mira. Os braços se inclinam até ela (`TransmitterRig.lean`).
- **Alça de pescoço.** Contorna a borda da tampa fechada em vez de atravessá-la.
- **Telas.** A escolha de controle mostra a tampa ao lado do corpo. O HUD do FPV mostra a tampa aberta acima do corpo, com as pontas das duas antenas.

Visto no jogo: na mão em primeira e terceira pessoa, vestida, abrindo, em uso, de lado, de frente, com teclas acesas, na tela de configuração e na escolha de controle. [Comparação](../../runs/visual-review/jogo/advanced_controller/comparacao.png), arquivo local. O desenho do HUD foi conferido fora do jogo, a partir dos traços que ele usa.

**Pendente:** sessão de FPV real, luz apagando ao perder o sinal, mão esquerda como principal, noite e shaders.

## Botão de ligar · 23/12/2026

A abertura era longa demais. A gema da tampa virou um botão, e apertá-lo abre a maleta. As linhas do tempo estão em `TransmitterMotion`.

| | Antes | Agora |
| --- | ---: | ---: |
| Abrir | 60 ticks, 3 s | 33 ticks, 1,65 s |
| Fechar | 62 ticks, 3,1 s | 25 ticks, 1,25 s |

**Abrir**

| Tick | O que acontece |
| ---: | --- |
| 0 a 7 | A mão esquerda ergue a maleta por baixo. A direita vem para cima do botão |
| 3 a 8 | A mão desce desacelerando e pousa no botão |
| 8 a 11 | Ela aperta sem tranco: o botão afunda 1,5 px e a maleta cede 1 px junto. No 11 vem o clique |
| 11 a 14 | As duas antenas disparam juntas e travam |
| 12,5 a 17 | A mão se levanta para o lado e a maleta volta. O botão fica em 0,95 px, quase metade dos 2 de altura, durante o uso |
| 14 a 20 | As antenas balançam até acalmar. No 16,5 as pontas acendem, com um toque de ametista |
| 17,5 a 23 | A mão direita desce até o trinco, e a maleta cede um pouco, pegando impulso |
| 23 a 28,5 | A mão leva a tampa para trás, e a tampa quica no fim |
| 27 a 33 | As duas mãos vão para os sticks |

**Fechar**

| Tick | O que acontece |
| ---: | --- |
| 0 a 4 | A mão esquerda apoia a maleta por baixo. A direita pega a tampa |
| 3 a 8 | A tampa cai acelerando e fecha com um clique |
| 8,5 a 11,5 | O botão salta para fora, passa um pouco do ponto e volta. As antenas se recolhem sozinhas |
| 12 a 15,5 | As mãos soltam e a maleta cai até a alça segurar |
| 15,5 a 25 | Ela balança até parar |

- **Toque, não golpe.** A primeira versão batia no botão com um tapa, com um clarão na gema. Em 24/12/2026 virou um toque suave, e a gema não emite mais luz. O fechamento não mudou.
- **Pausa depois do clique.** São 600 ms até a tampa abrir. Com menos de 200 ms, a sequência parecia encavalada.
- **Pontas das antenas.** Acendem quando o controle liga e, enquanto ele está conectado, piscam uma vez a cada 2 s (`TransmitterMotion.beacon`). Conectado é o mesmo critério da luz da tampa: em uso, vinculado a uma RCU e, em FPV, com sinal. Sem conexão elas ficam apagadas.
- **Luz emissiva.** A piscada usa `RenderType.eyes`, o dos olhos da aranha: brilho total, somado ao que está atrás. O Iris leva esse tipo para `gbuffers_spidereyes`, que os shader packs tratam como emissivo. O tipo tem um buffer próprio (`RegisterRenderBuffersEvent`), desenhado depois do modelo, porque não grava profundidade. Capturado à noite sem shaders, com o Complementary Reimagined r5.9 e com o BSL 10.1.3.
- **Primeira pessoa.** Em uso, a tampa aberta cobre as antenas: quem pilota vê as pontas acenderem ao ligar, mas a piscada só aparece para quem olha de fora. Fica assim, por decisão de 24/12/2026.
- **Modelo.** O botão é uma peça própria (`keypad_button`), em um aro de latão de 1 px. O teste confere que ele nunca fica no mesmo plano da tampa, solto, em uso ou apertado até o fundo.
- **Sons.** Sons do próprio Minecraft: botão no clique, pistão agudo no disparo, corrente quando as antenas travam, ametista quando as pontas acendem, alçapão e clique ao fechar, um estalo quando o botão salta. A piscada é muda.
- **Perto e longe.** Fechada, a maleta fica mais perto do corpo, para a mão alcançar o botão. Ela se afasta enquanto a tampa abre (`Casing.near`).

## Primeira rodada, com gavetas · 23/12/2026

Substituída pela maleta.

![Prévia fechada](img/new_advanced_controller.png)

![Prévia aberta](img/new_advanced_controller_open.png)

Fonte atual: `blockbench/transmitter-t3/advanced_controller.bbmodel`. Na tabela, "Original" é o modelo substituído.

| Medida | Original | Prévia |
| --- | ---: | ---: |
| Contraste médio entre texels vizinhos | 36,7 | 5,6 |
| Cores | - | 21 |
| Cubos | 53 | 59 |
| Pares de faces coplanares, fechado e aberto | 0 | 0 |

- **Teclado, opção C.** Duas gavetas saem 8 px de baixo do corpo (`TransmitterShape.ADVANCED`), nos mesmos tempos e sons de antes. As teclas são de madeira sobre madeira: o contraste delas era 133 e era a maior fonte de ruído. A tecla apertada acende em vermelho.
- **Corpo.** Pintura comum da [terceira rodada](basic_controller.md#terceira-rodada-tampa-limpa--23122026), sem rebaixo e sem telinha. As hastes das antenas são de zinco, em cinza. As luvas das duas antenas usam a paleta de ender, `#349988` e `#258474`, a mesma das antenas T3 e T4. O quartzo rosa saiu a seu pedido.

Visto no jogo: vestido, em uso, em primeira pessoa e no quadro de itens; e, em outro jogador, fechado, abrindo quadro a quadro, aberto, de lado e por baixo, com teclas apertadas. A gaveta não encosta no corpo do jogador. [Comparação](../../runs/visual-review/jogo/transmitter_keypad/comparacao.png), arquivo local.

**Pendente:** tela de configuração com o teclado aberto, luz apagando ao perder o sinal em voo, noite e shaders. O ícone está em [ícones](icones.md). As chaves do centro e as teclas Fn ficam coladas em pares do mesmo tom, como no original.

## Estudo do teclado · 23/12/2026

![Estudo](img/teclado-estudo.png)

Antes as metades dobravam para baixo do corpo e as teclas terminam viradas para o chão. Render offline, gerado por um script de estudo já aposentado. As três opções já usam o corpo repintado: laterais e antenas de latão, quartzo rosa só na luva das duas antenas. Todas mantêm as 40 teclas de 1 px, a 2 px uma da outra.

| | Atual | A · Lâmina | B · Bandeja que dobra | C · Gavetas |
| --- | ---: | ---: | ---: | ---: |
| Cubos do controle | 53 | 43 | 59 | 59 |
| Altura somada sob o corpo | 2 px | 1 px | 2 px | 2 px |
| Teclas à vista, fechado de lado | sim | não | não | não |
| Teclas à vista, fechado por baixo | sim | sim | sim | não |
| Movimento | dobra 180° | dobra 180° | dobra 180° | desliza 8 px |

- **A · Lâmina.** Teclas pintadas em uma folha de 1 px. É a mais leve e fina, mas a tecla perde o relevo.
- **B · Bandeja que dobra.** Teclas em relevo dentro de uma moldura. Mantém o movimento atual.
- **C · Gavetas.** Duas gavetas saem de baixo do corpo, com puxador de latão, e as teclas ficam sempre para cima. É a única lisa por todos os lados. Aberta, fica 2 px mais baixa que hoje.

**Escolhida: C**, que era a recomendação. Cumpre o aceite do ponto 1 inteiro, e o movimento combina com um equipamento mecânico. O custo é código novo: um segundo tipo de movimento para as metades, a posição da luz de cada tecla e a pose das mãos na abertura. Nas opções B e C a bandeja avança 1 px para trás, sob os gatilhos. Pintar as teclas no fundo da gaveta tiraria 10 cubos.

**Limites.** Sem jogo, sem mãos e sem animação.

## Evidências e limites

[Primeira pessoa](../../runs/visual-review/jogo/t3-primeira-pessoa.png) · [Vestido](../../runs/visual-review/jogo/t3-vestido.png) · [Em uso, com o teclado ainda fechado](../../runs/visual-review/jogo/t3-em-uso.png) · [Aberto, offline](img/controles-abertos.png). O teclado aberto no jogo ficou sem captura.

São 53 cubos: 41 do corpo e 12 do teclado. Quarenta e dois têm seção de 1 px e 58 faces ficam encobertas pela peça vizinha na pose fechada.

**Preservar:** 22 controles no corpo, 40 teclas com luz individual, as dobradiças em (0, 0, 8) e (16, 0, 8), duas antenas e a ordem da abertura.

1. **Guardar o teclado de verdade · alta.** Fechado, as teclas ficam viradas para baixo e aparecem como dentes em volta de toda a base. Em terceira pessoa, é o que mais chama atenção no equipamento.
   - [x] Resolvido pelas gavetas. A ideia inicial era: fileiras rebaixadas na placa, com moldura de 1 px que esconde as teclas no perfil. Testar também as teclas só pintadas, o que reduz 10 cubos.
   - **Aceite.** Fechado, a base é lisa por todos os lados. Aberto, cada tecla continua acendendo sozinha.
2. **Tirar o rosa das laterais · alta, depende da [decisão 1](../PLANO-REMODELAGEM-VISUAL.md#3-decisões).** O rosa listrado é o ponto mais saturado do personagem inteiro. O projeto já o marcava como provisório.
   - [x] Laterais de latão e luvas das antenas em ender. A ideia inicial era quartzo rosa nas luvas.
   - **Aceite.** O T3 se reconhece pelas duas antenas e pelo teclado, também em tons de cinza.
3. **Hierarquia na borda de trás · média.** Seis chaves, duas pás e dois gatilhos disputam 14 px.
   - [x] Todas as chaves no mesmo latão e pás em grafite. O latão escuro no centro saiu na rodada contra o ruído.
   - **Aceite.** De frente, leem-se dois gatilhos e uma fila de chaves.
4. **Faces encobertas · média.** Omitir as que nunca aparecem durante a animação. Exige mudar o teste que cobra seis faces por cubo.
5. **Ícone · alta.** A maleta fechada, com alça e gema. Vinculada, as antenas sobem e a gema acende.
