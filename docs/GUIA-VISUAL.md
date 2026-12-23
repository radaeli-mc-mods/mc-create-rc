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
| Andesito | Estrutura de bloco e chassi básico | `#505351 #60635F #686C68 #707570 #828784 #8F9691 #9AA49D #A8B3AB` |
| Madeira escura | Miolo e empunhadura, o tom quente do Create | `#301E0E #3A2411 #442B15 #4F3118 #53381A #5A3E1E` |
| Cobre | Radiofrequência: bobina, dipolo, antena | `#904931 #9A5038 #A75A40 #B26247 #C26B4C #C87456 #D67B5B #E3826C` |
| Latão | Precisão e nível avançado: chaves, ponteiras, aros | `#592424 #724731 #9E6947 #BF8E55 #CEA05A #E4B763 #F7CB6C #FFEB8C` |
| Ferro industrial | Peça pesada e carcaça óptica | `#2B2B2E #353438 #3F3E42 #444444 #494848 #4F4F4F #595858 #676161 #757171` |
| Lente | Só vidro e tela | `#13161D #171B23 #20232A #282C37 #333846 #464C5F`, reflexo `#5059AB #5371C6` |
| Redstone | Só estado | Apagado `#460000 #500101 #580101`, aceso `#970000 #AE0000 #CD0000 #FD0000` |
| Creme | Teclas e mostradores | `#949188 #D4C2A4 #EEE4CE #F9F2DE` |

O quartzo rosa polido só entra como detalhe pequeno do controle T3, sobre latão. Nas antenas, a cor especial é a do ender pearl, `#0B4D42 #105E51 #258474 #349988 #2CCDB1 #8CF4E2`: no cristal da antena de nível 4 e na ponta da antena de prato, sempre sobre latão.

## 3. Pintura

- Luz de cima e da esquerda. Uma superfície contínua recebe **um** reflexo curto, mesmo quando é feita de vários cubos.
- Simplificar a textura não é apagar o brilho. Na primeira rodada das horns o latão ficou chapado e o brilho teve de voltar. O latão precisa chegar aos tons `#F7CB6C` e `#FFEB8C` em um trecho curto.
- Contorno preto de volta inteira não é linguagem do Create. A aresta externa usa o tom escuro **do próprio material**. O tom `#2B2B2E` fica para cavidade, ranhura e contato.
- Sem listra clara e escura alternada, sem ruído aleatório, sem suavização, sem texto.
- De 7 a 20 cores por textura de 16 × 16.

## 4. Geometria

- 1 texel = 1 unidade em todas as faces, inclusive nas antenas e no GPS.
- Coordenadas inteiras. Meia unidade só para centrar peça móvel. Nada mais fino que 1 px em peça vista a distância.
- Rotação só em 22,5° ou 45°, em peça mecânica.
- Omitir a face que encosta em outro cubo. Face escondida que aparece durante a animação fica.
- Nenhuma face coplanar sobreposta, em nenhuma pose.
- Peça que o renderizador escurece ou clareia, como um LED, precisa de `tintindex` nas faces. Sem ele o jogo ignora a cor.
- Orçamento de referência: bloco até 15 cubos, antena até 12, controle T1 até 18, T2 até 30, T3 até 42 com o keypad. Passar do número exige justificativa no relatório.

## 5. Ícones

- 16 × 16. A silhueta distingue a peça sem depender da cor.
- Contorno no tom escuro do material dominante.
- O estado muda pelo menos 8 pixels, ou muda a silhueta.
- O ícone e o modelo mostram as mesmas peças, nas mesmas posições.

## 6. Seleção e colisão

- A seleção segue a malha em repouso, inclusive as melhorias instaladas. A colisão é simples e separada.
- Vazio visível não é selecionável.

## 7. Contratos com o código

Mudou a geometria, muda junto:

| Peça | Contrato |
| --- | --- |
| RCU | `RcuOutline` (contorno e colisão, comparados com os modelos no `AssetsTest`), `RcuAntennaRenderer.SOCKET` (8, 14, 8) e `DIAL` (12,5, 13,5, 12,5), `DipoleMotion` |
| GPS (prévia) | Anel de 4 a 12 px em X e Z, de 12 a 13 px de altura; marcas giram em torno do centro do bloco, `CompassMotion` |
| Antena de prato (prévia) | Prato modelado de frente para o norte e sem inclinação; `RcuAntennaRenderer.DISH_PIVOT`, `AntennaMotion` |
| Antena de éter | Atual: `RcuAntennaRenderer.RING_HEIGHTS`. Prévia: `CRYSTAL_MIDDLE`, `AntennaMotion`, 1 px livre entre cristal e aro |
| Câmera | Nada em Z < 0 (`CameraPose.LENS_OFFSET`), placa traseira plana em Z = 16 (caixa de valor do FOV), `CameraOutline` (comparado com os modelos no `AssetsTest`) |
| Controles | `TransmitterShape` (pivôs, dobradiças, orelhas, mãos), `TransmitterRig`, `TransmitterSchematic`, nomes `btn_`, `stick_`, `trig_`, `ant_`, `keypad_` |
| Óculos | `GogglesRig`, `GogglesArms`, partes `optic` e `strap`. Prévia: `GogglesRig.Fit.SLIDING` e a parte `lens`, desenhada com brilho total sobre os olhos |
| Todos | `AssetsTest`, que hoje exige seis faces por cubo |

## 8. Fonte e licença

- A fonte é o `.bbmodel`. O gerador só cria a primeira versão e nunca roda sobre uma fonte refinada à mão.
- Assets do Create são All Rights Reserved. Não copiar textura, pixel ou modelo para o repositório. Pranchas com blocos do Create ficam em `runs/visual-review/`, fora do Git.

## 9. Checklist de entrega

- [ ] Prévia `new_<id>` ao lado do original, no jogo, com a mesma luz e distância.
- [ ] Legível a quatro blocos, no inventário e na mão.
- [ ] Um reflexo por superfície e nenhum contorno preto contínuo.
- [ ] Densidade 1:1, sem faces coplanares e dentro do orçamento.
- [ ] Estados distinguíveis a quatro blocos.
- [ ] Seleção igual à malha em todas as orientações.
- [ ] Contratos e testes atualizados. Build verde.
- [ ] Relatório e matriz atualizados, dizendo o que foi e o que não foi verificado.
