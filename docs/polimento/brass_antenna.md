# Brass Antenna (T2) · diagnóstico visual

**Veredito: remodelagem parcial.** A trave no meio do mastro faz a antena parecer uma espada fincada na pedra.

![Prancha](img/brass_antenna.png)

**Estudo:** [família B escolhida, prévia no jogo](antenas_estudo.md#primeira-rodada-da-prévia--23122026), aguarda avaliação.

## Evidências e limites

[Antenas no jogo](../../runs/visual-review/jogo/antenas.png) · [Contexto offline](../../runs/visual-review/contexto-antenas.png). Dez cubos, cinco com lado menor que 1 px, 16% da área fora de 1:1.

**Preservar:** luva de latão na base e a ideia de antena telescópica, que casa com o controle T2.

1. **Desfazer a espada · alta.** Uma trave única de 6 × 0,5 px a dois terços do mastro forma guarda e lâmina.
   - [ ] Testar uma Yagi: três traves de 1 px, de 8, 6 e 4 px, com espaço igual. Comparar com a versão sem trave e luva mais alta.
   - **Aceite.** Ninguém lê espada a quatro blocos. A diferença para o T1 é a silhueta, e não a cor.
2. **Entrar na grade · alta.** A última seção do mastro e a trave têm 0,5 px.
   - [ ] Mastro de 1 px do começo ao fim. Pinos pintados no colar.
3. **Latão com brilho · média.** Só 9% dos texels são claros. A luva é uma faixa em degradê, sem reflexo.
   - [ ] Um reflexo curto na luva, até `#FFEB8C`. Mastro em andesito de um tom, sem alternar com grafite.
4. **Item incompleto · média.** `incomplete_brass_antenna` usa a mesma textura da antena pronta. Na montagem sequencial, o jogador não distingue as duas.
   - [ ] Ícone próprio, só com a luva e o mastro sem traves.
   - **Aceite.** Os dois itens se distinguem no inventário sem ler o nome.
