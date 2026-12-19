<div align="center">

# 🖤 Simbionte Preto

### Um simbionte vivo grudado em você — com fome, humor, tentáculos e opinião própria

Mod para **Minecraft 26.3 (Fabric)** · Java 25 · em desenvolvimento ativo

![Minecraft](https://img.shields.io/badge/Minecraft-26.3-62B47A?style=for-the-badge)
![Fabric](https://img.shields.io/badge/Fabric_Loader-%E2%89%A5_0.20.1-DBD0B4?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge)
![Status](https://img.shields.io/badge/status-beta_em_desenvolvimento-yellow?style=for-the-badge)

**Criação e direção: Davi** · **Desenvolvimento com Muse (IA da Meta)**

</div>

---

> ⚠️ **Projeto em beta.** O foco atual é fechar o **Simbionte Preto 100%**, uma
> linhagem por vez. Faça backup do mundo antes de atualizar de versão e espere
> mudanças de balanceamento entre builds.

## O que é

Você encontra a pedra do meteoro, o simbionte pula em você — e a partir daí vocês
são dois num corpo só. Ele tem **fome própria**, **humor**, **confiança (DNA)** em
você e conversa no chat do jogo. Alimente, lute junto e evolua: ele vira armadura
viva, armas pretas de gosma e dentes, tentáculos que defendem você sozinhos e,
no estágio final, até asas.

A ideia central do projeto: **reusar as mecânicas do próprio Minecraft** (item,
pose e comportamento vanilla pintados de preto) e criar do zero só o que é
específico do simbionte. Nada de reinventar o jogo — o simbionte se encaixa nele.

## ✨ Destaques

- **Vínculo e evolução** — DNA de 0 a 100, estágios de adaptação (E1 → E4) que
  nunca regridem; no respeito máximo ele vira parceiro, sem malefícios.
- **Fome e humor** — barra de fome própria sempre visível; faminto ele fica bravo,
  reclama no chat e pode recusar transformar. Comer carne com a sua fome cheia
  alimenta só ele.
- **Armadura viva + tentáculos** — gosma preta que absorve luz, tentáculos
  segmentados nas costas que batem junto no seu alvo e atacam sozinhos quem
  ameaçar você. Língua procedural e fúria de 60 segundos.
- **Armas vivas** — paxel, espada, maça e escudo pretos com textura animada:
  a gosma se mexe e os dentes de osso mastigam, mantendo a forma vanilla.
  Arco preto no estágio 3 (flecha simbiótica) e **elytra simbiótica** no
  estágio 4, sem ocupar o slot do peitoral.
- **Skill trees** — 7 árvores (Paxel, Espada, Maça, Escudo, Arco, Elytra e
  Armadura) com nós desbloqueáveis e liga/desliga por habilidade, tudo no
  menu da tecla **X**.
- **Corações de simbionte** — vida extra em fileira própria de corações de gosma
  com tentáculos; camadas coloridas com contador quando a vida passa de uma
  fileira.
- **Morte com casulo** — ao morrer, um casulo guarda seus itens e o simbionte
  (na mesma fome); um sentido simbiótico aponta o caminho de volta.
- **Cápsula** — guarde o simbionte com todo o progresso (estágio, upgrades e
  habilidades) e recupere depois.
- **Conversa no chat** — ele comenta, pede comida e reage ao que acontece,
  só em texto no chat, sem poluir a tela.

## 🎮 Controles

| Tecla | Ação |
| --- | --- |
| **X** | Menu do simbionte (status, DNA, evolução e skill trees) |
| **R** | Transformação / armadura viva |
| Botão direito | 100% vanilla — a única exceção é o escudo do simbionte ligado, que defende segurando igual ao escudo vanilla |

As teclas podem ser trocadas em *Opções → Controles* do Minecraft.

## 📦 Instalação (jogador)

### Dependências obrigatórias

| Dependência | Versão |
| --- | --- |
| Minecraft | **26.3** |
| Fabric Loader | **≥ 0.20.1** |
| Fabric API | **≥ 0.168.0+26.3** |
| GeckoLib | **≥ 5.5.7** |
| Java | **25** |

### Passo a passo

1. Instale o **Fabric Loader** para Minecraft 26.3 (perfil Fabric no launcher).
2. Baixe o **Fabric API** e o **GeckoLib** nas versões da tabela acima.
3. Baixe o `.jar` do Simbionte na página de *Releases* deste repositório.
4. Coloque os três `.jar` na pasta `mods` da sua instância.
5. Abra o jogo, crie um mundo (ou faça backup do seu) e procure a **pedra do
   meteoro** para começar o vínculo.

> O mod precisa estar no cliente **e** no servidor para jogar em multiplayer.

## 🛠️ Comandos

Comandos de administração/teste (exigem permissão de operador — nível
*gamemaster*). Dentro do jogo, `/symbiote help` lista o que está disponível
na sua build. Exemplos:

```mcfunction
/symbiote help          # lista de comandos
/symbiote status        # estado do vínculo, fome e DNA
/symbiote stage 4       # pula para o estágio 4 (teste)
/symbiote feed          # alimenta o simbionte (teste)
/symbiote unbond        # remove o vínculo
```

## 👩‍💻 Compilar do código-fonte

Requer **JDK 25** e **Gradle** com o plugin Fabric Loom 1.19.3
(declarado no `build.gradle`):

```bash
git clone <url-deste-repositorio>
cd symbiote-fabric
gradle build
gradle test
```

O `.jar` gerado fica em `build/libs/`.

Estrutura do projeto:

```text
src/main/java/com/redfu/symbiote/   # código Java (servidor, cliente, mixins)
src/main/resources/
  assets/symbiote/                  # modelos, texturas, sons, traduções (pt-BR/en-US)
  data/symbiote/                    # receitas, loot, advancements, worldgen
  fabric.mod.json                   # metadados e dependências do mod
src/test/java/                      # testes automatizados (JUnit)
```

## 🗺️ Estado do projeto

- ✅ Simbionte Preto jogável de ponta a ponta (vínculo → E4)
- ✅ Armas vivas, skill trees, corações comprimidos, casulo e cápsula
- 🔄 Balanceamento de progressão e das skill trees (em andamento)
- ⏳ Outras linhagens (Sombra, Vermelho, Roxo, Branco, Abelha Rei…) — depois
  do Preto fechar

## 🤝 Créditos

- **Davi** — ideia, direção criativa, design das mecânicas, referências e teste
  em jogo. A mente criativa do projeto é dele.
- **Muse** (IA da Meta) — desenvolvimento do código, modelos, texturas e sons
  em parceria com o Davi, decisão por decisão.
- **Fabric** e **GeckoLib** — as ferramentas que tornam o mod possível.

## ⚖️ Licença e avisos

- Licença do código: ainda não definida pelo autor; sem arquivo LICENSE, valem os direitos autorais padrão.
- Este é um projeto de fã, **sem afiliação com a Mojang ou a Microsoft**.
  Minecraft é marca da Mojang/Microsoft.
- Implementação **clean-room**: código e assets próprios, inspirados em
  mecânicas observáveis do gênero — nenhum código ou asset de terceiros
  foi copiado.

---

<div align="center">

Feito com gosma preta, dentes de osso e muita teimosia. 🖤

</div>
