# Guia visual do Create: RC

**Em vigor desde 23/12/2026**, com a aprovação do [plano de remodelagem](PLANO-REMODELAGEM-VISUAL.md). É a régua dos relatórios em [polimento](polimento/matriz.md).

Este guia reúne o que já foi decidido em outros mods e adapta ao RC:

| Fonte | O que veio de lá |
| --- | --- |
| Horns & Whistles, skill `create-horn-visuals` e relatórios de polimento | Fluxo `new_<id>`, relatório por peça, reflexo contínuo do metal, seleção igual à malha |
| More Gyroscopes, `docs/visual-design-guide.md` | Cor com função, 1 texel por unidade, contratos com o código, licença dos assets do Create |
| Fly by Instruments, `docs/visual-design-guide.md` | Rampas de cor, famílias de material, orçamento de cubos, regras de ícone |

## 1. Princípios

1. A peça deve parecer feita pela equipe do Create: materiais do Create, função à vista, volumes robustos.
2. A função se lê a quatro blocos. Detalhe que só aparece de perto vai para a textura ou sai.
3. Antes de somar uma peça, procurar o que remover, fundir ou pintar.
4. Toda cor tem função. Nenhuma é decoração.
5. Estado importante (pilotando, transmitindo, vinculado) se lê a quatro blocos, sem HUD.

## 2. Materiais

| Material | Função no RC | Rampa, do escuro ao claro |
| --- | --- | --- |
| Andesito | Estrutura de bloco e chassi básico. Lembra o bloco de Andesite Alloy | `#353B39 #404543 #494C4A #505351 #585B58 #60635F #686C68 #707570 #828784 #8F9691 #9AA49D #A8B3AB #B4C1B8` |
| Madeira | Miolo, empunhadura e a maleta do T3. É a do Andesite Casing | `#3D2914 #553A1F #5A4424 #614B2E #70522E #7A5A34 #82613A #886539` |
| Couro | Só a alça dos óculos e a do controle | `#301E0E #3A2411 #442B15 #4F3118 #5A3E1E #70522E` |
| Cobre | Radiofrequência: bobina, dipolo, antena | `#793B2B #904931 #9A5038 #A75A40 #B26247 #C26B4C #C87456 #D67B5B #E3826C` |
| Latão | Precisão e nível avançado: chaves, ponteiras, aros | `#592424 #724731 #9E6947 #AF794F #BF8E55 #C79758 #CEA05A #D7AA5E #E4B763 #EEC168 #F7CB6C #FBDC7D #FFEB8C #FFF9C7` |
| Ferro industrial | Peça pesada e carcaça óptica | `#2B2B2E #353438 #3F3E42 #444444 #494848 #4F4F4F #595858 #676161 #757171` |
| Lente | Só vidro e tela | `#13161D #171B23 #20232A #282C37 #333846 #464C5F`, reflexo `#5059AB #5371C6` |
| Redstone | Só estado | Apagado `#460000 #500101 #580101`, aceso `#970000 #AE0000 #CD0000 #FD0000` |
| Creme | Teclas e mostradores | `#949188 #D4C2A4 #EEE4CE #F9F2DE` |

A cor especial do mod é a do ender pearl, sempre em peça pequena. O quartzo rosa não entra mais em peça nenhuma. Tons: `#0B4D42 #105E51 #258474 #349988 #2CCDB1 #8CF4E2`: na gema da tampa e nas pontas das antenas do controle T3, no cristal da Antena Ender e na ponta da antena de prato.

## 3. Pintura

Os quatro materiais comuns estão escritos uma vez só, em `blockbench/tools/materials.py`. `piece_paint.py` (blocos, antenas, GPS, óculos, etiquetadora e T3) e `controller_paint.py` (T1 e T2) aplicam a mesma receita. Os tons e o jeito de sombrear seguem o Create. Os padrões são nossos, escritos à mão no módulo, nunca copiados dos arquivos dele nem sorteados.

| Material | Receita | Referência no Create |
| --- | --- | --- |
| Andesito | Contorno de 1 px mais escuro, bisel claro por dentro, veios verticais que escorregam um pouco para o lado | Bloco de Andesite Alloy |
| Madeira | Tábuas de 1 a 3 px com junta escura, a primeira linha na sombra da moldura | Andesite Casing |
| Latão | Centro em `#CEA05A` e `#D7AA5E`, puxado para o bronze; sombra em `#9E6947` e `#724731`; um brilho curto em `#FFEB8C`, com no máximo um texel de `#FFF9C7` | Bloco de latão no corpo, lingote no brilho |
| Cobre | Cilindro: ponta escura, centro claro. Faixas separadas por sulco de 1 px em `#904931`. Chapa com bisel e um veio inclinado | Fluid Pipe e Fluid Tank, e também Hose Pulley, Item Drain e Spout |

- **Contorno escuro do andesito:** só no RCU inteiro e na base da câmera, um tom mais suave que o do Create. O resto da câmera e os itens ficam só com o bisel. Em peça pequena, com muitas arestas juntas, o contorno vira grade.
- O latão não fica mais claro que `#F7CB6C` fora do brilho. Amarelo claro em área grande foi o que deixou as peças lavadas na rodada de 23/12/2026.

- Luz de cima e da esquerda. Uma superfície contínua recebe **um** reflexo curto, mesmo quando é feita de vários cubos.
- Simplificar a textura não é apagar o brilho. Na primeira rodada das horns o latão ficou chapado e o brilho teve de voltar. O latão precisa chegar aos tons `#F7CB6C` e `#FFEB8C` em um trecho curto.
- Contorno preto de volta inteira não é linguagem do Create. A aresta externa usa o tom escuro **do próprio material**. O tom `#2B2B2E` fica para cavidade, ranhura e contato.
- Sem listra clara e escura alternada, sem ruído aleatório, sem suavização, sem texto.
- De 7 a 20 cores por textura de 16 × 16.

## 4. Geometria

- 1 texel = 1 unidade em todas as faces, inclusive nas antenas e no GPS.
- Tecla e stick ficam direto na superfície, sem rebaixo escuro pintado em volta.
- Superfície grande (tampa, laterais, fundo) não fica chapada: recebe o padrão do material, um tom mais claro na aresta de cima e à esquerda e um mais escuro embaixo e onde outra peça encosta. É sombra de contato, não textura aleatória. As faixas largas e lisas de 23/12/2026 ficaram planas demais ao lado do Create; os veios entraram em 31/12/2026.
- Botões do mesmo material lado a lado se separam por uma fresta fina e escura e por um canto claro em cada um, senão viram um bloco só.
- Botão ou tecla de 1 a 3 px por lado leva um tom só por face. Degradê nesse tamanho vira ponto solto, e o jogo já sombreia cada face. Aprendido nos controles, em 23/12/2026. Haste, aro e barra de metal são exceção: ali o degradê segue o comprimento da peça, como num cano.
- Coordenadas inteiras. Meia unidade só para centrar peça móvel. Nada mais fino que 1 px em peça vista a distância.
- Rotação só em 22,5° ou 45°, em peça mecânica.
- Omitir a face que encosta em outro cubo. Face escondida que aparece durante a animação fica.
- Nenhuma face coplanar sobreposta, em nenhuma pose.
- Peça que o renderizador escurece ou clareia, como um LED, precisa de `tintindex` nas faces. Sem ele o jogo ignora a cor.
- Orçamento de referência: bloco até 15 cubos, antena até 12, controle T1 até 18, T2 até 30. O T3 é uma maleta: até 56 no corpo e na tampa, mais as 40 teclas, que só são desenhadas com a tampa aberta. Passar do número exige justificativa no relatório.

## 5. Ícones

- 16 × 16. A silhueta distingue a peça sem depender da cor.
- Contorno no tom escuro do material dominante.
- O estado muda pelo menos 8 pixels, ou muda a silhueta.
- O ícone e o modelo mostram as mesmas peças, nas mesmas posições.
- Controle vinculado aparece com a antena estendida, e não só com a luz acesa.

## 6. Seleção e colisão

- A seleção segue a malha em repouso, inclusive as melhorias instaladas. A colisão é simples e separada.
- Vazio visível não é selecionável.

## 7. Contratos com o código

Mudou a geometria, muda junto:

| Peça | Contrato |
| --- | --- |
| RCU | Modelado em pé; `RcuMount` o vira para parede e teto, igual ao blockstate (conferido no `AssetsTest`), e tudo que o `RcuAntennaRenderer` desenha passa por ele. `RcuOutline` (contorno e colisão, comparados com os modelos no `AssetsTest`), `RcuAntennaRenderer.SOCKET` (8, 14, 8), `DipoleMotion` |
| GPS | Anel de 4 a 12 px em X e Z, de 12 a 13 px de altura; marcas giram em torno do centro do bloco, `CompassMotion` |
| Antena de prato | Prato modelado de frente para o norte e sem inclinação; `RcuAntennaRenderer.DISH_PIVOT`, `AntennaMotion` |
| Antena de éter | `RcuAntennaRenderer.CRYSTAL_MIDDLE`, `AntennaMotion`, 1 px livre entre cristal e aro |
| Câmera | Nada em Z < 0 (`CameraPose.LENS_OFFSET`), placa traseira plana em Z = 16 (caixa de valor do FOV), grupos `body` (base e garfo) e `head` (o que gira em torno do centro do bloco, onde estão os pinos), `CameraOutline` (comparado com os dois modelos no `AssetsTest`) |
| Controles | `TransmitterShape` (pivôs, dobradiças, orelhas, mãos), `TransmitterRig`, `TransmitterSchematic`, nomes `btn_`, `stick_`, `trig_`, `ant_`, `keypad_` |
| Óculos | `GogglesRig`, `GogglesArms`, partes `optic` e `strap`, e a parte `lens`, desenhada com brilho total sobre os olhos |
| Todos | `AssetsTest`: densidade, planos compartilhados, orçamento de cubos e referências sem arquivo |

## 8. Fonte e licença

- A fonte é o `.bbmodel`. Nos ícones, `blockbench/tools/icons.py`; na pintura, `piece_paint.py` e `controller_paint.py`, que repintam o `.bbmodel` e descartam retoques feitos à mão.
- Assets do Create são All Rights Reserved. Não copiar textura, pixel ou modelo para o repositório. Pranchas com blocos do Create ficam em `runs/visual-review/`, fora do Git.

## 9. Checklist de entrega

- [ ] Vista no jogo, com `compare_in_game.py`, e aprovada antes de substituir a peça atual.
- [ ] Legível a quatro blocos, no inventário e na mão.
- [ ] Um reflexo por superfície e nenhum contorno preto contínuo.
- [ ] Densidade 1:1, sem faces coplanares e dentro do orçamento.
- [ ] Estados distinguíveis a quatro blocos.
- [ ] Seleção igual à malha em todas as orientações.
- [ ] Contratos e testes atualizados. Build verde.
- [ ] Relatório e matriz atualizados, dizendo o que foi e o que não foi verificado.

## 10. Telas

Estrutura do Fly by Instruments com as cores ardósia e cobre do RC. As travas são `UiConventionsTest`, `RcuScreenLayoutTest`, `AssetsTest` e a peça `screens` da revisão visual.

1. Tudo é componente da R-UI. Cores só de `client/ui/RcTheme`; título e linhas de `TitlePlate` e `RcPanel`. Desenho próprio só no esquema do controle e no HUD.
2. Moldura de 1 px nos quatro lados, cantos retos, sem faixa lateral. Soquete e título à esquerda, estado à direita.
3. Linha com rótulo apagado à esquerda e valor à direita. Seções separadas por uma linha fina.
4. Cor só com função: cobre é o que se escolhe, verde é ativo, âmbar pede atenção.
5. Item se mexe na primeira tela, num slot de verdade, com o inventário embaixo. Outra tela só para criar ou copiar algo.
6. Tudo aplica na hora. O que desconecta alguém pede um segundo clique.
7. Nenhuma ação só no clique direito, nem em alvo menor que 12 px.
8. Toda tela cabe em 320x240, nos dois idiomas. Texto cortado tem tooltip com o texto inteiro.
9. Texto em uma frase, sem caixa alta e sem termo interno (sessão, sublevel, id). Um erro diz o que fazer. Cada conceito tem um só nome: sinal é o par de frequências, comando é o botão ou a direção.
