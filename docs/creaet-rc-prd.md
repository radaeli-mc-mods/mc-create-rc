# PRD — Create: Remote Aeronautics

**Versão do documento:** 0.1.0  
**Status:** Planejamento  
**Minecraft:** 1.21.1  
**Mod Loader:** NeoForge  
**Linguagem:** Java 21  
**Categoria:** Create Aeronautics Addon  
**Nome:** Provisório

---

# 1. Visão do produto

Create: Remote Aeronautics é um addon que permite transformar estruturas físicas construídas com Sable e Create Aeronautics em veículos remotamente controláveis, utilizando os sistemas de controle já existentes no ecossistema Create.

O mod introduz uma infraestrutura de comunicação remota com alcance definido por antenas, carregamento sob demanda de sublevels e visualização em primeira pessoa através de câmeras instaladas nas estruturas.

O objetivo é permitir a construção de:

- Drones FPV.
- Aeronaves não tripuladas.
- Veículos terrestres remotamente operados.
- Submarinos de exploração.
- Veículos industriais.
- Máquinas de exploração remota.
- Sistemas de monitoramento de estruturas estáticas.

O mod não deverá restringir sua aplicação a uma categoria específica de veículo.

## 1.1. Princípios de design

- Preservar os sistemas de controle originais do Create.
- Não implementar um sistema próprio de frequências.
- Não implementar um sistema próprio de física.
- Não introduzir requisitos energéticos.
- Priorizar baixa latência.
- Preservar a liberdade criativa dos jogadores.
- Manter baixo impacto computacional quando não estiver em uso.
- Utilizar os sistemas e APIs existentes sempre que possível.
- Delegar automações, navegação e mecanismos de segurança às construções dos jogadores.

# 2. Dependências e compatibilidade

| Dependência | Tipo |
|---|---|
| Minecraft 1.21.1 | Obrigatória |
| NeoForge | Obrigatória |
| Create | Obrigatória |
| Sable | Obrigatória |
| Create Aeronautics | Obrigatória |
| Create: Tweaked Controllers | Integração opcional |
| Curios API | Integração opcional |
| FTB Chunks | Integração opcional |

As integrações opcionais deverão fazer parte do escopo da primeira versão, mas sua ausência não deverá impedir a inicialização do mod.

O mod deverá funcionar em singleplayer, LAN e servidores dedicados, exigindo instalação no cliente e no servidor.

As versões exatas das dependências serão estabelecidas durante a etapa de discovery.

# 3. Componentes do produto

O mod adicionará inicialmente três novos elementos ao Minecraft.

| Componente | Tipo | Responsabilidade |
|---|---|---|
| Remote Control Unit (RCU) | Bloco | Identidade, conectividade e carregamento |
| FPV Camera | Bloco | Ponto de observação remoto |
| FPV Goggles | Equipamento | Acesso à perspectiva das câmeras |

O Linked Controller e o Tweaked Controller continuarão sendo os dispositivos utilizados para pilotagem.

Não será adicionado um controller próprio.

# 4. Remote Control Unit

## 4.1. Descrição

O Remote Control Unit é o componente central do mod.

Quando instalado em uma estrutura Sable, permite que controllers e óculos FPV vinculados ao dispositivo estabeleçam conexões remotas com o sublevel ao qual pertence.

O RCU não deverá participar diretamente da configuração das frequências de redstone.

## 4.2. Responsabilidades

- Identificar persistentemente uma instalação remota.
- Identificar o sublevel ao qual pertence.
- Autorizar conexões remotas.
- Associar controllers e óculos FPV.
- Descobrir câmeras disponíveis.
- Gerenciar sessões de controle e observação.
- Solicitar carregamento do sublevel.
- Solicitar carregamento do ambiente ao redor do sublevel.
- Expor estado de conectividade via redstone.
- Gerenciar permissões de acesso.

## 4.3. Propriedades

- Funcionamento passivo.
- Não requer Forge Energy.
- Não requer energia cinética.
- Não requer combustível.
- Alcance remoto definido pela antena instalada no RCU.
- Comunicação entre dimensões com a antena de tier máximo.
- Compatível com estruturas móveis e estáticas.
- Identidade persistente independente da posição atual do bloco.

## 4.4. Identidade

Cada RCU deverá possuir um UUID persistente.

Esse UUID será utilizado como referência pelos itens vinculados.

A identidade do RCU não deverá depender exclusivamente de:

- Coordenadas no mundo.
- Coordenadas internas do sublevel.
- Dimensão atual.
- Identificador temporário da estrutura física.

O servidor deverá manter um índice persistente que permita localizar o RCU mesmo quando sua estrutura estiver descarregada.

Modelo conceitual:

```typescript
interface RemoteControlUnit {
  id: UUID;
  ownerId: UUID;
  accessMode: AccessMode;
  allowedPlayers: UUID[];
  dimension: DimensionId;
  sublevelId: UUID | null;
  lastKnownLocation: BlockPosition;
}
```

O modelo é ilustrativo e não representa uma implementação obrigatória em TypeScript.

## 4.5. Múltiplos RCUs

Uma contraption poderá conter múltiplos RCUs.

Entretanto, não haverá benefícios cumulativos associados à existência de múltiplas unidades na mesma estrutura.

O carregamento deverá ser deduplicado por sublevel, independentemente da quantidade de RCUs ou sessões conectadas.

Cada controller continuará vinculado a apenas um RCU.

## 4.6. Saída de redstone

O RCU deverá fornecer um sinal de redstone indicando a existência de pelo menos uma sessão de pilotagem ativa.

| Estado | Potência |
|---|---:|
| Nenhum piloto conectado | 0 |
| Pelo menos um piloto conectado | 15 |

Sessões exclusivamente FPV não deverão ativar essa saída.

A saída permitirá que jogadores construam seus próprios mecanismos de segurança:

- Pouso automático.
- Frenagem.
- Desligamento de motores.
- Ativação de mecanismos de emergência.
- Alarmes de desconexão.
- Sistemas autônomos de recuperação.

O mod não implementará diretamente essas automações.

# 5. Sistema de controle remoto

## 5.1. Integração com Linked Controller

O Linked Controller original do Create deverá continuar funcionando normalmente.

O addon deverá estender sua capacidade de comunicação quando:

1. O item estiver vinculado a um RCU válido.
2. O jogador estiver autorizado a acessar o RCU.
3. O jogador tiver ativado o modo de controle original do item.
4. O sublevel de destino estiver disponível para simulação.
5. A sessão remota estiver válida.

O jogador deverá continuar utilizando a interação original do Create para ativar o modo de controle.

Não será necessário pressionar uma tecla adicional para iniciar a pilotagem remota.

## 5.2. Preservação do comportamento original

O addon não deverá:

- Alterar a interface original do Linked Controller.
- Substituir seus keybindings.
- Introduzir novas frequências.
- Alterar a configuração das frequências existentes.
- Substituir Redstone Links.
- Alterar globalmente o alcance das redes de redstone.
- Interferir em controllers não vinculados.
- Impedir o controle físico de uma contraption.

O alcance estendido deverá existir somente no contexto de uma conexão remota válida, e é o da antena instalada no RCU.

## 5.3. Isolamento de comunicação

A extensão de alcance deverá ser aplicada exclusivamente aos Redstone Links pertencentes à estrutura do RCU: o sublevel associado a ele e todos os sublevels conectados a esse, direta ou indiretamente (swivel bearing, mola, corda, docking connector). Uma parte que se solta deixa de receber os sinais imediatamente.

Redstone Links localizados em outras estruturas ou no ambiente próximo ao destino não deverão receber sinais em razão da extensão remota de alcance.

O comportamento local nativo do controller deverá ser preservado.

Caso existam Redstone Links próximos ao corpo do jogador, seu comportamento continuará sujeito às regras originais do Create, e não ao alcance estendido pelo addon.

## 5.4. Frequências

O gerenciamento de frequências permanecerá integralmente sob responsabilidade do mod de origem.

O addon não deverá armazenar uma configuração paralela de frequências.

O RCU será responsável por estabelecer o contexto remoto no qual os sinais originais poderão alcançar seus receptores.

## 5.5. Múltiplos jogadores

O addon não introduzirá um sistema de arbitragem de pilotagem.

Múltiplos jogadores poderão estabelecer conexões com uma mesma contraption.

Caso utilizem controllers configurados com as mesmas frequências, poderão acionar os mesmos mecanismos.

A combinação de sinais deverá seguir o comportamento original dos sistemas de controle.

Também deverá ser possível controlar remotamente uma contraption enquanto outro jogador estiver fisicamente presente nela ou utilizando seus mecanismos de controle.

## 5.6. Comunicação entre dimensões

Uma conexão remota deverá ser possível independentemente da dimensão em que o jogador esteja localizado.

Exemplos:

- Jogador no Overworld controlando um veículo no Nether.
- Jogador no Nether controlando uma aeronave no Overworld.
- Jogador no Overworld observando uma câmera no End.

O sistema deverá resolver corretamente a dimensão de destino e operar sobre a rede de Redstone Links correspondente.

A entidade física do jogador não deverá ser teleportada.

## 5.7. Create: Tweaked Controllers

O addon deverá suportar o mod Create: Tweaked Controllers desde a primeira versão.

A integração deverá preservar:

- Inputs de teclado.
- Inputs de mouse.
- Inputs de gamepad.
- Configurações originais.
- Intensidades de sinal suportadas pelo mod.
- Comportamentos analógicos.
- Ciclo de vida original de ativação e desativação.

A implementação deverá utilizar adaptadores específicos para cada sistema de controle, permitindo futuras integrações sem reestruturar o núcleo do addon.

# 6. Pairing

## 6.1. Controllers

O vínculo será estabelecido utilizando Shift + botão direito sobre o RCU enquanto o jogador estiver segurando um controller compatível.

Cada controller poderá estar vinculado a somente um RCU por vez.

Vincular um controller a um novo RCU substituirá o vínculo anterior, sem modificar suas frequências.

O vínculo deverá persistir após:

- Logout.
- Reinicialização do servidor.
- Troca de dimensão.
- Movimentação do sublevel.
- Armazenamento do item em inventários.

## 6.2. FPV Goggles

Os óculos FPV serão vinculados diretamente ao RCU utilizando a mesma interação.

O jogador não precisará vincular individualmente cada câmera.

Todas as câmeras disponíveis serão descobertas através da instalação associada ao RCU.

## 6.3. Feedback

O jogador deverá receber feedback ao:

- Estabelecer um vínculo.
- Substituir um vínculo.
- Tentar acessar uma instalação privada.
- Tentar acessar um RCU inexistente.
- Tentar acessar uma instalação indisponível.
- Atingir um limite de carregamento.

O tooltip dos itens vinculados deverá indicar a existência e, quando possível, o estado da associação.

Não será implementado um sistema de nomes customizados na primeira versão.

# 7. Ciclo de vida das estruturas Sable

## 7.1. Assembly

Quando uma estrutura contendo um RCU for transformada em um sublevel, o dispositivo deverá atualizar sua associação sem perder sua identidade.

## 7.2. Disassembly

Quando a estrutura for desmontada, o RCU deverá preservar seu UUID sempre que tecnicamente possível.

A instalação passará a operar como estrutura estática.

O force loading associado ao sublevel deverá ser liberado.

## 7.3. Split

Quando um sublevel for dividido:

- O RCU permanecerá associado à estrutura que contém fisicamente o bloco.
- Os dispositivos vinculados continuarão apontando para esse RCU.
- As câmeras serão redescobertas.
- As câmeras separadas do RCU deixarão de estar disponíveis naquela instalação.

## 7.4. Merge

Quando duas estruturas contendo RCUs forem unificadas:

- Um dos RCUs será selecionado aleatoriamente como unidade efetiva da operação de merge.
- A seleção deverá ocorrer no servidor.
- O resultado deverá ser persistido.
- Não deverá ocorrer uma nova seleção aleatória a cada carregamento.
- O carregamento da estrutura resultante deverá ser deduplicado.

A política de redirecionamento dos vínculos anteriores deverá ser definida durante o discovery.

## 7.5. Destruição

A destruição de um RCU deverá:

- Invalidar suas sessões remotas.
- Remover os sinais de controle originados pelas sessões afetadas.
- Encerrar as sessões FPV vinculadas.
- Liberar referências de carregamento.
- Invalidar o registro persistente correspondente.

Um novo RCU instalado na mesma posição não deverá assumir automaticamente a identidade do dispositivo destruído.

# 8. Sistema de carregamento

## 8.1. Carregamento sob demanda

O carregamento deverá ser orientado por sessões de utilização.

Uma contraption deverá receber carregamento adicional do addon quando existir pelo menos uma das seguintes condições:

- Um controller vinculado estiver em modo de controle ativo.
- Um jogador estiver utilizando uma câmera FPV da instalação.

Possuir um controller vinculado, segurá-lo passivamente ou equipar os óculos sem ativar o FPV não deverá causar carregamento.

## 8.2. Ausência de carregamento permanente

O addon não deverá funcionar como um chunk loader autônomo permanentemente ativo.

Uma contraption abandonada, sem sessões ativas, deverá retornar ao ciclo de carregamento normal do Minecraft e do Sable.

O logout deverá remover as referências de carregamento pertencentes ao jogador desconectado.

A presença de um RCU no veículo não será suficiente para mantê-lo carregado indefinidamente.

## 8.3. Tipos de carregamento

O sistema deverá distinguir três responsabilidades:

### Sublevel loading

Garantir que a estrutura física permaneça disponível e simulada pelo Sable.

### World chunk loading

Garantir que o ambiente ao redor da estrutura esteja disponível para:

- Física.
- Colisões.
- Entidades.
- Block entities.
- Redstone.
- Geração de terreno.

### Remote client tracking

Garantir que o cliente receba os dados necessários para renderizar a região observada pela câmera.

O carregamento no servidor não deverá ser considerado equivalente à disponibilidade dos dados no cliente.

## 8.4. Referência de carregamento

Cada sublevel deverá possuir um conjunto de referências ativas.

Exemplo:

```text
Sublevel A
├── Pilot session: Player 1
├── Pilot session: Player 2
└── FPV session: Player 3
```

A estrutura deverá permanecer carregada enquanto existir uma referência válida e autorizada.

Encerrar uma sessão não deverá descarregar uma estrutura ainda utilizada por outra sessão.

O último encerramento deverá iniciar o processo de liberação do carregamento adicional.

## 8.5. Carregamento dinâmico

Os chunks carregados deverão acompanhar a movimentação física da contraption.

O sistema deverá:

- Considerar os limites físicos da estrutura.
- Antecipar a direção de deslocamento.
- Carregar novos chunks antes da chegada do veículo, quando possível.
- Evitar recriação desnecessária de tickets.
- Liberar regiões que deixaram de ser necessárias.
- Suportar contraptions de diferentes dimensões físicas.
- Evitar descarregamentos nas fronteiras de chunks.
- Permitir geração de terreno inédito.

O raio deverá ser aplicado considerando o volume ocupado pela estrutura, e não exclusivamente a posição do RCU.

## 8.6. Configurações iniciais propostas

| Configuração | Valor inicial |
|---|---:|
| Raio adicional de simulação | 4 chunks |
| Distância máxima de visualização FPV | 8 chunks |
| Limite de sublevels carregados por jogador | 2 |
| Limite global de sublevels carregados | 16 |
| Margem inicial de antecipação | 2 chunks |
| Grace period de descarregamento | 5 segundos |
| Permitir geração de terreno | Sim |
| Permitir carregamento remoto | Sim |

Os valores são propostas iniciais e deverão ser ajustados através de profiling.

A distância de visualização FPV deverá ser limitada pelas configurações do servidor e do cliente.

O grace period não deverá manter sinais de controle ativos após a desconexão.

## 8.7. Estruturas estáticas

O RCU deverá funcionar quando instalado em estruturas não pertencentes a um sublevel.

Nesse cenário:

- O sistema de câmeras continuará disponível.
- Nenhum force loading será solicitado pelo addon.
- A instalação dependerá do carregamento natural ou externo dos chunks.
- A observação será encerrada quando a instalação deixar de estar disponível.

O mecanismo de associação das câmeras e o escopo dos controles remotos em estruturas estáticas deverão ser definidos separadamente.

## 8.8. Persistência e reinicialização

O servidor deverá persistir:

- Identidades dos RCUs.
- Associações.
- Permissões.
- Últimas localizações conhecidas.
- Configurações de carregamento.

Sessões temporárias e tickets ativos não deverão ser restaurados automaticamente sem uma utilização válida.

Após a reinicialização, o carregamento deverá ser restabelecido quando uma nova sessão for iniciada.

# 9. FPV Camera

## 9.1. Descrição

A FPV Camera é um bloco que estabelece um ponto de observação remoto.

Quando instalada em um sublevel, sua posição e orientação deverão acompanhar integralmente as transformações físicas da estrutura.

## 9.2. Propriedades

- Funcionamento passivo.
- Orientação determinada pelo posicionamento do bloco.
- Perspectiva fixa.
- Sem movimentação independente pelo mouse.
- Sem zoom.
- Sem estabilização de horizonte.
- FOV configurável.
- Identidade persistente.
- Descoberta automática dentro do sublevel.

## 9.3. Transformação espacial

A posição da câmera deverá ser calculada a partir da transformação espacial do sublevel.

Conceitualmente:

```text
World Camera Pose =
    Sublevel Render Transform
    × Camera Local Transform
```

A transformação deverá considerar:

- Translação.
- Pitch.
- Yaw.
- Roll.
- Orientação local do bloco.
- Offset físico da lente.
- Interpolação entre estados físicos.

A câmera deverá utilizar a transformação interpolada disponível para renderização, evitando movimento limitado à frequência dos ticks do servidor.

O sistema deverá evitar conversões desnecessárias para ângulos de Euler e preservar a orientação tridimensional completa.

## 9.4. FOV

O campo de visão deverá ser configurável:

- Diretamente na câmera.
- Remotamente durante uma sessão FPV.

A proposta inicial é que cada câmera possua um FOV padrão persistente e que ajustes feitos durante a observação funcionem como overrides individuais do jogador.

O ajuste não deverá funcionar como um sistema de zoom dinâmico.

## 9.5. Múltiplas câmeras

Uma contraption poderá possuir qualquer quantidade de câmeras, respeitando eventuais limites administrativos.

As câmeras deverão ser descobertas automaticamente pelo RCU.

Cada jogador poderá observar somente uma câmera por vez.

Jogadores diferentes poderão observar câmeras diferentes da mesma estrutura.

A alternância deverá ser realizada através de keybindings específicas.

A ordenação das câmeras deverá ser estável, evitando mudanças inesperadas durante a movimentação ou recarregamento da contraption.

Exemplo de identificação:

```text
CAM 01 / 03
```

Não será necessário nomear individualmente as câmeras.

# 10. FPV Goggles

## 10.1. Equipamento

Os óculos deverão ser equipáveis:

- No slot de capacete vanilla.
- Em um slot compatível da Curios API, quando disponível.

Equipar os óculos não deverá iniciar automaticamente uma sessão FPV.

## 10.2. Ativação

O jogador deverá utilizar uma keybinding configurável para ativar ou desativar o modo FPV.

Requisitos para ativação:

- Óculos equipados.
- Vínculo válido.
- RCU existente.
- Permissão de acesso.
- Pelo menos uma câmera disponível.
- Instalação disponível ou autorizada para carregamento.

Não será obrigatório segurar um controller.

## 10.3. Comportamento do jogador

Durante uma sessão FPV:

- A entidade física permanecerá em sua posição original.
- O jogador continuará vulnerável.
- O jogador continuará sujeito às regras físicas normais.
- Receber dano não encerrará automaticamente a sessão.
- O feedback visual e sonoro de dano deverá ser preservado.
- A abertura de inventários deverá ser bloqueada.
- Os controles existentes deverão preservar seu comportamento original.

O addon não deverá substituir os caminhos originais de captura de input dos controllers.

Caso uma ação não seja consumida pelo controller ativo, ela poderá continuar afetando normalmente a entidade do jogador.

O movimento da câmera não deverá ser controlado pelo mouse.

A morte do jogador ou remoção dos óculos deverá encerrar a sessão FPV.

## 10.4. Observação independente

A utilização dos óculos não dependerá de uma sessão de pilotagem.

Será possível:

- Pilotar sem FPV.
- Observar sem pilotar.
- Pilotar e observar simultaneamente.
- Observar um veículo pilotado por outro jogador.
- Utilizar câmeras diferentes entre piloto e observadores.

# 11. Arquitetura de renderização FPV

## 11.1. Renderização local

O mod não deverá implementar transmissão de vídeo convencional.

Não será necessário:

- Capturar frames no servidor.
- Codificar imagens.
- Comprimir vídeo.
- Transmitir frames pela rede.
- Decodificar vídeo no cliente.

O cliente deverá renderizar diretamente a perspectiva remota utilizando o renderer do Minecraft.

O servidor será responsável por disponibilizar os dados do mundo e da estrutura necessários para essa renderização.

## 11.2. Virtual camera

Durante uma sessão FPV, a câmera principal do cliente deverá assumir a transformação espacial da câmera remota.

A entidade física do jogador não deverá ser modificada ou teleportada para produzir esse efeito.

A implementação deverá garantir a restauração integral da perspectiva original após o encerramento da sessão.

## 11.3. Contexto de mundo remoto

O cliente deverá receber dados suficientes para renderizar:

- Chunks.
- Block entities.
- Entidades.
- Partículas.
- Iluminação.
- Sky e fog.
- Sublevels Sable.
- Transformações físicas.
- Atualizações de blocos.
- Eventos sonoros.

O mundo ao redor do corpo do jogador deverá continuar sendo atualizado durante a sessão FPV.

A arquitetura deverá suportar dois contextos espaciais simultâneos:

1. Contexto físico do jogador.
2. Contexto visual remoto.

Quando estiverem em dimensões diferentes, será necessário suportar também contextos de dimensão distintos.

Esse requisito deverá ser validado através de uma prova de conceito antes da implementação definitiva.

## 11.4. Áudio

Durante a sessão FPV, o listener de áudio ambiental deverá acompanhar a posição e a orientação da câmera remota.

Sons relacionados diretamente ao estado físico do jogador, especialmente dano, deverão continuar sendo apresentados.

Ao encerrar o FPV, o listener deverá retornar ao contexto original.

## 11.5. Compatibilidade gráfica

O sistema deverá priorizar compatibilidade com:

- Renderer original do Minecraft.
- Sodium.
- Iris.
- Shader packs.
- Renderização de sublevels do Sable.

A compatibilidade com renderizadores alternativos deverá ser validada progressivamente, sem assumir funcionamento automático.

# 12. HUD FPV

## 12.1. Direção visual

A interface deverá ser inspirada em sistemas FPV reais, adaptada à linguagem visual do Minecraft e do Create.

O HUD deverá ser:

- Minimalista.
- Legível.
- Pouco intrusivo.
- Integrado à perspectiva.
- Compatível com diferentes resoluções e GUI scales.

## 12.2. Informações

O HUD deverá apresentar:

- Identificador da câmera atual.
- Quantidade de câmeras disponíveis.
- Velocidade da contraption.
- Altitude.
- Latência de conexão.
- Indicador de qualidade da conexão.
- Estado da sessão.
- Indicação de conexão do controller, quando aplicável.

A velocidade deverá ser obtida a partir do estado físico do sublevel.

A altitude deverá representar a coordenada vertical da câmera ou da estrutura, sem exigir cálculo de distância até o terreno.

## 12.3. Estados

O HUD deverá representar estados funcionais como:

- Connecting.
- Loading.
- Connected.
- Reconnecting.
- Camera unavailable.
- Connection lost.

Não serão implementados efeitos artificiais de:

- Estática.
- Interferência de rádio.
- Pixelização.
- Distorção por distância.
- Redução de qualidade baseada em ping.

Problemas de rede deverão produzir suas consequências naturais, sem penalizações simuladas.

# 13. Networking e performance

## 13.1. Objetivos

A comunicação deverá priorizar:

- Baixa latência.
- Baixo overhead.
- Atualizações incrementais.
- Ausência de duplicação de dados.
- Reutilização da sincronização existente.
- Limitação de tráfego desnecessário.

## 13.2. Canais conceituais

| Categoria | Prioridade |
|---|---|
| Encerramento de sessão e failsafe | Crítica |
| Inputs de controle | Crítica |
| Transformações físicas | Alta |
| Atualizações do mundo remoto | Alta |
| Carregamento inicial de chunks | Alta, com orçamento |
| Telemetria | Média |
| Metadados e configurações | Baixa |

Essas prioridades representam decisões de produção, processamento e enfileiramento de mensagens.

Não representam garantias de reordenação de dados já enviados pela conexão TCP.

## 13.3. Reutilização de sistemas existentes

O addon deverá evitar duplicar:

- Inputs já transmitidos pelo controller.
- Frequências configuradas.
- Estados físicos do Sable.
- Dados de chunks já disponíveis.
- Atualizações nativas de entidades.

Sempre que possível, deverá estender os mecanismos existentes de tracking e sincronização.

## 13.4. Atualização visual

A câmera deverá ser atualizada na frequência de renderização do cliente.

Transformações recebidas deverão utilizar os mecanismos de interpolação apropriados do Sable.

A telemetria não deverá exigir sincronização a cada frame.

## 13.5. Condições degradadas

O mod não deverá implementar mecanismos artificiais para simular conexão ruim.

Em condições de:

- TPS baixo.
- Ping alto.
- Saturação da rede.
- Geração lenta de chunks.

O comportamento poderá sofrer atraso naturalmente.

Ainda assim, o addon deverá garantir que não existam inputs permanentemente presos, vazamentos de sessões ou tickets abandonados.

## 13.6. Transporte

A primeira implementação deverá utilizar a infraestrutura de networking existente do Minecraft e do NeoForge.

A introdução de um transporte UDP próprio estará fora do escopo inicial.

Caso profiling demonstre limitações relevantes, alternativas poderão ser estudadas posteriormente.

# 14. Gerenciamento de sessões

## 14.1. Tipos

### Pilot Session

Representa a utilização ativa de um controller vinculado.

Responsável por:

- Autorizar a extensão de alcance.
- Solicitar carregamento.
- Gerenciar o ciclo de vida dos sinais.
- Atualizar o estado de conectividade do RCU.

### FPV Session

Representa a observação ativa de uma câmera.

Responsável por:

- Solicitar carregamento.
- Gerenciar tracking remoto.
- Selecionar a câmera.
- Gerenciar perspectiva.
- Gerenciar áudio.
- Atualizar o HUD.

As duas sessões deverão ser independentes.

## 14.2. Estados

```text
IDLE
  ↓
CONNECTING
  ↓
LOADING
  ↓
ACTIVE
  ↓
INTERRUPTED
  ↓
RECONNECTING
  ↓
ACTIVE ou CLOSED
```

## 14.3. Reconexão

Interrupções transitórias deverão permitir reconexão automática enquanto a intenção original do jogador permanecer válida.

Exemplos:

- Recarregamento temporário do sublevel.
- Indisponibilidade momentânea da câmera.
- Transição de dimensão.
- Interrupção de tracking.

Não deverá ocorrer reconexão automática após:

- Desativação voluntária.
- Remoção do equipamento.
- Revogação de permissões.
- Destruição do RCU.
- Morte.
- Logout.

O logout encerrará todas as sessões. O vínculo persistente continuará disponível após o retorno do jogador.

# 15. Failsafe

## 15.1. Encerramento de pilotagem

Uma sessão deverá ser encerrada quando:

- O jogador desativar o controller.
- O jogador trocar de item.
- O controller deixar de estar disponível.
- O jogador morrer.
- O jogador desconectar.
- O RCU for destruído.
- O acesso for revogado.
- A sessão expirar.
- O destino ficar indisponível.

## 15.2. Limpeza de inputs

Quando uma sessão for encerrada, os sinais ativos originados por ela deverão ser removidos imediatamente após a detecção pelo servidor.

Em caso de perda abrupta da conexão, deverá existir um mecanismo de timeout.

A limpeza não deverá remover sinais provenientes de:

- Outros controllers ativos.
- Outros jogadores.
- Redstone Links convencionais.
- Sistemas autônomos de redstone.

O objetivo é remover a contribuição da sessão encerrada, preservando o comportamento dos demais transmissores.

## 15.3. Destruição de câmera

Caso a câmera selecionada seja destruída:

- A sessão de pilotagem continuará funcionando.
- O sistema poderá selecionar outra câmera disponível.
- Caso nenhuma câmera esteja disponível, a perspectiva original deverá ser restaurada.

## 15.4. Destruição de RCU

Caso o RCU seja destruído:

- A extensão remota de alcance será encerrada.
- As sessões FPV vinculadas serão encerradas.
- Os sinais associados serão removidos.
- O carregamento adicional será liberado.

# 16. Permissões

## 16.1. Modos de acesso

| Modo | Comportamento |
|---|---|
| Public | Qualquer jogador autorizado pelas proteções externas pode estabelecer vínculos |
| Private | Somente o proprietário pode acessar |
| Shared | Proprietário e jogadores explicitamente autorizados podem acessar |

O modo inicial proposto é Public.

O jogador responsável pela instalação do RCU deverá ser registrado como proprietário.

## 16.2. Validação

As permissões deverão ser verificadas no servidor durante:

- Pairing.
- Abertura de sessão.
- Reconexão.
- Solicitação de câmera.
- Alteração de configuração.
- Revogação de acesso.

Revogar uma permissão deverá encerrar as sessões afetadas.

O cliente não deverá possuir autoridade para conceder a si próprio acesso remoto.

## 16.3. FTB Chunks

Quando FTB Chunks estiver disponível, o addon deverá respeitar suas políticas de proteção territorial.

A integração deverá considerar:

- Permissões de interação.
- Propriedade.
- Alianças e equipes.
- Restrições de carregamento.
- Claims atravessados pela contraption.

O force loading remoto não deverá ser utilizado para contornar restrições administrativas.

# 17. Configurações administrativas

O servidor deverá disponibilizar configurações para:

- Habilitar ou desabilitar o carregamento remoto.
- Limitar contraptions carregadas por jogador.
- Limitar contraptions carregadas globalmente.
- Configurar o raio de simulação.
- Configurar a distância de visualização FPV.
- Configurar antecipação de carregamento.
- Permitir ou impedir geração de novos chunks.
- Definir timeouts de sessão.
- Configurar o grace period.
- Limitar sessões FPV simultâneas.
- Habilitar logs de diagnóstico.

O alcance remoto não é uma propriedade inerente ao RCU: vem da antena instalada num slot dedicado do RCU. Há quatro tiers (512, 2048 e 4096 blocos, e ilimitado entre dimensões, valores padrão da config do servidor), e cada tier se faz a partir do anterior. Sem antena, vale só o alcance nativo do Create. O mesmo alcance limita a pilotagem estendida e o FPV, com zona de degradação perto do limite e soltura dos inputs ao sair dele. Decisões em [PROPOSTA-ALCANCE-E-CONTROLE.md](PROPOSTA-ALCANCE-E-CONTROLE.md), seção 4.1.

# 18. Arquitetura modular proposta

A estrutura interna deverá separar responsabilidades em módulos independentes.

```text
remoteaeronautics/
├── registry/
│   ├── blocks/
│   ├── items/
│   └── components/
├── rcu/
│   ├── identity/
│   ├── persistence/
│   └── discovery/
├── control/
│   ├── session/
│   ├── routing/
│   └── adapter/
│       ├── create/
│       └── tweakedcontrollers/
├── sublevel/
│   ├── tracking/
│   ├── lifecycle/
│   └── loading/
├── fpv/
│   ├── camera/
│   ├── session/
│   └── tracking/
├── client/
│   ├── rendering/
│   ├── camera/
│   ├── audio/
│   ├── input/
│   └── hud/
├── network/
├── permissions/
├── integration/
│   ├── curios/
│   └── ftbchunks/
├── config/
└── diagnostics/
```

## 18.1. Serviços principais

| Serviço | Responsabilidade |
|---|---|
| RcuRegistry | Localização e identidade persistente |
| PilotSessionManager | Ciclo de vida da pilotagem |
| FpvSessionManager | Ciclo de vida da observação |
| RemoteControlAdapter | Integração com controllers |
| RemoteSignalRouter | Contextualização dos sinais existentes |
| SublevelLifecycleTracker | Assembly, split, merge e disassembly |
| SublevelLoadingManager | Tickets e referências de carregamento |
| RemoteWorldTracker | Sincronização do ambiente remoto |
| CameraPoseProvider | Transformação espacial da câmera |
| FpvRenderController | Gerenciamento de perspectiva |
| PermissionService | Autorização |

Os nomes e a organização são propostas arquiteturais e poderão ser ajustados após o discovery.

# 19. Discovery técnico obrigatório

Antes da implementação definitiva, deverão ser inspecionados os códigos-fonte ou JARs das versões selecionadas das dependências.

## 19.1. Create

Investigar:

- LinkedControllerClientHandler.
- LinkedControllerServerHandler.
- RedstoneLinkNetworkHandler.
- IRedstoneLinkable.
- LinkBehaviour.
- Pacotes de ativação e desativação.
- Registro e remoção de transmissores.
- Resolução de frequências.
- Validação de alcance.
- Isolamento de redes por dimensão.

Identificar como estender o alcance exclusivamente para receptores da estrutura de destino (o sublevel do RCU e os conectados a ele), preservando a rede original.

Não implementar um bypass global de distância.

## 19.2. Tweaked Controllers

Investigar:

- Ciclo de vida do controller.
- Captura de inputs.
- Comunicação cliente-servidor.
- Representação de sinais analógicos.
- Integração com a rede original do Create.
- Pontos de extensão disponíveis.

Determinar se é possível compartilhar a integração com Create ou se será necessário um adaptador específico.

## 19.3. Sable

Investigar:

- Identidade persistente de sublevels.
- Transformações locais e globais.
- Transformações interpoladas de renderização.
- Assembly e disassembly.
- Split e merge.
- Tracking de sublevels.
- APIs de carregamento.
- Armazenamento de estruturas descarregadas.
- Carregamento de estruturas em alta velocidade.
- Sincronização física para observadores remotos.

Priorizar APIs públicas e utilizar mixins somente quando não existir um mecanismo de extensão adequado.

## 19.4. Renderização e streaming remoto

Investigar:

- Minecraft Camera.
- GameRenderer.
- LevelRenderer.
- Gerenciamento de ClientLevel.
- ClientChunkCache.
- Chunk tracking.
- Entity tracking.
- Audio listener.
- Renderização e tracking do Sable.

Utilizar implementações existentes, como os sistemas de câmera do SecurityCraft, como referências técnicas.

Determinar a viabilidade de manter simultaneamente o contexto físico e o contexto visual remoto, inclusive entre dimensões.

## 19.5. Resultado esperado do discovery

Produzir um relatório técnico contendo:

- Versões exatas selecionadas.
- APIs públicas disponíveis.
- Classes e métodos relevantes.
- Mixins necessários.
- Riscos de compatibilidade.
- Estratégia de integração por dependência.
- Alternativas para limitações encontradas.
- Resultados das provas de conceito.

Nenhuma limitação técnica deverá resultar em alteração silenciosa dos requisitos de produto.

# 20. Provas de conceito

## POC 01 — Remote Signal Routing

Validar:

- Linked Controller original.
- Alcance por tier de antena, e sem antena.
- Isolamento de receptores por sublevel.
- Preservação do comportamento local.
- Comunicação entre dimensões.
- Limpeza de sinais.

## POC 02 — Dynamic Sublevel Loading

Validar:

- Carregamento de estruturas descarregadas.
- Persistência durante movimento.
- Travessia de fronteiras de chunks.
- Geração de terreno inédito.
- Comportamento em alta velocidade.
- Liberação de tickets.

## POC 03 — Remote World Streaming

Validar:

- Visualização de uma região distante.
- Manutenção da posição física do jogador.
- Atualização simultânea dos chunks do jogador.
- Tracking de entidades.
- Visualização entre dimensões.

## POC 04 — Sable Camera

Validar:

- Posição local da câmera.
- Conversão para posição global.
- Rotação tridimensional.
- Interpolação.
- Compatibilidade com movimento físico.
- Áudio remoto.

## POC 05 — Integrated Session

Validar um veículo funcional controlado e observado remotamente.

A prova deverá incluir uma viagem para além da render distance original do jogador e a travessia de múltiplas fronteiras de chunks.

## POC 06 — Tweaked Controllers

Validar inputs digitais e analógicos, incluindo utilização com gamepad.

# 21. Roadmap de implementação

O detalhamento de tarefas, dependências, critérios de saída e decisões por fase está no [Plano de implementação](PLANO-IMPLEMENTACAO.md).

| Fase | Entrega |
|---|---|
| 0 | Discovery e provas de conceito |
| 1 | Registro, persistência e identidade do RCU |
| 2 | Pairing e permissões |
| 3 | Integração com Linked Controller |
| 4 | Carregamento dinâmico de sublevels |
| 5 | Streaming remoto e câmera virtual |
| 6 | FPV Goggles e gerenciamento de sessões |
| 7 | Múltiplas câmeras, áudio e HUD |
| 8 | Tweaked Controllers, Curios e FTB Chunks |
| 9 | Failsafe, lifecycle e edge cases |
| 10 | Profiling, compatibilidade e testes |
| 11 | Assets, receitas e preparação de release |

A ordem poderá ser ajustada após o discovery, especialmente em relação ao streaming remoto.

# 22. Critérios de aceitação

A primeira versão será considerada funcional quando:

- Um jogador conseguir vincular um Linked Controller a um RCU.
- O controller funcionar normalmente antes e depois da sessão remota.
- Uma contraption puder ser controlada além da distância original do Create.
- Somente os receptores do destino receberem o alcance estendido.
- Uma contraption puder gerar terreno durante operação remota.
- O jogador puder controlar uma contraption em outra dimensão.
- Uma câmera acompanhar integralmente a transformação física do sublevel.
- O jogador puder observar a câmera sem mover sua entidade física.
- O áudio ambiental acompanhar a câmera.
- O ambiente físico do jogador continuar sendo atualizado.
- O jogador puder alternar entre múltiplas câmeras.
- Múltiplos jogadores puderem utilizar a mesma instalação.
- A perda de conexão remover corretamente a contribuição dos inputs afetados.
- O RCU fornecer um sinal de conectividade.
- Sessões encerradas não deixarem tickets abandonados.
- Uma instalação sem sessões retornar ao carregamento normal.
- Os vínculos sobreviverem à reinicialização do servidor.
- Tweaked Controllers funcionar preservando seus inputs originais.
- Curios e FTB Chunks integrarem corretamente quando instalados.
- O addon funcionar em servidor dedicado.
- A ausência de dependências opcionais não causar crashes.

# 23. Estratégia de testes

## Testes unitários

- Gerenciamento de sessões.
- Permissões.
- Resolução de identidade.
- Deduplicação de tickets.
- Timeout.
- Limites administrativos.
- Transformações espaciais.
- Persistência.

## Testes de integração

- Redes de redstone com frequências idênticas.
- Comunicação entre dimensões.
- Múltiplos controllers simultâneos.
- Múltiplos observadores.
- Assembly e disassembly.
- Split e merge.
- Logout e reconexão.
- Destruição de componentes.
- Reinicialização do servidor.
- Compatibilidade com mods opcionais.

## Testes de performance

- Veículo isolado.
- Múltiplos veículos simultâneos.
- Veículos de alta velocidade.
- Geração de chunks inéditos.
- Grandes estruturas físicas.
- Múltiplos observadores remotos.
- Streaming entre dimensões.
- Sessões prolongadas.
- Ciclos repetidos de entrada e saída do FPV.

Métricas:

- MSPT.
- TPS.
- FPS.
- Latência de inputs.
- Consumo de memória.
- Volume de tráfego.
- Quantidade de chunks carregados.
- Quantidade de tickets ativos.
- Tempo de liberação de recursos.

# 24. Fora do escopo

Não serão implementados inicialmente:

- Controllers proprietários.
- Sistemas próprios de frequências.
- Transmissão convencional de vídeo.
- Gimbals.
- Câmeras controladas pelo mouse.
- Zoom dinâmico.
- Estabilização de horizonte.
- Piloto automático.
- Retorno automático à base.
- Navegação por waypoints.
- Sistemas de combustível.
- Sistemas energéticos.
- Simulação de interferência de rádio.
- Nomes customizados de veículos e câmeras.
- Monitores físicos.
- Gravação de vídeo.
- Integração com ComputerCraft.
- Chunk loading autônomo permanente.

# 25. Decisões pendentes

As seguintes decisões deverão ser refinadas antes da implementação definitiva:

1. Política de force loading quando o proprietário estiver offline, mas um usuário autorizado estiver conectado.
2. Possibilidade de iniciar uma sessão exclusivamente FPV em uma contraption previamente descarregada.
3. Existência de uma configuração de carregamento individual no RCU, considerando que sessões ativas já solicitam carregamento automaticamente.
4. Descoberta e associação de câmeras em estruturas estáticas.
5. Escopo dos Redstone Links remotos em instalações estáticas.
6. Preservação ou redirecionamento de vínculos após merge de RCUs.
7. Interface de configuração das permissões.
8. Limites definitivos de carregamento após profiling.
9. Receitas de crafting e progressão.
10. Identidade visual dos blocos, itens e HUD.

Essas decisões não deverão impedir a execução do discovery e das provas de conceito iniciais.
