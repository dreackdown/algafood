# AlgaFood API

API REST de delivery de comida: restaurantes publicam produtos, clientes fazem pedidos e os pedidos seguem um ciclo de vida controlado. Nasceu no curso Especialista Spring REST (ESR) da AlgaWorks e inclui segurança com OAuth2 e JWT, HATEOAS, documentação OpenAPI, upload de fotos, envio de e-mails, relatórios em PDF, eventos de domínio e migrações com Flyway.

## Tecnologias

- Java 25 (LTS) e Spring Boot 4.2
- Spring Security 7 (Authorization Server e Resource Server)
- MySQL 8 com Flyway, e Redis para as sessões
- JasperReports, AWS SDK v2 (S3) e nginx

## Pré-requisitos

- JDK 25, com `JAVA_HOME` apontando para ele
- Docker com Docker Compose
- Portas 80 e 13306 livres

O Maven não precisa ser instalado: use o `./mvnw` do projeto. No Windows, rode os comandos no Git Bash.

## Subir o ambiente completo

1. Crie o arquivo de configuração local. Ele é ignorado pelo Git e nunca deve ser commitado.

   ```bash
   cp .env.example .env
   ```

2. Gere a sua chave de assinatura dos tokens. O `keytool` vem com o JDK e pede para você criar uma senha.

   ```bash
   keytool -genkeypair -alias algafood -keyalg RSA -keysize 2048 -validity 3650 \
     -dname "CN=algafood" -storetype PKCS12 -keystore algafood.p12
   ```

3. Preencha o `.env`:

   | Variável | Valor |
   | --- | --- |
   | `ALGAFOOD_JWT_KEYSTORE_JKS_LOCATION` | `base64:` seguido da saída de `base64 < algafood.p12 \| tr -d '\n'`, tudo em uma linha |
   | `ALGAFOOD_JWT_KEYSTORE_PASSWORD` | A senha criada no passo 2 |
   | `ALGAFOOD_BACKEND_CLIENT_SECRET` e `ALGAFOOD_WEB_CLIENT_SECRET` | Os segredos dos clientes OAuth2 de desenvolvimento, listados em [`agent_docs/security.md`](agent_docs/security.md). Valem só para uso local |

   As outras variáveis já vêm prontas.

4. Gere o jar e suba os contêineres. A imagem copia o jar pronto, então repita os dois comandos depois de mudar o código.

   ```bash
   ./mvnw clean package -DskipTests
   docker compose up -d --build
   ```

5. Quando a aplicação terminar de subir, a tela de login abre em <http://localhost/login>. Para acompanhar:

   ```bash
   docker compose logs -f algafood-api
   ```

O banco já vem com dados de exemplo, recriados **a cada início** da aplicação no perfil `development`: o que você cadastrar se perde ao reiniciar. Os usuários estão em `src/main/resources/db/testdata/afterMigrate.sql`, todos com a senha de teste usada no curso.

Para parar e apagar tudo, inclusive o banco:

```bash
docker compose down -v
```

## Rodar só a aplicação fora do Docker

É a melhor opção para desenvolver e para usar o Swagger UI. Com o `.env` preenchido:

```bash
docker compose up -d algafood-mysql
DB_HOST=localhost:13306 ./mvnw spring-boot:run -Dspring-boot.run.profiles=development
```

O Swagger UI fica em <http://127.0.0.1:8080/swagger-ui.html>. Use `127.0.0.1`, e não `localhost`: é o endereço cadastrado para o login OAuth2.

## Testes

Os testes de integração **apagam o banco `algafood_test`** e esperam estes serviços locais:

```bash
docker run -d --name algafood-test-mysql -e MYSQL_ALLOW_EMPTY_PASSWORD=yes -p 127.0.0.1:3306:3306 mysql:8.0
docker run -d --name algafood-test-redis -p 127.0.0.1:6379:6379 redis:7-alpine
docker run -d --name algafood-test-s3 -p 127.0.0.1:9090:9090 adobe/s3mock:5.2.3
```

```bash
./mvnw test          # testes unitários
./mvnw clean verify  # unitários e de integração
```

## Antes de ir para produção

Este repositório ainda não está pronto para um deploy. As pendências de segurança estão em [`agent_docs/security.md`](agent_docs/security.md).
