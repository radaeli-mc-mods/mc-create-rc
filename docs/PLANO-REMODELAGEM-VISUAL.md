# Plano de remodelagem visual

**Aprovado e aplicado em 23/12/2026: todas as peças foram promovidas e as prévias saíram do mod.** Falta o teste do usuário em jogo. Leva blocos, itens e equipamentos do Create: RC ao padrão visual definido no Horns & Whistles. Régua no [guia visual](GUIA-VISUAL.md), diagnóstico por peça na [matriz](polimento/matriz.md).

## 1. O que o diagnóstico mostrou

A base é boa: silhuetas próprias, atlas em 1 texel por unidade nos blocos e contratos claros com o código. Os problemas se repetem e por isso compensa resolver a linguagem antes das peças.

| Padrão | Onde | Correção comum |
| --- | --- | --- |
| Contorno preto em toda quina | RCU, câmera, controles, ícones | Aresta no tom escuro do próprio material |
| Falta de tom quente | Nenhuma peça usa madeira ou couro | Madeira no miolo, couro nas tiras |
| Antena em forma de vela | Dipolos do RCU, câmera, óculos | Um desenho único de dipolo para o mod |
| Peças abaixo de 1 px | Quatro antenas e GPS | Coordenadas inteiras, detalhe na textura |
| Estado quase invisível | Câmera, óculos, ícones | Luz maior, onde o observador está |
| Listras e pixels soltos | Laterais e tampas dos controles, mastros | Uma superfície, um reflexo |
| Cor fora do Create | T3 rosa, antena de éter | Cor especial só como detalhe |

## 2. Fluxo de cada peça

Igual ao das horns:

1. **Estudo.** Três opções em prancha, com medidas, prós e contras. Você escolhe.
2. **Prévia.** O original não muda. A peça nova fica ao lado dele no mesmo mundo.
3. **Comparação.** Capturas no jogo com a mesma luz, a quatro blocos, no inventário e em uso.
4. **Relatório.** Cada ponto marcado com resultado e evidência, ou como pendente.
5. **Ajuste** a partir do seu retorno.
6. **Promoção** somente quando você pedir, peça por peça.

Peças de retextura pulam o estudo e começam na prévia.

**Formato da prévia.** Blocos: `create_rc:new_<id>`, só por `/give`. Controles, óculos e ícones: o próprio item com `custom_model_data=1`. Tudo isso saiu do mod na promoção de 23/12/2026; numa próxima remodelagem, a prévia volta só durante a avaliação.

## 3. Decisões

Aprovadas em 23/12/2026 conforme a coluna de recomendação, que já está refletida nos relatórios.

| # | Decisão | Recomendação | Alternativas |
| --- | --- | --- | --- |
| 1 | Cor do nível 3 | Latão com quartzo rosa polido em peça pequena, como a válvula eletrônica do Create | Manter o rosa em área menor, ou retirar por completo |
| 2 | Antena de éter | Estrutura de latão e éter só no cristal | Manter toda em éter, com menos peças |
| 3 | Madeira e couro | Usar no RCU, na câmera, nos controles e nas tiras | Ficar só com andesito e cobre, sem o preto |

**Revisão, 23/12/2026:** nas antenas, a cor especial passou a ser a do ender pearl: no cristal da T4 e na ponta da T3. Depois, também no controle T3, nas luvas das duas antenas. O quartzo rosa saiu de todas as prévias.

A decisão 1 altera a marca de nível registrada em [DESIGN-CONTROLE](DESIGN-CONTROLE.md). A 3 muda a proposta B, “Andesite-Slate & Copper Telemetry”, aprovada antes para os blocos.

## 4. Fases

### Fase 0 · Base

- [x] Fechar as três decisões e aprovar o guia.
- [x] Levar a cena de captura para o source set `poc`, com câmera fixa e comando único: `python blockbench/tools/compare_in_game.py <peça>`.
- [x] Validar o formato de prévia para equipamento, no T1.
- [x] Validar o formato de prévia para bloco, no RCU.
- [x] Ampliar `AssetsTest` para as prévias de controle: densidade, faces coplanares, orçamento de cubos e partes iguais às do original.
- [x] Aplicar as mesmas regras às antenas e ao GPS e permitir omitir faces encobertas, junto com cada peça.
- [x] Definir a fonte única por peça: o `.bbmodel`, ou `blockbench/tools/icons.py` nos ícones. Os geradores antigos, que reescreviam as peças, saíram na promoção.
- [x] Criar a skill `create-rc-visuals` em `.agents/skills/`, a partir da das horns.

**Saída:** um comando gera a comparação entre original e prévia.

### Fase 1 · Pilotos: RCU e T1

- [x] Prévia do T1 no jogo, primeira rodada.
- [x] Estudo do RCU em três opções. Escolhida a B, gabinete de madeira.
- [x] Prévia do RCU no jogo, primeira rodada.

O RCU define a linguagem dos blocos e o T1 a dos equipamentos. O desenho único de dipolo nasce no RCU.

**Saída:** as duas prévias aprovadas no jogo, ao lado do Redstone Link e do Linked Controller. As outras fases dependem disso.

### Fase 2 · Melhorias do RCU

Antenas de cobre, latão, prato e éter, item incompleto, GPS e seleção que acompanha as melhorias. As quatro antenas são avaliadas juntas, para o nível se ler pela silhueta.

- [x] Posição do GPS: anel de rumo em volta do encaixe da antena ([estudo](polimento/gps_module.md)).
- [x] [Estudo das quatro antenas](polimento/antenas_estudo.md) sobre o RCU novo. Escolhida a B, com paleta de ender na T3 e na T4.
- [x] Prévia das antenas no jogo, com a mira da T3 e o giro da T4.
- [x] Prévia do GPS no jogo, com o anel de rumo.
- [x] Seleção do RCU que acompanha a antena e o GPS. Os dipolos saem dela com antena, também no original.
- [x] Item incompleto da antena de latão, junto com os [ícones](polimento/icones.md) da fase 5.

**Saída:** as quatro distinguíveis a quatro blocos em tons de cinza. Animações de instalação, LED e agulha conferidas.

### Fase 3 · FPV: câmera e óculos

- [x] [Estudo da câmera](polimento/fpv_camera.md) em três opções. Escolhida a C, garfo de drone.
- [x] [Estudo dos óculos](polimento/fpv_goggles.md) em três opções, com a pose de repouso. Escolhida a C, visor que desliza.
- [x] Prévia da câmera no jogo, nas seis direções e nos dois estados. Aprovada.
- [x] Prévia dos óculos no jogo, em repouso, abaixados e na descida. Aprovada.
- [x] Óculos por cima dos capacetes do Minecraft, no slot do Curios.
- [ ] Óculos em uma sessão real, em primeira pessoa.

**Saída:** estado de transmissão legível de frente e de costas. Óculos conferidos na testa, abaixados e em primeira pessoa.

### Fase 4 · T2 e T3

Aplicam a base do T1. O T3 ainda passa pelo estudo do teclado.

- [x] Prévia do T2 no jogo.
- [x] [Estudo do teclado do T3](polimento/advanced_controller.md) em três opções. Escolhida a C, gavetas.
- [x] Pintura comum com menos ruído nos três níveis.
- [x] Prévia do T3 no jogo, com as gavetas.
- [x] Ajustes que você pediu antes de seguir: tampa sem rebaixo e sem telinha nos três, 2 px de luz para a conexão, hastes do T3 em zinco.

**Saída:** sticks, antenas, teclado e luz de cada tecla conferidos em primeira e terceira pessoa.

### Fase 5 · Ícones

Todos de uma vez, a partir dos modelos finais: controles nos dois estados, óculos, antenas, item incompleto e slot do Curios. O ícone do GPS fica.

- [x] [Ícones novos](polimento/icones.md) no jogo.
- [x] Ícone do slot do Curios.

**Saída:** folha única em 16 px sobre slot claro e escuro, em cores e em tons de cinza.

### Fase 6 · Promoção

- [x] Trocar os originais de todas as peças, mantendo IDs, vínculos e receitas.
- [x] Remover as prévias, o código que escolhia entre elas e os geradores antigos. Blocos e itens `new_*` de mundos de teste carregam como os definitivos.
- [x] Ajustar o esquema plano do HUD e da configuração: mastro do T1 e gavetas do T3.
- [x] Rodar build, testes unitários e GameTests.
- [x] Conferir todas as peças no jogo com as capturas.
- [x] [T3 refeito como maleta](polimento/advanced_controller.md), opção B da nova rodada de propostas, com os 8 ajustes pedidos.
- [x] [Botão de ligar no T3](polimento/advanced_controller.md#botão-de-ligar--23122026) e animações de abrir e fechar refeitas, de 3 s para 1,65 s e 1,25 s.
- [x] Toque suave no botão, gema sem luz e pontas das antenas piscando a cada 2 s com luz emissiva, conferida à noite com Complementary e BSL.
- [x] [Luz e sombra no corpo do T1 e do T2](polimento/basic_controller.md#quarta-rodada-luz-e-sombra--24122026), e mastro do T1 abrindo para trás.
- [x] Menu de upgrades sem texto sobreposto. Botões apertados só se movem no controle; o destaque fica no HUD do FPV.
- [x] Antena etérea renomeada para Ender Antenna, com apelido para o id antigo.
- [ ] Teste do usuário em jogo: luz apagando ao perder o sinal, sessão de FPV em primeira pessoa, noite, shaders e linha de montagem.
- [ ] Imagens públicas e notas de versão.

## 5. Riscos

| Risco | Cuidado |
| --- | --- |
| Pivô ou dobradiça fora de sincronia com a animação | Manter os contratos da seção 7 do guia. Qualquer mudança de pivô é um item próprio, com teste |
| Perder o brilho ao simplificar | Comparar com o original na mesma luz antes de aprovar, como na segunda rodada das horns |
| Tudo virar caixa de madeira | Cobre continua sendo a assinatura de rádio, e cada bloco mantém a silhueta |
| Gerador sobrescrever trabalho manual | Resolver a fonte única na fase 0 |
| Fases 1 a 12 ainda aguardam validação no jogo | Só o visual muda aqui. Bug de comportamento encontrado vai para a validação da fase correspondente |

## 6. Fora do escopo

Telas e HUD, sons, receitas, ícone do mod e comportamento. O contorno de seleção entra. Na colisão, só mudou a do RCU: os dipolos recolhidos deixaram de contar.
