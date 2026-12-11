# Plano de implementação — Create: Remote Aeronautics

**Data:** 2026-11-28  
**Status:** Planejamento; nenhuma fase validada por este documento  
**Fonte de requisitos:** [PRD 0.1.0](creaet-rc-prd.md)  
**Alvo:** Minecraft 1.21.1, NeoForge, Java 21  
**Nome público:** provisório no PRD; o projeto local usa `Create: RC`

Este plano detalha as fases 0–11 do PRD e as fases de alcance por antenas e controle próprio da [proposta](PROPOSTA-ALCANCE-E-CONTROLE.md) em tarefas, dependências e critérios de saída. As fases 10 a 12 vêm da proposta; profiling e release, que no PRD são as fases 10 e 11, aqui são as fases 13 e 14. O PRD continua sendo a referência do produto. Decisões propostas neste plano precisam ser confirmadas antes da implementação que depende delas; limitações descobertas não autorizam reduzir silenciosamente os requisitos.

## Ponto de partida

O checkout contém uma base mínima: entrada `CreateRcMod`, metadados NeoForge, configurações de execução de cliente/servidor e Gradle. Não contém implementação de RCU, controle remoto, câmeras, sessões ou integrações.

| Item | Estado observado |
|---|---|
| Minecraft / Java | 1.21.1 / 21 em `gradle.properties` |
| NeoForge | 21.1.265 configurado (era 21.1.236 até a fase 8; o Curios 9.6.1 exige 21.1.265); compatibilidade com o conjunto de mods ainda precisa ser comprovada |
| Build | Gradle 8.11.1 e ModDevGradle 2.0.144 configurados |
| Namespace | `com.radaeli.create_rc`; preservar a base `com.radaeli` |
| Dependências de gameplay | Create, Sable e Create Aeronautics ainda não declarados |
| Integrações opcionais | Tweaked Controllers, Curios e FTB Chunks ainda não declarados |
| Conteúdo | Somente a classe de entrada; recursos de gameplay ainda não implementados |
| Git | A pasta não foi reconhecida como repositório na inspeção inicial |

Essas informações descrevem arquivos inspecionados, não certificam build ou funcionamento em jogo. Não é necessário recriar o scaffold. As versões exatas de gameplay e os pontos de integração serão definidos na fase 0.

## Regras de execução

- Implementar para um único loader e uma única versão do Minecraft neste ciclo.
- Preservar controles, frequências, intensidades e comportamento local dos mods de origem. Nenhum bypass global de distância. O controle próprio das fases 11 e 12 convive com os controles de origem: importa deles por cópia e nunca os altera.
- Manter pilotagem e FPV independentes, com autoridade do servidor para identidade, permissões, sessões e carregamento.
- Introduzir encerramento, limpeza de recursos e testes junto de cada funcionalidade. A fase 9 consolida a recuperação; ela não é o primeiro momento de implementar failsafe.
- Separar simulação de sublevels, chunks do mundo e tracking do cliente. Validar cada responsabilidade individualmente.
- Tratar bibliotecas opcionais como ausentes por padrão e provar o funcionamento com e sem elas.
- Acrescentar modelos e traduções provisórios utilizáveis conforme cada bloco/item surgir. O acabamento final fica na fase 14.
- Manter este plano e as evidências de desenvolvimento no repositório. PRDs e planos não devem ser publicados no portal `mod-docs`.
- Não iniciar tarefas bloqueadas por uma decisão técnica sem registrar a escolha e sua evidência. Trabalho independente pode continuar.

## Marcos e dependências

| Fase | Entrega verificável | Dependências | Marco |
|---|---|---|---|
| 0 | Discovery e provas dos caminhos de maior risco | Base atual | Viabilidade técnica |
| 1 | RCU registrado, persistente e localizável | 0 | Identidade |
| 2 | Pairing, permissões e contratos de sessão | 1; decisões D01, D03, D07 | Acesso autorizado |
| 3 | Linked Controller remoto com isolamento | 2; POC 01 | Pilotagem em destino já disponível |
| 4 | Carregamento dinâmico compartilhado por sessões | 3; POC 02; D01, D02, D03 | M1: pilotagem sem observação |
| 5 | Streaming remoto e câmera em sublevel | 4; POCs 03 e 04; D04 | Perspectiva remota |
| 6 | FPV Goggles e sessões independentes | 5; D02 | M2: veículo pilotado e observado |
| 7 | Múltiplas câmeras, áudio, FOV e HUD | 6 | FPV completo |
| 8 | Tweaked Controllers, Curios e FTB Chunks | 4–7; POC 06 | Todas as integrações da primeira versão |
| 9 | Lifecycle completo e recuperação de falhas | 8; D05, D06 | Comportamento resiliente |
| 10 | Alcance por antenas no RCU, com degradação e failsafe | 9 | Alcance limitado |
| 11 | Controle próprio básico: importação, descoberta, modo aprender e HUD | 10 | Controle próprio jogável |
| 12 | Tiers intermediário e avançado, keypad retrátil e HUD de todos os tiers | 11 | Controle completo |
| 13 | Profiling, limites e matriz de compatibilidade | 12; D08 | Candidato técnico |
| 14 | Assets, receitas, documentação e checklist de release | 13; D09, D10 | M3: primeira versão pronta para revisão |

M1 e M2 são marcos internos de desenvolvimento. Não representam uma primeira versão pública com requisitos removidos: Tweaked Controllers, Curios e FTB Chunks continuam obrigatórios no escopo de entrega quando instalados.

A sequência definitiva deve ser revista ao encerrar a fase 0. Especialmente o streaming entre dimensões precisa ser provado antes de investir na implementação completa das fases seguintes.

## Fase 0 — Discovery e provas de conceito

**Objetivo:** comprovar os caminhos indispensáveis e escolher versões e contratos antes de consolidar a arquitetura.

### Tarefas

- [ ] Selecionar builds compatíveis de Create, Sable, Create Aeronautics e integrações opcionais para 1.21.1/NeoForge; registrar origem, versões, licenças aplicáveis e artefatos usados.
- [ ] Inspecionar fontes ou JARs exatos, registrando classes, métodos, assinaturas, lados de execução e estabilidade dos pontos de extensão. Preferir APIs públicas; justificar cada Mixin necessário.
- [ ] Inspecionar ativação/desativação do Linked Controller, composição de sinais, frequências e isolamento por dimensão/sublevel.
- [ ] Inspecionar persistência, resolução de sublevels descarregados, transformações interpoladas, tracking e eventos de assembly, disassembly, split e merge do Sable.
- [ ] Definir como preservar simultaneamente o contexto físico e o contexto remoto do cliente, inclusive entre dimensões, sem teleportar o jogador.
- [ ] Investigar as APIs de Tweaked Controllers, Curios e FTB Chunks, inclusive proteção durante deslocamento. A implementação completa das integrações permanece na fase 8.
- [ ] Configurar ambientes isolados de desenvolvimento com dependências fixadas, cliente e servidor dedicado; reaproveitar a base existente.
- [ ] Criar evidências das seis POCs abaixo, distinguindo protótipo descartável de código reaproveitável.
- [ ] Registrar arquitetura resultante, decisões D01–D07 e parâmetros ainda dependentes de profiling. Não criar todos os pacotes propostos no PRD antecipadamente.

| POC do PRD | Experimento mínimo | Evidência para aprovação |
|---|---|---|
| 01 — Remote Signal Routing | Controller original alcança receptores de um sublevel distante e de outra dimensão | Mesmas frequências em veículo vizinho e arredores não recebem extensão; comportamento local preservado; encerramento remove apenas a contribuição remota |
| 02 — Dynamic Sublevel Loading | Resolver estrutura descarregada, carregá-la, movê-la e liberar recursos | Fronteiras de chunks, velocidade elevada, volume físico e terreno inédito exercitados; referências/tickets retornam ao estado inicial |
| 03 — Remote World Streaming | Observar destino distante e em outra dimensão com corpo na origem | Origem continua atualizando; chunks, entidades e sublevels remotos chegam; saída restaura perspectiva e recursos |
| 04 — Sable Camera | Câmera local acompanha translação, pitch, yaw e roll | Orientação do bloco, offset da lente e interpolação corretos; listener remoto testado |
| 05 — Integrated Session | Combinar caminhos mínimos de controle, carregamento e observação | Veículo ultrapassa render distance do corpo e cruza várias fronteiras de chunks; saída sem sinais ou recursos abandonados |
| 06 — Tweaked Controllers | Capturar ciclo original com teclado, mouse e gamepad | Valores digitais/analógicos preservados e desativação limpa; registrar teste de gamepad real ou pendência explícita |

**Ordem interna sugerida:** inventário e contratos → POCs 01/02 e 03/04 → POC 05; investigar a POC 06 antes de fechar a arquitetura de adaptadores. São frentes tecnicamente independentes em parte, sem obrigação de executá-las simultaneamente.

**Entregáveis:** `docs/DISCOVERY-TECNICO.md`, `docs/ARQUITETURA.md` e registro das POCs com ambiente, passos, resultados e limitações.

**Critério de saída:** as seis POCs têm resultados registrados; os caminhos obrigatórios de controle isolado, recuperação de estrutura descarregada e FPV entre dimensões foram demonstrados. Se uma POC obrigatória falhar, registrar alternativas e resolver a incompatibilidade antes de declarar viabilidade. Uma pendência de hardware, como gamepad, permanece aberta e impede declarar validado o requisito correspondente.

## Fase 1 — RCU, identidade e persistência

**Objetivo:** criar uma instalação endereçável por identidade estável, independentemente de sua posição.

**Estado:** implementada — aguardando validação. Relatório: [VALIDACAO-FASE-1.md](VALIDACAO-FASE-1.md).

### Tarefas

- [x] Registrar RCU, item de bloco e block entity, com recursos provisórios e traduções.
- [x] Implementar UUID próprio, proprietário, modo de acesso e dados de localização necessários para resolver instalação estática ou sublevel.
- [x] Implementar índice persistente do servidor e reconciliação com o bloco real; diferenciar instalação temporariamente descarregada de instalação destruída.
- [x] Persistir referências sem depender exclusivamente de coordenadas, dimensão ou identificador temporário da estrutura.
- [x] Atualizar associação em assembly, disassembly e movimentação usando os contratos descobertos. Invalidar a identidade na destruição.
- [x] Definir tratamento de cópia de dados/blocos para impedir que dois RCUs independentes assumam indevidamente a mesma identidade.
- [x] Expor leitura de diagnóstico suficiente para verificar índice e localização, sem interface pública de automação adicional.

**Verificação:** round-trip de persistência; salvar/reabrir mundo; reiniciar servidor; mover e montar/desmontar estrutura; destruir e colocar novo RCU na mesma posição.

**Critério de saída:** o mesmo RCU é resolvido por UUID após movimento e reinício; um substituto recebe identidade nova; índice não restaura sessões ou tickets. Split/merge completos serão consolidados na fase 9, sem impedir seu tratamento básico quando exigido pelo caminho já implementado.

## Fase 2 — Pairing, permissões e base de sessões

**Objetivo:** garantir que somente ações válidas e autorizadas possam criar vínculos e intenções de uso.

**Estado:** implementada — aguardando validação. Relatório: [VALIDACAO-FASE-2.md](VALIDACAO-FASE-2.md).

### Tarefas

- [x] Implementar Shift + botão direito no RCU para controllers suportados e contrato de vínculo dos óculos, sem alterar frequências. Feito para controllers; o item dos óculos será entregue na fase 6.
- [x] Persistir um único UUID de RCU por item; substituir o vínculo anterior explicitamente e preservar os demais dados do item.
- [x] Implementar Public, Private e Shared, proprietário, lista de autorizados e a interface decidida em D07 (comandos; tela na fase 14, ver ARQUITETURA F2-03).
- [ ] Validar no servidor pairing, configuração, abertura, reconexão, seleção de câmera e revogação. Preparar chamadas ainda sem recurso implementado para as fases correspondentes. Seleção de câmera feita na fase 7 (`FpvCameraSwitchTests`); o restante está coberto por GameTests.
- [x] Definir contratos de `PilotSessionManager`, `FpvSessionManager` e autorização externa; manter referências a classes opcionais fora do carregamento obrigatório.
- [x] Introduzir estados de sessão, identificadores e cancelamento idempotente, com separação entre vínculo persistente, intenção de uso e sessão temporária.
- [x] Validar payloads: remetente, item/equipamento, interação legítima com o RCU, existência do destino, valores e autorização. Não aceitar localização ou identidade do cliente como prova de acesso. Não há payload de rede próprio nesta fase: a validação está nos comandos e nos eventos do servidor.
- [x] Adicionar feedback de vínculo criado/substituído, acesso negado, destino inexistente/indisponível e limite atingido; tooltip sem prometer disponibilidade de destino descarregado. Textos validados apenas com `FakePlayer`; ver VALIDACAO-FASE-2.

**Verificação:** permissões por modo; jogador sem acesso; pedidos inválidos; revogação; troca de vínculo; inventário, logout e reinício.

**Critério de saída:** vínculos persistem e substituem somente a associação; permissões são aplicadas no servidor; possuir ou segurar item vinculado não cria carregamento. A integração real com claims depende da fase 8.

## Fase 3 — Pilotagem com Linked Controller

**Objetivo:** controlar um destino já disponível utilizando a interação original do Create.

### Tarefas

- [x] Implementar o adaptador Create e o roteador remoto com os pontos de extensão aprovados na POC 01.
- [ ] Iniciar/encerrar pilotagem pelo ciclo original do controller; nenhuma tecla extra de ativação.
- [x] Resolver o RCU e restringir a extensão aos receptores do seu sublevel e dimensão. Resolver o caso estático conforme D05 antes de habilitá-lo.
- [ ] Reutilizar frequências e inputs existentes; preservar alcance e efeitos locais nativos, inclusive para controllers sem vínculo.
- [ ] Identificar a contribuição de cada sessão e compor sinais segundo o mod de origem, incluindo uso simultâneo de controles físicos e remotos.
- [x] Implementar timeout, remoção imediata de inputs após detecção de encerramento e invalidação por troca de item, morte, logout, acesso revogado ou RCU destruído.
- [ ] Implementar saída de redstone 0/15 baseada em pelo menos uma pilotagem ativa; observadores FPV nunca contam como pilotos.

**Verificação:** dois sublevels e links no ambiente com frequências iguais; origem e destino em dimensões distintas; dois pilotos; controle físico simultâneo; queda de uma sessão mantendo a contribuição das demais.

**Critério de saída:** controle funciona sem alterar o caminho nativo de input nem ampliar redes indevidas; não existem sinais presos; controladores não vinculados mantêm o comportamento original. Nesta fase, o destino pode estar previamente carregado pelo ambiente de teste.

## Fase 4 — Carregamento dinâmico sob demanda

**Objetivo:** iniciar uso em estrutura descarregada e sustentar sua simulação durante deslocamento, com limites e liberação previsíveis.

**Estado:** implementada — aguardando validação. Relatório: [VALIDACAO-FASE-4.md](VALIDACAO-FASE-4.md).

### Tarefas

- [x] Resolver localização persistida e solicitar disponibilidade do sublevel sem depender de proximidade do corpo do jogador.
- [x] Implementar referências por sessão e deduplicação por sublevel, incluindo vários RCUs e vários jogadores. Preparar referências FPV sem exigir sua implementação visual. A referência FPV usa o mesmo caminho (F4-12), sem teste até a fase 6.
- [x] Separar referências de simulação física e de chunks do ambiente; iniciar inputs somente quando o destino estiver pronto.
- [x] Calcular a região pelo volume físico transformado da estrutura, raio adicional e antecipação; atualizar por movimento sem recriar tickets desnecessariamente.
- [ ] Tratar geração permitida/proibida, fronteiras de chunks, estruturas grandes e alta velocidade conforme evidências da POC 02. **Pendente:** com geração proibida as bordas da região ainda podem gerar chunks (F4-06); estruturas grandes e alta velocidade sem medição.
- [x] Aplicar limites por jogador e globais, sem multiplicar custo pela quantidade de RCUs do mesmo sublevel; registrar em D08 como atribuir cotas quando vários jogadores compartilham destino.
- [x] Implementar configurações administrativas de carregamento e valores iniciais do PRD como provisórios, não como resultado de medição.
- [ ] Liberar referências na última sessão, com grace period; remover inputs antes desse período. Reutilizar referência durante reconexão sem vazamento. **Pendente:** liberação com graça e remoção de inputs antes dela estão cobertas por GameTest; falta teste da reutilização na reconexão.
- [x] Garantir que instalação estática não solicite force loading e que reinício não restaure sessões/tickets sem nova intenção válida. Estática coberta por GameTest; a ausência de restauração após reinício é por construção (F4-10), sem reinício real testado.

**Verificação:** veículo inicialmente descarregado; retorno após reinício; fronteiras e terreno inédito; duas sessões compartilhando um destino; múltiplos RCUs; cotas; desativação administrativa; encerramento/logout durante carregamento.

**Critério de saída / M1:** pilotagem remota operacional além do carregamento natural, inclusive entre dimensões; último usuário libera os recursos do addon após o grace period; zero referências adicionais quando não há uso. Instalações estáticas continuam dependentes de carregamento natural ou externo.

## Fase 5 — Streaming remoto e câmera virtual

**Objetivo:** tornar o destino renderizável mantendo o corpo e seu contexto de mundo ativos.

**Estado:** implementada — aguardando validação. Relatório: [VALIDACAO-FASE-5.md](VALIDACAO-FASE-5.md).

### Tarefas

- [x] Registrar FPV Camera com UUID persistente, orientação local, offset da lente e recursos provisórios.
- [x] Implementar descoberta por sublevel e a associação estática decidida em D04, sem carregar instalações estáticas por efeito colateral.
- [x] Implementar o contexto remoto comprovado na POC 03: chunks, iluminação, block entities, entidades, partículas, sky/fog, eventos e sublevels. *(Partículas enviadas pelo servidor ficam de fora; ver limitações da fase 5.)*
- [x] Preservar atualizações da região física do jogador; reutilizar dados sobrepostos quando possível e manter dimensões distintas corretamente isoladas. *(Reuso de dados sobrepostos não implementado; ver limitações da fase 5.)*
- [x] Aplicar limites de distância FPV do servidor e cliente, orçamento de envio inicial e atualização incremental; carregar no servidor não basta para declarar streaming pronto.
- [x] Implementar pose pela transformação interpolada do Sable, incluindo pitch/yaw/roll, orientação do bloco e posição da lente.
- [x] Trocar/restaurar a câmera principal sem mover a entidade física; manter código de renderização fora do carregamento de servidor dedicado.
- [x] Liberar tracking, contexto remoto e recursos de renderização em saída, falha e descarregamento. Manter um caminho de diagnóstico para exercitar o recurso antes dos óculos.

**Verificação:** câmera em estrutura rotacionando nos três eixos; região distante; outra dimensão; atualizações do corpo; entidades/iluminação; saída durante streaming; entrada repetida; inicialização em servidor dedicado.

**Critério de saída:** perspectiva remota funcional nos dois cenários dimensionais, interpolada e restaurável, sem teleportar o corpo nem deixar a origem desatualizada. O caminho de diagnóstico não substitui a interação final dos óculos.

## Fase 6 — FPV Goggles e sessões independentes

**Objetivo:** entregar o fluxo de uso integrado pelo jogador.

**Estado:** implementada — aguardando validação. Relatório: [VALIDACAO-FASE-6.md](VALIDACAO-FASE-6.md).

### Tarefas

- [x] Registrar FPV Goggles, equipamento no capacete vanilla, vínculo por Shift + botão direito e recursos provisórios. *(Curios fica para a integração opcional.)*
- [x] Implementar keybinding configurável de ativação/desativação. Equipar sem ativar não abre sessão nem carrega destino.
- [x] Validar equipamento, RCU, câmera, acesso e disponibilidade/autorização de carregamento no servidor.
- [x] Implementar sessões FPV independentes da pilotagem, compartilhando carregamento e mantendo seleção de câmera por observador.
- [x] Implementar estados e reconexão limitada à intenção ainda válida. Uma resposta atrasada não pode reabrir sessão cancelada ou restaurar recurso já liberado.
- [x] Encerrar na remoção dos óculos, morte, logout, destruição do RCU ou revogação; restaurar perspectiva em todos esses caminhos.
- [x] Bloquear abertura de inventários em FPV; preservar vulnerabilidade, efeitos/feedback de dano e captura original de inputs dos controllers. Ações não consumidas continuam sujeitas ao comportamento normal do jogador.
- [x] Aplicar D02 para FPV exclusivo em destino descarregado e disponibilizar feedback durante conexão/carregamento.

**Verificação:** piloto sem óculos; observador sem controller; piloto e observador distintos; uso simultâneo pela mesma pessoa; remoção dos óculos; dano sem encerramento; morte; cancelamento durante conexão; retorno de outra dimensão.

**Critério de saída / M2:** uma viagem além da render distance do corpo pode ser pilotada e observada por sessões independentes; sair do FPV não encerra outra pilotagem válida, e sair da pilotagem não encerra outro observador válido.

## Fase 7 — Múltiplas câmeras, áudio, FOV e HUD

**Objetivo:** completar a experiência FPV definida no PRD.

**Estado:** implementada — aguardando validação. Relatório: [VALIDACAO-FASE-7.md](VALIDACAO-FASE-7.md).

### Tarefas

- [x] Descobrir câmeras automaticamente e manter ordenação estável após movimento e recarregamento; permitir uma câmera selecionada por jogador.
- [x] Implementar keybindings de alternância e seleção independente entre observadores; revalidar associação e permissão no servidor.
- [x] Persistir FOV padrão da câmera, disponibilizar configuração local e override individual durante observação, sem zoom dinâmico. *(Padrão no bloco pela caixa de valor do Create; override no cliente, por câmera.)*
- [x] Fazer listener ambiental acompanhar câmera e dimensão remotas; preservar feedback sonoro de dano do corpo e restaurar áudio ao sair.
- [x] Implementar HUD com câmera atual/total, velocidade física, altitude, latência, qualidade real da conexão, estado e conexão de controller quando aplicável.
- [x] Definir semântica de cada indicador a partir de dados reais; telemetria em cadência própria, sem sincronização por frame ou interferência artificial. *(ARQUITETURA F7-06.)*
- [x] Enhancement: tela de "sinal conectando" enquanto a câmera remota não está pronta (chunk da lente ou sublevel ainda não chegou), em vez de manter a visão do jogador. Só cobre a espera real de conexão; não simula degradação de sinal. *(Também em carregamento e reconexão. O fundo tem um chiado visual leve e constante, exceção ao PRD 12.3 aprovada pelo usuário em 2026-12-06, só na tela sem imagem; ver ARQUITETURA F7-08.)*
- [x] Tratar câmera destruída/removida: selecionar alternativa válida ou restaurar perspectiva se não houver câmera, preservando pilotagem independente.
- [ ] Exercitar instalação estática já carregada e encerramento quando perder disponibilidade. **Pendente:** a visão estática já carregada é coberta por GameTest; a perda de disponibilidade da instalação estática não tem teste próprio.

**Verificação:** câmeras com orientações distintas; dois observadores; reload; remoção da câmera selecionada e da última câmera; FOV individual; áudio entre dimensões; GUI scales e resoluções diferentes.

**Critério de saída:** todos os campos do HUD têm significado definido, câmera e áudio restauram corretamente e a lista de câmeras permanece estável. Não existem controle de câmera pelo mouse, gimbal, zoom ou estabilização de horizonte.

## Fase 8 — Integrações opcionais da primeira versão

**Objetivo:** completar as três integrações sem tornar suas dependências obrigatórias.

### Tarefas

- [x] Implementar adaptador Tweaked Controllers preservando teclado, mouse, gamepad, intensidades analógicas, configuração e ativação/desativação originais. *(Captura com gamepad real pendente por falta de hardware; ver `VALIDACAO-FASE-8.md`.)*
- [x] Reutilizar roteamento comum quando comprovadamente compatível; isolar diferenças no adaptador, sem caminho paralelo de frequências.
- [x] Implementar equipamento e detecção dos óculos em slot Curios compatível, incluindo troca/remoção e prevenção de sessões duplicadas entre slots. *(Slots de cabeça e um slot dedicado.)*
- [x] Integrar FTB Chunks ao serviço de autorização: interação, propriedade, equipes/alianças, abertura/reconexão e restrições de carregamento.
- [x] Revalidar permissões relevantes quando veículo atravessar claims ou quando proteção/equipe mudar, aplicando a política descoberta sem contornar restrições administrativas.
- [x] Garantir que classes e recursos opcionais só sejam acessados quando a dependência correspondente estiver disponível. *(`OptionalIsolationTest`.)*
- [x] Executar matriz com nenhuma integração, cada uma isolada e todas juntas; investigar combinações adicionais quando houver interação entre elas. *(GameTests no servidor; cliente e gamepad pendentes, ver `VALIDACAO-FASE-8.md`.)*

**Verificação:** entradas digitais e analógicas com gamepad real; capacete e Curios; claims autorizados/negados e mudanças durante movimento; revogação durante sessão; cliente e servidor sem cada dependência opcional.

**Critério de saída:** as três integrações funcionam na matriz registrada, sem erros de inicialização quando ausentes. Se não houver gamepad disponível, registrar a validação pendente; entradas simuladas não bastam para fechar esse requisito da primeira versão.

## Fase 9 — Lifecycle completo, failsafe e edge cases

**Objetivo:** fechar os caminhos de recuperação e persistência atravessando todos os subsistemas.

**Estado:** implementada — aguardando validação em jogo. Relatório em [VALIDACAO-FASE-9.md](VALIDACAO-FASE-9.md): os caminhos são cobertos por GameTests com jogadores simulados. Faltam o cliente (perspectiva e mensagens), um reinício real do servidor dedicado, queda de conexão com jogadores reais e o merge feito com a "merging glue" em jogo.

### Tarefas

- [x] Consolidar assembly/disassembly preservando identidade sempre que tecnicamente possível; liberar recursos do sublevel desmontado e aplicar regras de instalação estática.
- [x] Tratar split com RCU seguindo o bloco físico, redescoberta de câmeras e transferência correta das referências.
- [x] Tratar merge com seleção aleatória no servidor da unidade efetiva, persistir o resultado sem novo sorteio ao carregar e aplicar D06 aos vínculos anteriores.
- [x] Reconciliar vários RCUs/sessões na estrutura resultante sem duplicar tickets, sinais ou cotas.
- [x] Auditar destruição, troca de item, remoção de equipamento, morte, logout, revogação, timeout e indisponibilidade do destino.
- [x] Exercitar reconexão por indisponibilidade transitória e transição de dimensão, sem reconectar após encerramento definitivo.
- [x] Provar cancelamento/limpeza idempotentes durante respostas tardias, carregamento parcial e falhas de tracking/renderização.
- [x] Reiniciar servidor com vínculos salvos e sessões antes ativas: preservar dados duráveis e exigir nova utilização válida para carregar.

**Verificação:** cenários de lifecycle com dois pilotos e dois observadores; encerramento de uma sessão preservando outras; destruição em carregamento; split/merge com sessões; reconexão; restart; perda abrupta de conexão.

**Critério de saída:** cada caminho registra destino dos vínculos, sessões, contribuições de sinal, referências, tracking e perspectiva. Sem sessão válida, não há inputs remotos e os recursos adicionais são liberados no prazo configurado.

## Fase 10 — Alcance por antenas

**Objetivo:** trocar o alcance remoto ilimitado por alcance definido pela antena instalada no RCU. Decisões e motivos em [PROPOSTA-ALCANCE-E-CONTROLE.md](PROPOSTA-ALCANCE-E-CONTROLE.md).

**Estado:** implementada — aguardando validação em jogo. Relatório em [VALIDACAO-FASE-10.md](VALIDACAO-FASE-10.md). Lógica coberta por testes unitários e GameTests; o visual (antena no RCU, animação, tela e HUD) só compila e ainda não foi visto no jogo.

### Tarefas

- [x] Inventário do RCU com slots dedicados por tipo de upgrade (por enquanto só antena), num menu de container próprio, persistido e preservado ao quebrar o bloco.
- [x] Antenas de tier 1 a 4 (512, 2048 e 4096 blocos e infinito entre dimensões), com receitas em datapack em que cada tier consome o anterior.
- [x] `LinkRange` da instalação vindo da antena, com alcances na config do servidor. Sem antena, só o alcance nativo do Create; o padrão deixa de ser `UNLIMITED`.
- [x] O mesmo alcance limita a pilotagem estendida e o FPV; trocar ou tirar a antena recalcula no tick seguinte.
- [x] Zona de degradação perto do limite: estática no FPV, aviso e barras de sinal no HUD. *(`LinkQuality` no servidor; `FpvHud` desenha a linha ANT com barras, o aviso piscando e a interferência proporcional à queda.)*
- [x] Ao sair do alcance, soltar os inputs estendidos e entregar o resto ao failsafe da fase 9.
- [x] Modelo do RCU diferente por tier de antena, com animação de encaixe. *(Modelos gerados por `blockbench/rcu-antennas.mjs`; `RcuAntennaRenderer` anima a troca e pisca o LED.)*
- [x] Atualizar o PRD: o alcance ilimitado deixa de ser propriedade inerente do RCU.

**Verificação:** testes unitários da regra de tier e da degradação; GameTests de alcance por tier, troca e retirada da antena com sessão aberta e antena infinita entre dimensões.

**Critério de saída:** sem antena vale só o alcance nativo; com antena, pilotagem estendida e FPV param no alcance do tier, com aviso antes e soltura dos inputs depois.

## Fase 11 — Controle próprio, tier básico

**Objetivo:** entregar um controle remoto do mod que absorve os comandos de uma contraption sem configuração repetida.

**Estado:** implementada — aguardando validação em jogo. Relatório em [VALIDACAO-FASE-11.md](VALIDACAO-FASE-11.md). Servidor, dados, importação, descoberta e modo aprender têm testes unitários e GameTests; entrada do cliente, tela de configuração, controles animados e HUD só compilam e ainda não foram vistos no jogo.

### Tarefas

- [x] Item do tier básico (8 botões e 1 joystick), receita, vínculo com o RCU e novo `ControllerKind`. *(`ControllerKind.TRANSMITTER`, receita `basic_controller`; vale para os três tiers.)*
- [x] Componente de bindings (botões e eixos, um par de frequência por direção) e regras puras de mapeamento com testes unitários.
- [x] Entrada por teclado com passos e retorno ao centro; mouse e gamepad por GLFW, com captura de eixo. Lógica baseada no Aeroworks (MIT), com o aviso de licença original mantido. *(O texto MIT original não estava disponível localmente: `THIRD_PARTY_NOTICES.md` credita e marca o aviso original como pendente.)*
- [x] Roteamento pelo `RemoteSignalRouter` (`BUTTON` e `AXIS`), enviando só quando um valor muda.
- [x] Descoberta dos receptores no sublevel do RCU e tela para organizar os comandos. *(`client/transmitter/TransmitterConfigScreen`: abas Botões/Teclado/Eixos, frequências fantasma, captura de tecla, arrastar para trocar, ajustes do eixo e prévia 3D.)*
- [x] Importação por cópia do Linked Controller e da Linked Typewriter, e do Tweaked Controllers quando presente, devolvendo sempre o original e listando o que não couber.
- [x] Modo aprender, como no Linked Controller. *(Lógica do cliente e do servidor; falta ver em jogo.)*
- [x] Animações na mão, em primeira e terceira pessoa, e HUD do FPV com o desenho do controle básico reagindo aos inputs. *(Botões como peças próprias: teclas afundam e acendem, chaves viram, gatilhos e pás entram no corpo; `TransmitterHud` desenha o modelo 3D no rodapé do FPV.)*

**Verificação:** GameTests de importação de cada origem, descoberta, roteamento analógico e soltura fora do alcance; teste sem o Tweaked carregado.

**Critério de saída:** uma contraption já mapeada para Linked Controller ou Typewriter é pilotada com o controle básico sem refazer nenhum binding.

## Fase 12 — Tiers, keypad e HUD

**Objetivo:** completar a progressão do controle e a representação visual de todos os tiers.

**Estado:** implementada — aguardando validação em jogo. Relatório em [VALIDACAO-FASE-12.md](VALIDACAO-FASE-12.md). Receitas de subida, importação maior que o tier e entrada do keypad têm testes; os desenhos do HUD e a telinha de sinal só compilam e ainda não foram vistos no jogo.

### Tarefas

- [x] Tiers intermediário (16 botões, 2 sticks e 2 gatilhos) e avançado (22 botões no corpo e keypad retrátil de 40 teclas), com subida de tier que preserva os bindings. *(Receitas `create_rc:transmitter_upgrade` que herdam o transmissor da grade; o visual dos modelos e da animação do keypad é do lado visual.)*
- [x] Desenhos do intermediário e do avançado no HUD do FPV, incluindo o keypad deslizando quando usado. *(`TransmitterHud` desenha o modelo de cada tier; o keypad do T3 abre no HUD enquanto suas teclas são usadas.)*
- [x] Telinha de sinal no controle. *(As 4 barras da tampa seguem as barras da antena do FPV do jogador local.)*

**Verificação:** GameTests de subida de tier e de importação maior que o tier; Tweaked inteiro no intermediário e Typewriter grande no avançado.

**Critério de saída:** cada tier absorve por completo o controle de origem correspondente e aparece no HUD com os inputs em tempo real.

## Fase 13 — Profiling e compatibilidade

**Objetivo:** transformar os valores propostos em limites medidos e verificar a matriz de suporte.

### Tarefas

- [ ] Incluir nas medições o alcance por antenas (troca de tier, degradação) e o controle próprio (taxa de pacotes de eixo).
- [ ] Medir baseline sem sessão e comparar veículo único, múltiplos veículos, grandes volumes, alta velocidade, terreno inédito e vários observadores.
- [ ] Medir MSPT/TPS, FPS, latência de input, memória, tráfego, chunks/tickets e tempo de liberação; registrar hardware, versões, cenário e duração.
- [ ] Exercitar sessões prolongadas e ciclos repetidos de entrada/saída, verificando estabilização de memória e contadores após aquecimento.
- [ ] Fixar D08: raios, antecipação, timeouts, grace period, cotas e limite de FPV com base nas medições; registrar orçamentos de aceitação reproduzíveis.
- [ ] Testar renderer vanilla e, em builds compatíveis com o conjunto escolhido, Sodium, Iris e shader packs; documentar versões e limitações reais sem presumir compatibilidade.
- [ ] Executar singleplayer, LAN e servidor dedicado com múltiplos clientes, destinos na mesma/outra dimensão e integrações presentes/ausentes.
- [ ] Executar build, testes e verificações de recursos/artefato efetivamente configurados; confirmar isolamento cliente/servidor no JAR de produção.
- [ ] Consolidar matriz de aceitação abaixo, com evidência por requisito e pendências explícitas.

**Critério de saída:** sem falhas bloqueadoras ou vazamentos conhecidos nos cenários exercitados; limites fundamentados e matriz registrada. Compatibilidade não testada permanece sem declaração de suporte comprovado. Problemas técnicos não autorizam remover requisitos do PRD.

## Fase 14 — Assets, receitas e preparação de release

**Objetivo:** preparar uma primeira versão utilizável e revisável com todos os requisitos obrigatórios concluídos.

### Tarefas

- [ ] Resolver nome público e D09/D10 sem derivá-los automaticamente do diretório; manter identificadores técnicos estáveis salvo decisão explícita de migração.
- [ ] Finalizar modelos/texturas de RCU, câmera e óculos, ícones, HUD e traduções; testar colocação, orientação, inventário e equipamento.
- [ ] Implementar receitas/progressão aprovadas e conferir obtenção no jogo, loot e tags pertinentes.
- [ ] Finalizar metadados, dependências obrigatórias/opcionais e descrição player-facing com as versões comprovadas.
- [ ] Atualizar README conciso em inglês e guias de instalação, pairing, pilotagem, FPV, permissões, limites e configurações reais. Usar `mod-docs-sync` para documentação correspondente em inglês/pt-BR; não publicar planejamento.
- [ ] Preparar notas da versão com funcionalidades implementadas, requisitos e limitações relevantes; ao atualizar versão/changelog, seguir `release-versioning` e não criar seção `Unreleased`.
- [ ] Revalidar JAR final e smoke test em ambiente isolado, incluindo servidor dedicado, receitas/assets e jornada completa de uso.
- [ ] Registrar checklist final com evidências, limitações conhecidas e todos os requisitos obrigatórios concluídos.

**Critério de saída / M3:** artefato e documentação prontos para revisão, sem pendências nos critérios obrigatórios da primeira versão. Este plano não autoriza commit, push, tag, publicação ou instalação em instância pessoal.

## Decisões a fechar

Os itens abaixo derivam da seção 25 do PRD. As sugestões são pontos de partida para decisão, não alterações aprovadas do produto.

| ID | Questão | Encaminhamento proposto | Prazo / bloqueio |
|---|---|---|---|
| D01 | Proprietário offline com usuário autorizado online | Investigar políticas externas; propor autorização pela sessão do usuário atual, preservando limites e restrições administrativas | Discovery; antes de fases 2/4 |
| D02 | FPV exclusivo pode carregar sublevel descarregado? | Propor sim quando autorizado e dentro das cotas, coerente com referências FPV; comprovar recuperação pelo índice | Discovery; antes de fases 4/6 |
| D03 | Configuração individual de carregamento no RCU | Propor não adicionar controle redundante inicialmente; definir efeito de políticas administrativas sobre sessões já ativas | Discovery; antes de fases 2/4 |
| D04 | Associação de câmeras estáticas | Escolher mecanismo explícito e determinístico, considerando fronteira da instalação e privacidade; não inferir sublevel inexistente | Discovery; antes da fase 5 |
| D05 | Escopo dos controles em instalação estática | Definir regra de receptores sem ampliar indiscriminadamente redes do entorno; manter FPV estático exigido | Discovery; antes de habilitar controle estático na fase 3 |
| D06 | Vínculos após merge | Definir redirecionamento/aliases ou invalidação com feedback, preservando seleção aleatória persistida da unidade efetiva exigida pelo PRD | Discovery; contrato antes da fase 1, cobertura completa na fase 9 |
| D07 | Interface de permissões | Definir interação e apresentação de proprietário, Public/Private/Shared, lista de jogadores e revogação | Discovery; antes da fase 2 |
| D08 | Limites definitivos e contagem de cotas | Definir contagem por sublevel e atribuição por usuário; medir os valores propostos no PRD e fixar timeouts/orçamentos | Semântica antes da fase 4; valores finais na fase 13 |
| D09 | Receitas e progressão | Propor receitas após estabilizar os componentes e revisar a progressão com Create; antenas e controles seguem a proposta | Antes da fase 14 |
| D10 | Identidade visual | Revisar o mockup de conceito existente e escolher modelos, itens e HUD; confirmar nome público provisório | Direção do HUD definida na fase 7 (mockup sem bússola, ARQUITETURA F7-01); modelos, itens e nome na fase 14 |

## Rastreabilidade e aceitação da primeira versão

| Requisito / referência do PRD | Fases responsáveis | Evidência mínima |
|---|---|---|
| UUID, índice persistente e novo RCU sem herdar identidade (§4, §8.8) | 1, 9 | Restart, mudança de posição, destruição/substituição |
| Pairing de controller/óculos sem alterar frequências (§6) | 2, 6 | Vínculo/substituição, inventário, logout e reinício |
| Controller original antes/durante/depois da sessão (§5) | 3, 8 | Ativação original, controller sem vínculo e retorno ao uso local |
| Alcance remoto isolado e entre dimensões (§5.3–5.6) | 0, 3 | Frequências iguais no destino, vizinho e ambiente; duas dimensões |
| Múltiplos pilotos e controle físico simultâneo (§5.5) | 3, 9 | Remover um piloto sem apagar demais transmissores |
| Carregar destino, acompanhar volume e gerar terreno (§8) | 0, 4, 13 | Destino descarregado, fronteiras, velocidade e terreno novo |
| Deduplicação, limites e liberação; nada permanente (§4.5, §8, §17) | 4, 9, 13 | Contadores antes/durante/depois, vários RCUs/usuários e grace period |
| FPV estático sem force loading (§8.7) | 5–7, 9 | Instalação disponível e perda de carregamento externo/natural |
| Pose completa e interpolada da câmera (§9) | 0, 5 | Pitch/yaw/roll, orientação do bloco e offset |
| Corpo ativo sem teleportar; streaming entre dimensões (§10–11) | 0, 5, 6 | Origem atualizando, dano, morte e restauração |
| Pilotar/observar independentemente e múltiplos observadores (§10.4, §14) | 6, 7 | Combinações de sessões e seleções independentes |
| Áudio remoto, dano do corpo e restauração (§11.4) | 0, 7 | Sons nas duas origens e saída do FPV |
| Câmeras estáveis, alternância, FOV e HUD (§9, §12) | 5, 7 | Reload, câmera removida, overrides individuais e GUI scales |
| Redstone 0/15 apenas para pilotagem (§4.6) | 3, 6, 9 | Piloto, observador exclusivo e último piloto desconectado |
| Timeout, revogação, reconexão e limpeza isolada (§14–16) | 2–4, 6, 9 | Perda abrupta, cancelamento, falha parcial e resposta tardia |
| Assembly, disassembly, split e merge (§7) | 1, 4, 9 | UUID/vínculos corretos, câmeras redescobertas e recursos transferidos |
| Tweaked Controllers e sinais analógicos (§5.7) | 0, 8 | Teclado, mouse e gamepad, intensidade e encerramento |
| Curios e FTB Chunks, opcionais seguros (§10.1, §16.3) | 8, 13 | Slots, claims/equipes, fronteiras e inicialização sem dependências |
| Singleplayer, LAN, dedicado e compatibilidade gráfica (§2, §11.5) | 0, 5, 8, 13 | Matriz exata de ambientes, versões e renderizadores exercitados |
| Alcance por antenas, degradação e failsafe ([proposta](PROPOSTA-ALCANCE-E-CONTROLE.md)) | 10, 13 | Cada tier, troca de antena com sessão aberta e infinito entre dimensões |
| Controle próprio, importação sem reconfiguração e HUD ([proposta](PROPOSTA-ALCANCE-E-CONTROLE.md)) | 11, 12 | Importar de cada origem, descobrir receptores e ver os inputs no HUD |
| Assets, receitas e documentação para uso (§21, §25) | 14 | Jornada de instalação → obtenção → pairing → uso → encerramento |

## Como registrar progresso

Para encerrar uma fase, marcar as tarefas concluídas e registrar em um relatório de validação: versões/ambiente, cenário, resultado, evidência e pendências. Uma fase pode estar implementada e continuar aguardando validação; não confundir build aprovado com aceitação em jogo.

Usar os estados **não iniciada**, **em andamento**, **implementada — aguardando validação**, **validada** ou **bloqueada**, com motivo e próxima ação. Todas as fases começam como **não iniciadas** neste plano; as evidências anteriores do scaffold não validam funcionalidades do PRD.

Os testes unitários devem focar regras com risco real: permissões, transições, persistência, composição/remoção de contribuições, contagem de referências/cotas e transformações. Testes de integração e manuais cobrem dependências, streaming, renderização, hardware e lifecycle. Acrescentar casos quando o comportamento correspondente for implementado, sem esperar a fase 13.

Não há estimativa de calendário neste documento: a fase 0 precisa esclarecer especialmente streaming e APIs do Sable para permitir estimativas fundamentadas. O próximo trabalho executável é o inventário de versões e contratos da fase 0.
