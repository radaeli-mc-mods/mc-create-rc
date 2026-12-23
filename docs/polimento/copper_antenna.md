# Copper Antenna (T1) · diagnóstico visual

**Veredito: ajuste.** É a antena mais simples e a mais correta. Falta entrar na grade e ganhar um traço próprio.

![Prancha](img/copper_antenna.png)

**Estudo:** [família B escolhida, prévia no jogo](antenas_estudo.md#primeira-rodada-da-prévia--23122026), aguarda avaliação.

## Evidências e limites

[Antenas no jogo](../../runs/visual-review/jogo/antenas.png) · [Contexto offline](../../runs/visual-review/contexto-antenas.png) · [Ícones](img/icones.png). Seis cubos, dois com lado menor que 1 px, 13% da área fora de 1:1.

**Preservar:** mastro único de cobre, ponteira de latão e a animação de instalação.

1. **Entrar na grade · alta.** A ponteira tem 1,5 px e o pino e o LED têm 0,5 px. A quatro blocos, os dois somem.
   - [ ] Ponteira de 2 × 1 × 2 px. Pintar o pino no colar. LED de 1 × 1 px.
   - **Aceite.** Densidade 1:1, nada abaixo de 1 px.
2. **Um reflexo no mastro · média.** O gerador escurece um texel a cada quatro, e o mastro parece segmentado sem ter emendas.
   - [ ] Reflexo vertical contínuo no lado iluminado e sombra só no pé.
   - **Aceite.** O mastro lê como uma vara única.
3. **LED visível dos dois lados · média.** Hoje ele fica só na face sul do colar. De frente, o estado some.
   - [ ] LED em duas faces opostas, ou no topo do colar. Vale para as quatro antenas.
   - **Aceite.** O estado aparece de pelo menos três lados.
4. **Ícone · baixa.** Uma linha de 1 px com 36 pixels no total é o ícone mais fraco dos quatro.
   - [ ] Mastro de 2 px e base mais larga.
