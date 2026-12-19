# Lacunas honestas da publicação

- Jars fabric.21, fabric.22 e fabric.23 não foram encontrados localmente.
- 33 versões não têm relatório nomeado; o CHANGELOG traz só metadados do jar nelas.
- O conector GitHub usado nesta publicação envia somente arquivos UTF-8 e não cria Releases nem anexa jars/binários. Por isso os 95 jars encontrados e os 231 assets binários PNG/OGG ainda não estão neste repositório; hashes e inventário estão em `docs/inventario-jars.csv`.
- Tags/releases por versão ainda precisam ser criadas quando houver acesso de escrita a releases/assets.
- Build de clone limpo ainda não é reproduzível: falta Gradle Wrapper e dependência GeckoLib declarada no build.gradle.
- Licença ainda não definida pelo Davi; sem arquivo LICENSE, valem os direitos autorais padrão.
