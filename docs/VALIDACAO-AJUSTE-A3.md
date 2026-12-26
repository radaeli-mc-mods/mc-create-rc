# Validação do ajuste A3 — home do RCU

> **Atualizado em 2026-12-25.** A home, a tela de acesso e o menu de upgrades descritos aqui viraram uma tela só; vale [VALIDACAO-UI-UX.md](VALIDACAO-UI-UX.md).

**Estado:** implementado — aguardando validação em jogo. O cliente do jogo **não** foi executado: a home, o "voltar" das duas telas de fluxo e o novo acabamento do menu de upgrades não foram vistos.
**Data:** 2026-12-11
**Plano:** [PLANO-AJUSTES-POS-FASE-12.md](PLANO-AJUSTES-POS-FASE-12.md), fase A3 (item 3)

## Ambiente

- Windows 11, Java 21
- Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5, R-UI 0.14.0
- GameTests em servidor de teste sem interface (`runGameTest`), jogadores `FakePlayer`

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build completo (inclui testes unitários) | `build` | BUILD SUCCESSFUL; 309 testes unitários, 0 falhas |
| GameTests sem mods opcionais | `runGameTest` | "All 109 required tests passed" |
| GameTests com os três | `runGameTest -Pintegrations=tweaked,curios,ftbchunks` | "All 109 required tests passed" |

## O que mudou

**Home (`client/rcu/RcuHomeScreen`, R-UI).** O clique direito no RCU abre a home no lugar da tela de acesso. Cabeçalho igual ao da tela de acesso (título, dono, id curto, tipo, uso), extraído para `RcuHeader`. Duas seções:

- **Upgrades**, a principal: contagem "N / M instalados" e um cartão por `UpgradeType`, numa `ScrollView` que cresce até o que a janela permite. Cada cartão tem o item instalado num soquete (ou o soquete vazio), o nome do tipo, o nome do item em cobre (ou "Slot vazio") e as linhas de impacto, sem borda colorida. Embaixo, "Gerenciar upgrades", desligado com tooltip para quem não é dono nem operador (a mesma regra do servidor).
- **Acesso**: o modo atual com ícone (cadeado aberto, fechado ou lista), nome e a dica curta; no modo compartilhado, quantos estão na lista. Embaixo, "Configurar acesso".

**Impacto descrito pelo servidor.** `UpgradeType.impact(instalado, RangeSettings, alcance nativo)` devolve linhas `UpgradeImpact.Line` (rótulo, valor com argumentos, ênfase NORMAL / POSITIVE / MUTED / WARNING; sem rótulo, a linha ocupa o cartão). A antena delega para a regra pura `range/AntennaImpact`:

- instalada: só o alcance, em blocos ou "Ilimitado" (o ilimitado preso à dimensão, guardado como `Integer.MAX_VALUE`, também), com "· interdimensional" ao lado quando atravessa dimensões; e a descrição do que a antena faz (estende a visão FPV e a pilotagem pelo FPV);
- vazia: "Só o alcance nativo do link do Create, N blocos" e a dica de instalar uma antena.

A tela não tem código de antena: monta os cartões da lista. Um tipo novo é uma constante com `accepts` e `impact`, e as chaves de idioma das suas linhas.

**Snapshot ampliado.** `RcuAccessPayloads.Snapshot` ganhou `upgrades` (um `UpgradeCard` por tipo: chave do nome, o `ItemStack` instalado e as `ImpactLine`s) e `open`. Um snapshot com `open` (clique no RCU, ou voltar do menu de upgrades) abre a home se nenhuma tela daquele RCU estiver aberta; os demais (respostas da tela de acesso, refreshes) só atualizam uma tela aberta do mesmo RCU, home, acesso ou upgrades (`RcuSnapshotView`). Os alcances vêm de `LoadingConfig` no servidor.

**Atualização com a home aberta.** Uma mudança no container de upgrades (mão ou menu) marca o RCU em `RcuAccessService.upgradesChanged`; no fim do tick sai um refresh para os jogadores a até 16 blocos do RCU (seguindo o sublevel). Várias mudanças no mesmo tick viram um envio.

**Telas de fluxo.**

- Acesso: botão voltar no cabeçalho (título "ACESSO"), que reabre a home com o último snapshot sem ida ao servidor. Saíram "Changes apply immediately", "ESC close" e o botão de upgrades do rodapé; a linha de retorno só aparece quando há resposta de uma ação. O campo de nome usava uma chave inexistente (`player_hint`); passou a usar `placeholder`.
- Upgrades: continua container vanilla (JEI vê o slot). O menu leva o id da instalação nos dados extras (`RcuUpgradesMenu.rcuId`). Acabamento da home: painel ardósia, borda fina, faixa cobre à esquerda, faixa de título, soquete com moldura cobre; o título virou "Upgrades". Botão "Voltar" plano no canto: fecha o menu nos dois lados e abre a home com o último snapshot, e pede um novo ao servidor (`OpenHome`, que confere alcance de novo). O texto do que a antena dá vem do snapshot do servidor, que o menu recebe ao abrir; antes vinha da config local do cliente, que num servidor dedicado não é a do servidor.
- Textos removidos dos dois idiomas: `screen.create_rc.rcu_access.instant_hint`, `screen.create_rc.rcu_access.esc`, `gui.create_rc.rcu_access.upgrades`, `container.create_rc.rcu_upgrades.empty`, `.range`, `.unlimited`.

## Cenários

| Teste | O que cobre |
|---|---|
| `AntennaImpactTest` (unitário) | Slot vazio com alcance nativo; T2 com 2048 blocos e a descrição; T4 ilimitado interdimensional; T4 ilimitado preso à dimensão; T4 limitado em blocos |
| `theHomeCardsFollowTheInstalledAntenna` (GameTest) | Um cartão por tipo; slot vazio mostra o alcance nativo; com a antena de latão, o cartão traz o item e o alcance da config do servidor |
| `theMenuMovesAntennasBothWaysAndOnlyTakesAntennas` | Ajustado para o construtor do menu com o id da instalação |

## Limitações conhecidas

- O refresh vai para quem está a até 16 blocos do RCU, não para quem tem a tela aberta: um jogador perto, sem tela, recebe e descarta. Mudanças de upgrade são raras, então não há registro de quem está olhando.
- Uma resposta de erro sem o block entity carregado mostra todos os slots vazios.
- O Esc fecha a tela em qualquer nível, como no vanilla; voltar é pelo botão.
- O menu de upgrades ainda só tem o slot da antena: um tipo novo aparece na home sozinho, mas precisa do seu slot no `RcuUpgradesMenu` (que já conta os slots por `UpgradeType.values()`) e no desenho da tela.

## Para validar em jogo

1. Clique direito no RCU sem antena: abre a home com o cartão da antena vazio ("Só o alcance nativo do link do Create, N blocos"), "0 / 1 instalados" e o modo de acesso com ícone.
2. "Gerenciar upgrades": abre o menu com o novo acabamento. Colocar uma antena de cobre: o texto da esquerda mostra o alcance. "Voltar": a home abre sem piscar o mundo e o cartão mostra o ícone, o nome, "Alcance N blocos" e a descrição.
3. Com a home aberta, outro jogador (ou a mão, em LAN) troca a antena: o cartão atualiza sozinho. Com a antena Ender: "Ilimitado, interdimensional".
4. "Configurar acesso": voltar pelo botão do cabeçalho leva à home com o modo novo. Não há mais "Changes apply immediately" nem "ESC close".
5. Como jogador que não é dono: "Gerenciar upgrades" desligado com a tooltip; a tela de acesso continua somente leitura.
6. Conferir os dois idiomas e uma janela pequena (escala de GUI alta): os cartões rolam e nada se sobrepõe.
7. Teste de extensão: adicionar localmente uma constante de teste em `UpgradeType` (com `accepts` e `impact`) e conferir que aparece um segundo cartão sem mudar a home.
