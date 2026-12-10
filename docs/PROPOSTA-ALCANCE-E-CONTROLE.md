# Proposta — alcance por antenas e controle remoto próprio

**Estado:** rascunho para discussão. Nada aqui foi implementado nem aprovado no PRD.
**Data:** 2026-12-10
**Posição no plano:** fases 10, 11 e 12 do [plano de implementação](PLANO-IMPLEMENTACAO.md), logo depois da fase 9 (ciclo de vida e failsafe). Profiling e release passaram a ser as fases 13 e 14.

Este documento junta as duas ideias novas, as decisões já tomadas, o que o código atual e os mods de referência permitem, uma leitura da comunidade e um plano de fases. As decisões marcadas como **recomendação** valem até você dizer o contrário.

## 1. Decisões

| # | Tema | Decisão | Origem |
|---|---|---|---|
| A1 | Onde o alcance mora | Só no RCU, pelas antenas. O controle evolui em canais, não em alcance | Recomendação |
| A2 | RCU sem antena | Alcance nativo do Create (256 blocos, ou o `linkRange` do servidor); sem extensão | Recomendação |
| A3 | Regra do FPV | O link estendido continua exigindo FPV aberto. Pilotar a olho fica no alcance nativo | Recomendação |
| A4 | Slots | Slots dedicados por tipo de upgrade, um item por tipo. Por enquanto só existe o de antena, mas o RCU já nasce com a estrutura para outros tipos. O craft de um tier consome o tier anterior | Você |
| A5 | Visual | A antena aparece no modelo do RCU, diferente por tier | Recomendação |
| A6 | Fim do alcance | Degradação perto do limite, avisos no HUD e failsafe ao sair | Você |
| A7 | Antena infinita | Atravessa dimensões (já é a regra do `LinkRange.UNLIMITED`) | Recomendação |
| A8 | Receitas | Processamento do Create nos tiers médios e altos, nether star no infinito, receitas em datapack e alcances na config do servidor | Recomendação, reforçada pelo público de modpack |
| A9 | Repetidores e relés | Fora do escopo; anotado para o futuro | Você |
| A10 | Alcance dos tiers | 512, 2048, 4096 e infinito (padrões da config do servidor) | Você |
| A11 | Tela dos upgrades | Menu de container vanilla separado da tela de permissões | Você |
| A12 | Numeração | Fases 10, 11 e 12; profiling e release viram 13 e 14 | Você |
| C1 | Tiers do controle | 3 tiers: 8 botões no básico, 16 no intermediário, 22 no corpo do avançado mais um keypad retrátil de 40 teclas (seção 4.2) | Você |
| C2 | Typewriter | A Linked Typewriter do próprio Aeronautics (mod `simulated`) | Você |
| C3 | Analógico | Seguir a lógica de entrada do Aeroworks (código MIT, sem assets) | Você |
| C4 | Saída analógica | Um par de frequências por direção do eixo, força de 0 a 15 | Recomendação |
| C5 | Subir de tier | Preserva todos os bindings | Recomendação |
| C6 | Linked Controller e Tweaked | Continuam pilotando com antena. O controle próprio ganha por canais, importação e visual, não por exclusividade | Recomendação |
| C7 | Importar de outro controle | Por slot na tela do controle e por clique/crafting. Sempre copia e devolve o original | Você |
| C8 | Descoberta pelo RCU | Caminho principal: o controle se monta com os receptores do veículo e o jogador só organiza | Você |
| C9 | Modo aprender | Obrigatório, como no Linked Controller | Você |
| C10 | Importação maior que o tier | Importa até o limite e lista o que ficou de fora | Recomendação |
| C11 | Teclas | Os comandos importados mantêm as mesmas teclas do original | Recomendação |
| C12 | HUD com o controle | Todos os tiers, desde o básico, aparecem no HUD do FPV, cada um com o próprio desenho e as teclas reagindo aos inputs em tempo real. O avançado mostra também o keypad retrátil | Você |
| P1 | Público | Modpack | Você |

**Mudança no PRD:** a seção do PRD que diz "O alcance ilimitado será uma propriedade inerente ao RCU e não precisará de um parâmetro de distância máxima" deixa de valer. O PRD precisa ser atualizado quando esta proposta for aprovada.

## 2. O que já existe

### No código

- `range/LinkRange` já representa `NONE`, `BLOCKS(n)` e `UNLIMITED`, e só `UNLIMITED` cruza dimensões. `ReachRules` e `RemoteReach` decidem o alcance, e `ReachHud` já mostra distância, tipo de link e contagem de receptores. Hoje nenhum equipamento fornece `BLOCKS(n)`: toda instalação é tratada como ilimitada.
- O link estendido só vale com sessão FPV ativa, e `control/ReleaseRepair` já solta os inputs que ficariam presos em receptores fora do alcance nativo.
- `RemoteSignalRouter` roteia por frequência do Create (`Couple<Frequency>`) em dois canais: `BUTTON` (liga/desliga) e `AXIS` (0..15). Um controle próprio entra nesse modelo sem mudar o roteamento.
- `pilot/ControllerKind` já distingue tipos de controle pelo nome no registro. Um tipo novo entra ali.
- O RCU não tem inventário. A tela atual (`RcuAccessScreen`, r_ui_lib) serve só para as permissões.
- `FpvSignal` e `StreamCoverage` já calculam qualidade de sinal para o HUD. A degradação perto do limite pode usar essa base.

### Controles que vamos importar

| Origem | Como guarda | Capacidade | Acesso |
|---|---|---|---|
| Linked Controller (Create) | Inventário de 12 slots de frequência no item | 6 botões: W, A, S, D, espaço, shift | Dependência obrigatória, API direta. O formato exato do componente será confirmado na implementação |
| Tweaked Controllers | Componente `create_tweaked_controllers:tweaked_controller_items`, um `ItemContainerContents` de 50 slots | 15 botões e 6 eixos de gamepad (os 4 eixos dos sticks em duas direções e 2 gatilhos dão 10 canais analógicos); 30 + 20 slots | Opcional. O componente pode ser lido pelo id no registro, sem referenciar classes do mod, então não precisa ficar em `integration/tweaked` |
| Linked Typewriter (`simulated`) | Bloco que também vira item. O block entity guarda a lista `Keys`; no item, ela vai em `minecraft:block_entity_data`. Cada entrada tem `GLFWKey`, `FirstItem` e `SecondItem` | Uma tecla do teclado por par de frequência, sem limite de quantidade no código, sempre força 15 | Dependência obrigatória (vem com o Aeronautics). `getTypewriterEntries()` e `KeyboardEntry.getAsCouple()` são públicos |

A própria Typewriter já aceita copiar um Linked Controller clicando nela. É o mesmo gesto que propomos, então o jogador já conhece.

A Typewriter tem um modo de vínculo que vale como referência para o modo aprender: com o item na mão, o jogador clica num Redstone Link e depois aperta a tecla, e o par de frequência daquele link fica salvo na tecla.

### Aeroworks (referência da entrada analógica)

Código MIT; assets "All Rights Reserved", que não serão usados. Mapeado a partir do jar 1.5.0 decompilado:

- **Teclado num eixo:** sem leitura contínua. Cada aperto dá um passo, e a tecla segurada repete passos num intervalo que depende da sensibilidade (`max(1, repeatDelayMs * 100 * escala / (4 * sensibilidade))`). Ao soltar, um *spring-back* opcional leva o valor de volta a zero depois de um atraso, passo a passo. Segurar a direção oposta recentra mais rápido.
- **Mouse:** usa o movimento relativo, não a posição. Descarta movimentos abaixo da zona morta e acumula `delta * 2 * sensibilidade / 100`. Cada N pixels acumulados vira um passo.
- **Gamepad:** lido por GLFW, sem dependência extra. Zona morta `max(0.1, deadzone / 20)`, remapeamento linear para fora dela, multiplicado pela sensibilidade, escalado para ±15 e limitado ao curso (`FULL` −15..15, `POSITIVE` 0..15, `NEGATIVE` −15..0).
- **Frequências:** cada canal analógico tem 4 slots, um par para a direção positiva e outro para a negativa. A força é o módulo do valor naquela direção. Esse é o formato da decisão C4.
- **Captura de binding:** a tela entra num modo "mexa o eixo" que detecta qual fonte se moveu mais (40 px de mouse ou 0,6 de eixo do gamepad) e mostra uma barra de progresso.
- **HUD:** desenha barras para eixos simples e um quadrado para pares de eixos, com marcador suavizado e a força da saída.
- **Rede:** o cliente só envia quando o valor inteiro muda.

**Pendência de licença:** a cópia decompilada não traz o arquivo LICENSE original. Precisamos obter o aviso MIT original do Aeroworks e mantê-lo (por exemplo em `THIRD_PARTY_NOTICES`) antes de distribuir código derivado.

## 3. Comunidade

Não existe pesquisa de opinião publicada sobre isso. O que segue é evidência indireta (mods que existem para resolver as mesmas dores) e uma simulação de perfis, marcada como hipótese.

### Evidências

- **Configurar frequências é a dor principal.** O autor do Create: Redstone Link GUI diz que fez o mod porque o Aeronautics aumentou muito o uso de Redstone Links. A própria Typewriter copia do Linked Controller, o Universal Keyboard Controller importa da Typewriter e Joystick e Compact Controls têm atalhos para configurar frequências. Várias soluções para o mesmo atrito confirmam que importar e descobrir automaticamente (C7, C8) é o diferencial com mais chance de adoção.
- **Isolar frequências entre veículos também incomoda.** Sable Scoped Links (MIT) limita links ao próprio sublevel, e o Create: Fieldwork tem um isolador de rede por veículo. Nossa regra de estender só os receptores do sublevel do RCU já vai nessa linha. Precisamos testar a convivência com esses dois mods e com o "Redstone Link Wildcard" do Create: Connected, que o Universal Keyboard avisa quebrar links.
- **Concorrente direto:** o Create: Droneworks Simulated (1.21.1, cerca de 19 mil downloads) tem câmera FPV com glitch analógico e controle remoto ligado a assento ou câmera, com alcance padrão de 1500 blocos. A página não fala de canais nem de upgrade de alcance. Isso calibra a expectativa: o jogador vai comparar o nosso tier intermediário com 1500 blocos.
- **Escala de adoção:** o Tweaked Controllers tem cerca de 1,5 milhão de downloads; o Universal Keyboard, cerca de 9,5 mil. Controle por gamepad tem público grande. Teclado completo é nicho.

### Simulação de perfis (hipóteses)

| Perfil | Alcance limitado | Controle próprio | O que faria desistir |
|---|---|---|---|
| Autor de modpack | Aceita e até prefere, se os alcances e as receitas forem configuráveis e a nether star puder ser trocada | Gosta de um item com progressão para encaixar nos capítulos de quest | Receita fixa no código, item sem tag, conflito com mods de link populares |
| Jogador de modpack, meio de jogo | Aceita se a primeira antena for barata e chegar cedo. Sem antena e sem aviso, a sensação é de que o mod quebrou | Experimenta se importar for um clique. Continua no Linked Controller enquanto ele bastar | Ter que refazer os bindings, ou o controle básico ser pior que o Linked Controller |
| Construtor de aeronaves | Quer o infinito e aceita pagar caro | Quer muitos canais, analógico de verdade e gamepad. Vai importar da Typewriter e do Tweaked | Perder canais na importação, analógico de teclado travado, sem gamepad |
| Servidor multiplayer | Gosta do limite como balanceamento (drones de ataque têm alcance) | Indiferente | Infinito barato demais, ou sem config por servidor |

**Previsão:** no começo a maioria fica no Linked Controller com antena barata, e o controle próprio ganha adoção a partir do meio do jogo. A condição é que o controle básico já supere o Linked Controller (mais botões e um joystick) e que importar não custe nada. O alcance limitado é aceitável desde que sem antena valha o nativo (A2), que a primeira antena seja acessível e que tudo seja configurável. Para validar, a proposta é um beta com 2 ou 3 autores de modpack antes do release.

## 4. Proposta

### 4.1 Antenas (fase 10)

**Tiers (alcance padrão, configurável):**

| Tier | Item | Alcance | Craft (rascunho) |
|---|---|---|---|
| — | sem antena | nativo do Create (256) | — |
| 1 | Antena de cobre | 512 | Crafting comum: Redstone Link, barras de cobre, chapa de ferro |
| 2 | Antena de latão | 2048 | Sequenced assembly sobre a antena 1: chapa de latão, válvula eletrônica (electron tube) |
| 3 | Antena parabólica | 4096 | Mechanical crafting com a antena 2, precision mechanisms e chapas de latão |
| 4 | Antena etérea | infinito, entre dimensões | Mechanical crafting com a antena 3, nether star e um item de endgame do Create/Aeronautics |

Valores decididos: 512, 2048, 4096 e infinito. O primeiro tier já fica bem acima dos 256 nativos, e o segundo passa dos 1500 blocos do Droneworks. São só os padrões: a config do servidor pode mudá-los.

**Regras:**

- O RCU ganha inventário com slots dedicados por tipo (A4). Uma antena no máximo. Outros tipos de upgrade entram depois, com o mesmo modelo.
- A antena define o `LinkRange` da instalação, no lugar do `UNLIMITED` fixo de hoje. O mesmo alcance limita a pilotagem estendida e o FPV.
- **Degradação:** nos últimos 15% do alcance (configurável), o FPV ganha estática crescente, o HUD mostra aviso e barras de sinal caindo, e a latência exibida sobe. Ao sair do alcance, os inputs estendidos são soltos na hora e o failsafe da fase 9 decide o resto (manter a sessão em espera, fechar depois de um prazo).
- Trocar ou tirar a antena com sessão aberta recalcula o alcance no tick seguinte.
- **Visual:** modelo diferente no topo do RCU para cada tier. Pode ter uma animação curta ao colocar a antena (encaixe e LED piscando).
- **Config do servidor:** alcance por tier, tamanho da zona de degradação e se o infinito cruza dimensões.
- Receitas em JSON (datapack) com tags `create_rc:antennas`.

**Tela:** um menu de container vanilla próprio, separado da tela de permissões (`RcuAccessScreen`). Assim os slots funcionam com o JEI e com automação sem código extra. A tela de permissões pode ganhar um botão que abre esse menu.

### 4.2 Controle remoto próprio (fases 11 e 12)

**Tiers:**

| Tier | Layout | Digitais | Analógicos | Importa sem perda |
|---|---|---|---|---|
| Básico | Controle compacto com um joystick | 8 (os 6 do Linked Controller mais Q e E) | 1 joystick (2 eixos, 4 direções) | Linked Controller |
| Intermediário | Gamepad com 2 sticks | 16 | 2 sticks e 2 gatilhos (10 direções) | Linked Controller; Tweaked inteiro (15 botões e 10 direções) |
| Avançado | Layout de gamepad completo e uma aba retrátil com keypad genérico | 22 no corpo e 40 no keypad | 2 sticks e 2 gatilhos | Linked Controller, Tweaked inteiro, Typewriter até 62 teclas (corpo e keypad) |

O desenho de cada tier (layout, antenas, mecanismo do keypad) está decidido em `DESIGN-CONTROLE.md`; no avançado o keypad abre em duas abas laterais, não desliza.

Contagens decididas. Com elas, cada tier absorve por completo o controle que o jogador provavelmente usava antes: o básico cobre o Linked Controller, o intermediário cobre o Tweaked e o avançado cobre uma Typewriter grande.

**Fontes de entrada, desde o básico:** teclado (com passos e spring-back do Aeroworks para os eixos), mouse opcional para o joystick e gamepad por GLFW quando houver um ligado. Ter gamepad não depende do tier: o tier define canais, não o dispositivo.

**Modelo de dados (componente do item):** uma lista de botões (tecla, par de frequência, opcional travar/alternar) e uma de eixos (fonte, par positivo, par negativo, ajustes de curso, sensibilidade, zona morta e spring). Ao subir de tier, a lista é copiada (C5).

**Três formas de preencher, em ordem de importância:**

1. **Descoberta pelo RCU (C8).** Com o controle vinculado, o botão "Descobrir" lista os pares de frequência dos Redstone Links receptores no sublevel do RCU, a mesma área que o alcance estendido atinge. Os pares ainda sem dono são colocados nos botões livres em ordem. O jogador arrasta para reorganizar ou para um eixo. O Create não diz se um receptor é usado como botão ou como analógico, então tudo entra como botão até o jogador mover.
2. **Importação (C7).** Pelo slot de importação na tela do controle ou clicando com o nosso controle numa Typewriter colocada. Copia e devolve o original. Mapeamento: Linked Controller para as mesmas teclas (W, A, S, D, espaço, shift); Tweaked para as mesmas posições do gamepad; Typewriter pelo código GLFW, primeiro nos botões com a mesma tecla e depois no keypad. O que não couber aparece numa lista "ficou de fora" (C10).
3. **Modo aprender (C9).** Como no Linked Controller: entrar no modo, clicar num link e apertar o botão ou mover o eixo (com a captura do Aeroworks para eixos).

**Roteamento:** um novo `ControllerKind`, botões em `Channel.BUTTON` e eixos em `Channel.AXIS`, pelo mesmo `RemoteSignalRouter`. O cliente envia só quando um valor muda. O alcance continua vindo do RCU (A1).

**Juice:**

- Na mão, em primeira e terceira pessoa: segurado com as duas mãos, sticks e botões se movendo com o input, antena do controle subindo ao abrir o FPV e o keypad do avançado deslizando para fora quando é usado. Mesmo pipeline dos óculos (`GogglesArms`, `HumanoidModelMixin`), sem biblioteca de animação.
- Telinha no controle com as barras de sinal do `FpvSignal`.
- **HUD do FPV (C12), em todos os tiers:** um canto da tela mostra o controle que o jogador está usando, com o desenho daquele tier. Cada botão acende quando é apertado e cada stick se move com o eixo. O básico já sai com o seu desenho na fase 11; o intermediário e o avançado ganham os seus na fase 12, e no avançado o keypad retrátil desliza para dentro do HUD quando é usado. Recomendo desenhar o modelo 3D do próprio item com o mesmo renderer animado da mão, para ter uma única fonte de animação, com um desenho 2D simples de reserva. O Linked Controller e o Tweaked, quando usados, aparecem com uma versão genérica.

### 4.3 Riscos e viabilidade

| Risco | Impacto | Mitigação |
|---|---|---|
| Conflito de teclas com o controle ativo (o keypad captura muitas teclas, inclusive a do chat) | Alto | Capturar só enquanto o controle está ativo, como o Linked Controller faz, e deixar uma tecla de saída fixa (Esc) |
| Lógica do Aeroworks derivada de decompilação, sem o LICENSE original | Médio | Obter o aviso MIT original e reescrever a partir do comportamento, não copiar o código decompilado |
| Formato interno do Tweaked ou da Typewriter mudar | Médio | Ler pelo componente ou codec público, testar a importação em GameTest com as versões fixadas e falhar com aviso, sem crash |
| Convivência com Sable Scoped Links, Fieldwork e Create: Connected | Médio | Testar na fase de compatibilidade e documentar |
| Controle básico parecer pior que o Linked Controller | Alto para a adoção | Básico com mais botões que ele, joystick e receita parecida |
| Sem antena, o mod parecer quebrado para quem já usava alcance ilimitado | Médio | Aviso claro no HUD ("Sem antena: alcance nativo") e uma entrada de guia ou Ponder sobre a antena |
| Gamepad junto com Controlify ou Controllable | Baixo | Só ler o GLFW enquanto o controle está ativo e testar com os dois |

Viabilidade técnica geral: **alta para as antenas** (a base de alcance está pronta, falta inventário, itens e a degradação) e **média-alta para o controle** (o roteamento está pronto; o grosso do trabalho é entrada, telas, importação e animação).

## 5. Plano de fases

As fases entram logo depois da fase 9 como fases 10, 11 e 12. Profiling e release passaram a ser as fases 13 e 14, e o profiling cobre também antenas e controle. O [plano de implementação](PLANO-IMPLEMENTACAO.md) já reflete essa ordem.

### Fase 10 — Alcance por antenas

- [ ] Inventário do RCU com slots dedicados por tipo, persistido e que sobrevive à quebra do bloco.
- [ ] Itens de antena 1 a 4 e receitas em datapack (cada uma consome a anterior).
- [ ] `LinkRange` vindo da antena, com alcances na config do servidor; o padrão deixa de ser `UNLIMITED`.
- [ ] Alcance limitando pilotagem estendida e FPV; recálculo ao trocar a antena.
- [ ] Zona de degradação: estática no FPV, aviso e barras no HUD.
- [ ] Saída do alcance ligada ao failsafe da fase 9.
- [ ] Modelo do RCU por tier e animação de encaixe.
- [ ] Testes: unitários para a regra de tier e degradação; GameTests para alcance por tier, troca de antena com sessão aberta, retirada da antena e infinito entre dimensões.
- [ ] `VALIDACAO-FASE-10.md` e atualização do PRD.

### Fase 11 — Controle próprio, tier básico

- [ ] Item, receita, vínculo com o RCU e novo `ControllerKind`.
- [ ] Componente de bindings (botões e eixos) e regras puras de mapeamento com testes unitários.
- [ ] Entrada por teclado com passos e spring-back; mouse e gamepad por GLFW, com captura de eixo.
- [ ] Roteamento pelo `RemoteSignalRouter` (BUTTON e AXIS).
- [ ] Descoberta pelo RCU e tela de organização (r_ui_lib).
- [ ] Importação do Linked Controller e da Typewriter; do Tweaked quando presente.
- [ ] Modo aprender.
- [ ] Animações na mão, em primeira e terceira pessoa.
- [ ] HUD do FPV com o controle básico desenhado e reagindo aos inputs em tempo real (a estrutura do HUD já serve para os outros tiers).
- [ ] GameTests: importação de cada origem, descoberta, roteamento analógico e soltura fora do alcance.
- [ ] `VALIDACAO-FASE-11.md`.

### Fase 12 — Tiers, keypad e HUD

- [ ] Tiers intermediário e avançado, com subida de tier preservando os bindings.
- [ ] Aba retrátil do keypad no avançado.
- [ ] Desenhos do intermediário e do avançado no HUD do FPV, incluindo o keypad retrátil deslizando quando usado.
- [ ] Telinha de sinal no controle.
- [ ] GameTests de subida de tier e de importação que não cabe no tier.
- [ ] `VALIDACAO-FASE-12.md`.

**Futuro (anotado):** repetidores e relés de sinal (A9) e outros tipos de upgrade no RCU.

## 6. Ainda em aberto

1. Nomes dos itens (antenas e tiers do controle).

## Fontes

- [Create: Redstone Link GUI](https://modrinth.com/mod/create-redstone-link-gui)
- [Sable Scoped Links](https://moddex.gg/mod/sable-scoped-links)
- [Create: Fieldwork](https://www.curseforge.com/minecraft/mc-mods/create-fieldwork)
- [Universal Keyboard Controller](https://modrinth.com/mod/universal-keyboard)
- [Create: Tweaked Controllers](https://modrinth.com/mod/create-tweaked-controllers)
- [Create: Droneworks Simulated](https://modrinth.com/project/MUCGQaGv)
- [Linked Typewriter (wiki Moddium)](https://moddium.com/minecraft/aeronautics/linked-typewriter)
- [Create Aeronautics: Joystick](https://www.curseforge.com/minecraft/mc-mods/create-aeronautics-joystick-control-stick)
- [Create Aeronautics: Compact Controls](https://modrinth.com/project/Se3H3xEe)
- [Redstone Link (wiki do Create)](https://create.fandom.com/wiki/Redstone_Link)
- Aeroworks 1.5.0 e simulated 1.3.2 (Aeronautics): análise local dos jars fixados, não incluída no repositório
