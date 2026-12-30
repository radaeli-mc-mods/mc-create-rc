# Validação da fase 7 — múltiplas câmeras, áudio, FOV e HUD

**Estado:** implementada — aguardando validação em jogo (o cliente não foi executado)
**Data:** 2026-12-06
**Plano:** [PLANO-IMPLEMENTACAO.md](PLANO-IMPLEMENTACAO.md), fase 7
**Decisões:** [ARQUITETURA.md](ARQUITETURA.md), seção "Fase 7 — múltiplas câmeras, áudio, FOV e HUD" (F7-01 a F7-10), confirmadas pelo usuário em 2026-12-06

## Ambiente

- Windows 11 Pro 10.0.26300, Java 21
- Minecraft 1.21.1, NeoForge 21.1.236
- Create 6.0.10, Create Aeronautics 1.3.2, Sable 2.0.5 (Sable Companion 1.6.0)
- Gradle 8.11.1, ModDevGradle 2.0.144
- GameTests em servidor de teste sem interface (`runGameTest`), mundo em `runs/gametest`, apagado a cada execução
- O cliente do jogo **não** foi executado: HUD, tela de sinal, teclas, override de FOV e áudio não foram vistos em jogo

## Resultado resumido

| Verificação | Comando | Resultado |
|---|---|---|
| Build | `build --console=plain` | Passou (`BUILD SUCCESSFUL`) |
| Testes unitários | incluídos no `build` | 136 passaram, 0 falhas. A fase 7 acrescentou 13: `FovStepsTest` (4), `FpvSignalTest` (5) e `HudMeasuresTest` (4) |
| GameTests | `runGameTest` | 61 testes registrados, todos passaram ("All 61 required tests passed"), incluindo os 2 novos de `FpvCameraSwitchTests`. Uma execução |
| Assinaturas dos mixins de cliente | `javap` no jar do Minecraft | Os três métodos de som de `ClientLevel` usados por `ClientLevelSoundMixin` existem com esses descritores. O Sable redireciona `distanceToSqr` dentro do mesmo `playSound`, o que é compatível com a injeção no início do método. O mixin não foi carregado: o servidor de teste não carrega mixins de cliente |

## Cenários

### Regras puras (testes unitários)

| # | Regra | Teste | Resultado |
|---|---|---|---|
| 1 | FOV em passos de 5°, de 30 a 110; um valor fora da grade vai para a próxima linha na direção do passo; o override substitui o padrão só quando existe | `FovStepsTest` | Passou |
| 2 | Estados do HUD a partir da sessão: `CAMERA_UNAVAILABLE` devolve a visão (PRD 15.3); as outras interrupções reconectam atrás da tela de sinal; `TIMEOUT` e `DESTINATION_LOST` terminam como conexão perdida; todo fim é terminal; uma imagem ao vivo nunca é coberta | `FpvSignalTest` | Passou |
| 3 | `LINK %` conta o quadrado transmitido em volta do chunk da câmera e só mostra 100% quando completo; latência suavizada, desconhecida sem resposta por 3 s, ignorando idas e voltas impossíveis | `HudMeasuresTest` | Passou |

### Servidor (`FpvCameraSwitchTests`)

| # | Cenário (verificação do plano) | O que o teste verifica | Teste | Resultado |
|---|---|---|---|---|
| 4 | Troca de câmera; câmera removida (selecionada e última) | Com três câmeras numa instalação estática, `CAMERA_NEXT` e `CAMERA_PREVIOUS` percorrem a ordem estável com volta nos dois sentidos, sem alterar a sessão. O status é `CONNECTED`, sem velocidade (instalação estática) e sem `CTRL`. Ao remover todas as câmeras, o status passa a `CAMERA_UNAVAILABLE` e uma tecla de câmera não muda a sessão interrompida. Um encerramento voluntário termina como `ENDED` | `theCameraKeysWalkTheStableOrderAndTheStatusFollowsTheSession` | Passou |
| 5 | FOV padrão no bloco | A câmera tem a caixa de valor do Create, começando em 70. 87 vira 85 (passo de 5); 500 para em 110; o registro do servidor vê o novo padrão; mudar o FOV pelo código atualiza a caixa | `theFieldOfViewBoxSetsTheCameraDefaultInSteps` | Passou |
| 6 | Persistência do FOV e da identidade com o block entity novo (`SmartBlockEntity`) | O teste existente de salvar e recarregar a câmera continua passando com a nova base | `CameraTests` (existente) | Passou |

### Não exercitados (precisam do cliente)

- **HUD:** posições, legibilidade em diferentes GUI scales e resoluções, cores dos estados, `CTRL` com pilotagem real, `SPD` em voo (a unidade do Sable, blocos/s, não foi conferida), `ALT`, latência e `LINK %`.
- **Tela de sinal:** aparecer ao ligar o FPV, durante o carregamento e na reconexão; sumir quando a imagem chega; o chiado leve e a faixa; a dica de saída com a tecla configurada.
- **Transição fixa (F7-11):** aparecer em toda entrada no FPV por pelo menos 1 s (2 s até a 0.2.0), mesmo com a imagem pronta na hora, sem a imagem piscar antes dela; durar mais quando a sincronização demora; `/create_rc fpv transition` mostra o valor e `transition <segundos>` o muda na próxima entrada.
- **Teclas:** `←`/`→` trocando de câmera com dois observadores em câmeras diferentes; `-`/`=`/`0` no FOV e o aviso "FOV" no HUD (desde a 0.2.1 o ajuste não é gravado; ver [VALIDACAO-AJUSTE-A6.md](VALIDACAO-AJUSTE-A6.md)).
- **Caixa de valor no bloco:** abrir com a chave inglesa na face de trás, inclusive numa câmera em sublevel.
- **Áudio:** sons do veículo remoto na mesma dimensão e em outra; som de dano do corpo durante o FPV; silêncio do entorno do corpo; volta do áudio ao sair.
- **Instalação estática perdendo disponibilidade:** a visão estática já carregada tem GameTest (fase 5), mas o descarregamento da instalação estática durante o FPV não tem teste próprio. Fica pendente no plano.

## Problemas encontrados durante a implementação

1. **`SmartBlockEntity.setRemoved` é `final`.** A remoção do registro de câmeras passou para `invalidate()`, que o Create chama tanto na remoção quanto no descarregamento, como antes.
2. **Behaviours do Create são criados no construtor da superclasse,** antes dos inicializadores de campo da câmera. O valor inicial da caixa é posto diretamente no padrão (70), e não lido do campo.

## Limitações conhecidas

- **Sem cliente real.** É o principal ponto a validar, junto com o que as fases 5 e 6 deixaram.
- **Chiado visual:** é uma exceção ao PRD 12.3 aprovada pelo usuário, limitada à tela sem imagem. Não há chiado sonoro.
- **Som roteado para o corpo** pelo caminho de entidade não passa pelo `PlayLevelSoundEvent` do NeoForge. Sons tocados direto no gerenciador de som (laços de entidades, jukebox) não são filtrados.
- **Ordem das câmeras por id:** uma câmera nova pode entrar no meio da numeração.
- **Mouse:** continua girando o corpo durante o FPV (limitação da fase 6).

## Como reproduzir

```powershell
.\gradlew.bat build --no-daemon --no-parallel --console=plain
.\gradlew.bat runGameTest
```

Em jogo: vincule os óculos ao RCU, coloque-os no capacete e aperte `Y`. Com duas ou mais câmeras, `←`/`→` trocam de câmera; `-`/`=` mudam o seu FOV e `0` volta ao da câmera. O FOV padrão da câmera é ajustado com a chave inglesa na face de trás do bloco. O HUD de alcance antigo pode ser ligado em `config/create_rc-client.toml` (`debug.reachHud = true`).
