# RC Transmitter T3 · diagnóstico visual

**Veredito: remodelagem parcial e retextura completa.** Segue os pontos 1 a 5 do [T1](basic_controller.md#comum-aos-três-níveis). É a peça com mais excesso de modelagem do mod, a mesma crítica que as horns receberam no lançamento.

![Prancha](img/advanced_controller.png)

## Evidências e limites

[Primeira pessoa](../../runs/visual-review/jogo/t3-primeira-pessoa.png) · [Vestido](../../runs/visual-review/jogo/t3-vestido.png) · [Em uso, com o teclado ainda fechado](../../runs/visual-review/jogo/t3-em-uso.png) · [Aberto, offline](img/controles-abertos.png). O teclado aberto no jogo ficou sem captura.

São 53 cubos: 41 do corpo e 12 do teclado. Quarenta e dois têm seção de 1 px e 58 faces ficam encobertas pela peça vizinha na pose fechada.

**Preservar:** 22 controles no corpo, 40 teclas com luz individual, as dobradiças em (0, 0, 8) e (16, 0, 8), duas antenas e a ordem da abertura.

1. **Guardar o teclado de verdade · alta.** Fechado, as teclas ficam viradas para baixo e aparecem como dentes em volta de toda a base. Em terceira pessoa, é o que mais chama atenção no equipamento.
   - [ ] Fileiras rebaixadas na placa, com moldura de 1 px que esconde as teclas no perfil. Testar também as teclas só pintadas, o que reduz 10 cubos.
   - **Aceite.** Fechado, a base é lisa por todos os lados. Aberto, cada tecla continua acendendo sozinha.
2. **Tirar o rosa das laterais · alta, depende da [decisão 1](../PLANO-REMODELAGEM-VISUAL.md#3-decisões).** O rosa listrado é o ponto mais saturado do personagem inteiro. O projeto já o marcava como provisório.
   - [ ] Laterais de latão. Quartzo rosa polido em um par de válvulas junto às antenas.
   - **Aceite.** O T3 se reconhece pelas duas antenas e pelo teclado, também em tons de cinza.
3. **Hierarquia na borda de trás · média.** Seis chaves, duas pás e dois gatilhos disputam 14 px.
   - [ ] Chaves do centro em latão escuro. Pás em grafite, rentes ao corpo.
   - **Aceite.** De frente, leem-se dois gatilhos e uma fila de chaves.
4. **Faces encobertas · média.** Omitir as que nunca aparecem durante a animação. Exige mudar o teste que cobra seis faces por cubo.
5. **Ícone · alta.** Mostrar as duas metades do teclado abertas. É o traço que o T2 não tem.
