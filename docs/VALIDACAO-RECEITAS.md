# Receitas e progressão

**Estado:** proposta escrita em `data/create_rc/recipe`, à espera da revisão do balanceamento (D09) e de validação em jogo.

| Etapa | Item | Tipo | Ingredientes | Situação |
| --- | --- | --- | --- | --- |
| Sem latão | RCU | Mesa | 2 Transmitter, 2 chapas de cobre, Redstone Link, Andesite Casing | Nova |
| Sem latão | Câmera FPV | Mesa | Transmitter, Andesite Casing, Electron Tube, vidro | Nova |
| Sem latão | Óculos FPV | Mesa | Transmitter, 2 chapas de cobre, Engineer's Goggles, 2 Electron Tube | Nova |
| Sem latão | T1 | Mesa | Chapa de cobre, 4 botões, Redstone Link, Analog Lever | Ajustada: a alavanca entra no lugar da Andesite Alloy |
| Sem latão | Copper Antenna | Mesa | 3 chapas de cobre, Redstone Link, chapa de ferro | Igual |
| Latão | Brass Antenna | Sequenced Assembly, 2 voltas | Copper Antenna, 2 chapas de latão, 2 Electron Tube | Igual |
| Latão | Label Gun | Mesa | Papel, 2 chapas de latão, Electron Tube, Andesite Alloy | Igual |
| Precision Mechanism | GPS | Mesa | Electron Tube, 2 chapas de latão, bússola, Precision Mechanism | Igual |
| Precision Mechanism | T2 | Mesa, herda a configuração | T1, 2 Analog Lever, 2 botões, Precision Mechanism, 2 Electron Tube | Igual |
| Precision Mechanism | T3 | Mesa, herda a configuração | T2, Linked Typewriter, 2 chapas de latão, 2 Electron Tube, 2 Transmitter, Precision Mechanism | Ajustada |
| Precision Mechanism | Dish Antenna | Mechanical Crafting | Brass Antenna, 4 chapas de latão, 2 Precision Mechanism | Igual |
| End e Wither | Ender Antenna | Mechanical Crafting | Dish Antenna, Nether Star, 2 olhos de ender, 2 Gyroscopic Mechanism, balde de Levitite Blend | Corrigida |

## Regras

- O kit para pilotar e ver em FPV não pede latão. A escalada fica nas antenas e nos controles.
- Cada analógico do controle é uma Analog Lever: uma no T1, mais duas no T2.
- O teclado do T3 é uma Linked Typewriter. Só a configuração do T2 passa para o T3: a da Typewriter se perde, a menos que o jogador a importe antes no T2.
- **Levitite não serve de ingrediente.** No Aeronautics 1.3.2, `levitite` e `pearlescent_levitite` não têm receita nem loot table, então não existem como item no survival. A Ender Antenna pedia a perolada e não podia ser feita. O balde da mistura pode, e o Mechanical Crafter devolve o balde vazio.

## Verificado

- Os ids foram conferidos nos jars fixados do Create, do Aeronautics e do Simulated.
- `RecipesTest`: todo item da aba criativa tem receita, e nenhuma pede um bloco de levitite.

- `runGameTest`: as 12 receitas carregam. `RecipeTests` monta as 11 de grade e recebe o item certo; a Dish e a Ender passam pela lógica do Mechanical Crafter.

## Falta

- Ver as 12 receitas no JEI.
- Fazer a Brass Antenna, a Dish e a Ender em máquinas, e conferir o balde vazio da Ender.
- Subir um T2 configurado para T3.
