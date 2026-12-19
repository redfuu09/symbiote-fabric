# Auditoria de publicação no GitHub — symbiote-fabric (2026-12-19)

Executando davi_mods + git_workflow_and_versioning + self-improving-agent.

**Veredito: NÃO publicar ainda.** Nenhum segredo encontrado e o fonte é pequeno,
mas há 5 bloqueadores de arrumação (licença, `.gitignore`, versão desencontrada,
build não reproduzível de clone limpo e fonte atual não commitado). Nada foi
publicado, nenhum remote foi criado e nenhum arquivo do fonte foi alterado —
esta auditoria só leu o disco e escreveu esta pasta.

## O que é "o fonte atual" (escopo auditado)

A pasta de trabalho inteira tem **23.093 arquivos / 6,53 GiB** (sem `.git`):
referências baixadas, `.bbmodel` de até 125 MiB, vídeos, prints e centenas de
pastas de experimento. Isso **não** é o repositório — e o `.gitignore` atual já
faz a coisa certa: whitelist (`/*` + liberações) deixando só o fonte entrar.

Conjunto publicável auditado = `src/**` + `build.gradle` + `settings.gradle` +
`gradle.properties` + `.gitignore` + `README.md` (raiz):

| Tipo | Arquivos | Tamanho |
| --- | ---: | ---: |
| Texto (`.java` 62, `.json` 86, `.mcmeta` 15, build/config, README) | 168 | 5.465 KiB |
| Binário (`.png` 188, `.ogg` 43) | 231 | 1.566 KiB |
| **Total** | **399** | **7.200.567 bytes (~6,9 MiB)** |

- Java: 62 arquivos, 13.187 linhas (inclui testes JUnit em `src/test`).
- Traduções: `pt_br.json` e `en_us.json`, 774 chaves cada.
- Sons: 43 `.ogg`, 18 eventos em `sounds.json`.
- Todos os 101 JSON/`.mcmeta` são válidos (parse conferido).
- Maior arquivo: `geckolib/animations/simbionte.animation.json`, 3.926 KiB —
  único acima de 1 MiB. **Nenhum** arquivo perto do aviso de 50 MiB do GitHub;
  Git LFS não é necessário para o fonte.
- 8 grupos de arquivos duplicados byte a byte (ex.: `meteoro_pedra_v004.png` =
  `capsula_simbionte_v004.png`; alguns `.mcmeta` e loot tables idênticos).
  Não bloqueia; limpar se quiser.

## 🔐 Segredos e dados pessoais — limpo no conjunto publicável

Varredura por padrão em todo o texto de `src/`, `tasks/`,
`etapa1-fundacao-2026-12-17/` e arquivos de build (só local do achado foi
registrado, nenhum valor):

| Padrão | Achados |
| --- | ---: |
| Token GitHub (`ghp_…`, `github_pat_…`) | 0 |
| Chave AWS / chave privada PEM/OpenSSH | 0 |
| `Bearer …`, `password/secret/api_key/token = "…"` | 0 |
| E-mail | 0 |
| Caminho pessoal Windows (`C:\Users\…`) ou `/home/…` | 0 |
| IP privado/Tailscale | 0 |
| URL externa | só `maven.fabricmc.net` (build) |
| Nome de arquivo suspeito (`.env`, `credential`, `.pem`, `.key`, `id_rsa`) | 0 |

Histórico Git existente: 2 commits, 309 caminhos já versionados, nenhum nome
suspeito, **sem remote configurado**. Ou seja: nada vazou e nada está publicado.

⚠️ O que a varredura **não** cobre: o conteúdo binário das 188 texturas/43 sons
(procedência — ver Licença) e os 6,53 GiB fora do whitelist, que continuam
proibidos de entrar (há `.rar` de referência de 287 MiB e vídeos lá dentro).

## ⛔ Bloqueadores antes de publicar

### 1. Licença declarada ≠ licença presente (decisão do Davi)
`fabric.mod.json` declara `"license": "MIT"`, mas **não existe arquivo
`LICENSE`** no projeto. Publicar assim deixa o código sem licença efetiva e
contradiz o metadado. Decisão do Davi: MIT mesmo (uso livre, inclusive
comercial, mantendo o aviso) ou algo mais fechado (ex.: ARR — todos os direitos
reservados, código visível mas sem permissão de reuso)? O README novo já aponta
para `LICENSE` sem presumir o texto.

### 2. `.gitignore` bloqueia justamente os arquivos de publicação
Confirmado com `git check-ignore`: `README.md`, `LICENSE`, `gradlew` e
`gradle/wrapper/*` caem no `/*` da whitelist. Antes do primeiro push, liberar:

```gitignore
!/README.md
!/LICENSE
!/gradlew
!/gradlew.bat
!/gradle/
!/gradle/**
```

E decidir se `tasks/` e `etapa1-fundacao-2026-12-17/` (hoje liberados, com
`todo.md` de 48 KB e índice do arquivo de 6 GB) vão para o público ou ficam só
locais. Recomendação: fora do repo público — é bastidor, não fonte.

### 3. Versão desencontrada em três lugares
- `fabric.mod.json`: `1.1.3-fabric.98`
- `gradle.properties` (`mod_version`): `1.1.3-fabric.87`
- Último commit: base fabric.67 (etapa 1, 2026-12-17)

Publicar assim gera jar com versão errada e histórico que não conta a história.
Alinhar a versão num lugar só (ideal: `gradle.properties` alimenta o
`fabric.mod.json` via `processResources`) antes do commit de publicação.

### 4. Build não reproduzível de um clone limpo
- **Sem Gradle Wrapper** (`gradlew`/`gradle/wrapper` não existem): quem clonar
  precisa de Gradle instalado e na versão certa. Gerar o wrapper e versionar.
- **GeckoLib fora do `build.gradle`**: o código importa GeckoLib
  (`GeckoSymbiote`, `CapsuleRenderer`, `CocoonRenderer`, `VanillaPose`) e o
  `fabric.mod.json` exige `geckolib >=5.5.7` em runtime, mas não há
  dependência declarada — o build atual só funciona com os jars locais do
  ambiente manual. Adicionar repositório + dependência do GeckoLib 5.5.7.
- Sem isso, o passo "Compilar do código-fonte" do README falha para terceiros.

### 5. Fonte atual não commitado
`git status`: **145 entradas** (48 arquivos modificados, resto novo) desde a
base fabric.67. O que está no disco (fabric.98) não é o que está no Git.
Publicação exige commit(s) atômicos desse estado primeiro — e, pelo vocabulário
travado, ele está **compilado/validado estruturalmente**, com teste em jogo do
Davi pendente para as builds mais recentes. Não rotular release como estável.

## ⚠️ Atenção (não bloqueia, mas decidir)

- **Procedência dos assets**: o README antigo diz que os modelos 3D foram
  "fornecidos pelo usuário"; sons e texturas têm origens mistas ao longo do
  projeto (base vanilla editada, referências). Antes de abrir o repo, o Davi
  confirma que os 231 binários podem ir a público sob a licença escolhida.
  Regra clean-room vigente: nada de asset/código do mod original (ARR) — a
  varredura não achou referência a ele no fonte, e o README novo declara a
  implementação clean-room e a não-afiliação com Mojang/Microsoft.
- **Nome**: "Symbiote" é genérico, mas o repo/README novos usam "Simbionte
  Preto" como identidade própria — bom para não confundir com o mod de
  referência. Autor no `fabric.mod.json` hoje é só `redfu (recriação
  clean-room)`; o crédito Davi + Muse está no README novo — alinhar os dois
  se o Davi quiser.
- **Sem ícone do mod**: `fabric.mod.json` não declara `icon`; a lista de mods
  no jogo e a página do GitHub ficam sem imagem. Adicionar
  `assets/symbiote/icon.png` + campo `icon` (e, se quiser, screenshots no
  README — hoje ele não tem nenhuma imagem do jogo).
- **README da raiz está desatualizado** (descreve seis linhagens, tecla F,
  Shift+scroll — removidos). O README novo desta pasta substitui; mover para a
  raiz só na hora de publicar, junto da liberação no `.gitignore`.

## Checklist de publicação (na ordem)

- [ ] Davi escolhe a licença → criar `LICENSE` coerente com o `fabric.mod.json`
- [ ] Davi confirma procedência dos assets binários
- [ ] Liberar `README.md`/`LICENSE`/`gradlew`/`gradle/**` no `.gitignore`;
      decidir `tasks/` e `etapa1-…/` (recomendado: fora)
- [ ] Alinhar versão (fabric.98 ou a vigente) num lugar só
- [ ] Declarar GeckoLib no `build.gradle` + gerar Gradle Wrapper;
      testar `gradle build` de clone limpo em pasta separada
- [ ] Mover o README novo para a raiz; adicionar ícone (e prints, se quiser)
- [ ] Commit atômico do fonte atual; tag da versão (ex.: `v1.1.3-fabric.98`)
- [ ] Só então criar o repositório no GitHub e dar push — com o sim do Davi

## Entregáveis desta auditoria

- `github-publicacao-2026-12-19/README.md` — README bonito em pt-BR, crédito
  Davi + Muse, instalação, dependências, comandos e build.
- `github-publicacao-2026-12-19/AUDITORIA-publicacao.md` — este arquivo.

Nada publicado, nenhum remote criado, fonte intocado.

## Self-improving (lição capturada, sem promover regra)

Padrão que se repetiu: o ambiente manual de build (jars locais) esconde
dependência não declarada (GeckoLib) e versão desencontrada — só aparece quando
alguém de fora tenta compilar. Candidata a trava futura, com aprovação do Davi:
"antes de qualquer publicação/release, build de clone limpo em pasta separada".
