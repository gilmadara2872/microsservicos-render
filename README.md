# Microsserviços em Java com Render

Sistema de loja com dois microsserviços Spring Boot, cada um com seu próprio banco H2 em memória (regra de microsserviços: banco por serviço).

- `catalogo-service` (porta 8081 local): produtos e preços.
- `pedido-service` (porta 8082 local): registra pedidos e consulta o catálogo por HTTP.

## Perfil do projeto

Este é um projeto acadêmico/portfólio para demonstração, não um sistema de produção.

- No plano Free, cada serviço dorme após 15 minutos sem tráfego e acorda em ~1 minuto. Neste ambiente, o catálogo levou ~39s e o pedido ~69s para responder no primeiro acesso.
- Dois serviços 24/7 consomem ~1440h/mês; o Free tem 750h compartilhadas. Manter os dois acordados sempre esgota a cota em ~15 dias e o Render suspende todos os Free até o mês seguinte.
- O H2 é em memória: produtos 1-3 são re-seedados, mas pedidos somem em sleep/restart. A opção com Postgres está em "Persistência opcional".
- Para uma demo, rode `./scripts/warm.sh` antes de mostrar. Para uso real, use Postgres e/ou plano pago.

## Links em produção

| Serviço | URL |
|---|---|
| Catálogo | https://catalogo-service-z4j4.onrender.com |
| Pedidos | https://pedido-service-td0l.onrender.com |
| Repositório | https://github.com/gilmadara2872/microsservicos-render |

Ambos hospedados no Render, plano Free, região Oregon. O branch `main` contém o código atual; confira o SHA do último deploy no dashboard. Os serviços free dormem após 15 minutos sem acesso; a primeira requisição pode levar cerca de 1 minuto para acordar.

> Status verificado em 20/12/2026: o primeiro acesso pode retornar 502 durante o wake-up; depois de ~40-70s as URLs voltaram 200 e um POST válido retornou 200 com total 240.00. Rode `./scripts/warm.sh` antes de testar.

## Arquitetura

```
[Cliente / curl]
      |
      +--> catalogo-service --> H2 em memoria (produtos)
      |       GET /produtos
      |       GET /produtos/{id}
      |       POST /produtos
      |
      +--> pedido-service --> H2 em memoria (pedidos)
              POST /pedidos  --consultar o catalogo via HTTP--> catalogo-service
              GET /pedidos
```

O `pedido-service` guarda apenas o `produtoId`, não os dados do produto. Para criar um pedido, ele consulta o catálogo, obtém o preço e calcula `total = preco x quantidade`. Assim, cada serviço continua dono dos próprios dados (banco por serviço).

## Tecnologias

- Java 21
- Spring Boot 4.1.4 (Spring Web, Spring Data JPA, Actuator, Validation)
- Maven 3.9+
- H2 em memória (padrão) ou PostgreSQL (perfil `postgres`, opcional)
- Docker multi-etapa (build com Maven, imagem final com JRE)
- Git/GitHub
- Render (Web Services Docker, plano Free)

## Estrutura

```
microsservicos-render/
├── README.md
├── .gitignore
├── scripts/
│   ├── warm.sh
│   ├── smoke.sh
│   └── deploy.sh
├── catalogo-service/
│   ├── Dockerfile
│   ├── .dockerignore
│   ├── pom.xml
│   └── src/main/
│       ├── java/br/edu/faculdade/catalogo/
│       │   ├── CatalogoServiceApplication.java
│       │   ├── Produto.java
│       │   ├── ProdutoRepository.java
│       │   └── ProdutoController.java
│       └── resources/
│           ├── application.properties
│           └── application-postgres.properties
└── pedido-service/
    ├── Dockerfile
    ├── .dockerignore
    ├── pom.xml
    └── src/main/
        ├── java/br/edu/faculdade/pedido/
        │   ├── PedidoServiceApplication.java
        │   ├── Pedido.java
        │   ├── PedidoRepository.java
        │   ├── PedidoRequest.java
        │   ├── ProdutoDTO.java
        │   ├── PedidoController.java
        │   └── ApiExceptionHandler.java
        ├── resources/
        │   ├── application.properties
        │   └── application-postgres.properties
        └── test/java/br/edu/faculdade/pedido/
            └── PedidoControllerTest.java
```

## Rodar localmente

Requisitos: JDK 21+ e Maven 3.9+.

Terminal 1:

```bash
cd catalogo-service
mvn spring-boot:run
```

Terminal 2:

```bash
cd pedido-service
mvn spring-boot:run
```

Por padrão, o catálogo roda em `8081` e os pedidos em `8082`. O `pedido-service` usa `catalogo.url=http://localhost:8081` no `application.properties`.

### Com Docker

Em um rede Docker compartilhada, para o pedido encontrar o catálogo pelo nome do contêiner:

```bash
docker network create micro

cd catalogo-service
docker build -t catalogo-service .
docker run -d --name catalogo --network micro -p 8081:8081 -e PORT=8081 catalogo-service

cd ../pedido-service
docker build -t pedido-service .
docker run -d --name pedido --network micro -p 8082:8082 -e PORT=8082 \
  -e CATALOGO_URL=http://catalogo:8081 pedido-service
```

O `Dockerfile` usa build multi-etapa: Maven compila o jar na primeira etapa e a imagem final tem apenas o JRE. O `JAVA_TOOL_OPTIONS` limita o heap para 192 MB, dentro do limite de 512 MB do plano Free.

### Com PostgreSQL (opcional)

```bash
cd catalogo-service
SPRING_PROFILES_ACTIVE=postgres \
JDBC_DATABASE_URL=jdbc:postgresql://localhost:5433/catalogo \
DB_USER=postgres DB_PASSWORD=postgres \
mvn spring-boot:run
```

No pedido-service, use o banco `pedido` e `CATALOGO_URL=http://localhost:8081`. O perfil `postgres` só ativa se você definir `SPRING_PROFILES_ACTIVE=postgres`; o padrão continua H2.

## API

### catalogo-service

| Método | Rota | Descrição | Sucesso |
|---|---|---|---|
| GET | `/actuator/health` | Health check | 200 |
| GET | `/produtos` | Lista todos os produtos | 200 |
| GET | `/produtos/{id}` | Busca um produto | 200 ou 404 |
| POST | `/produtos` | Cria um produto | 200 |

Exemplo de lista:

```bash
curl https://catalogo-service-z4j4.onrender.com/produtos
```

Resposta:

```json
[
  {"nome":"Notebook","preco":3500.00,"estoque":10,"id":1},
  {"nome":"Mouse","preco":80.00,"estoque":50,"id":2},
  {"nome":"Teclado","preco":150.00,"estoque":30,"id":3}
]
```

O id precisa ser numérico. Um id texto (por exemplo `/produtos/abc`) retorna 400. Um id inexistente retorna 404.

### pedido-service

| Método | Rota | Descrição | Sucesso |
|---|---|---|---|
| GET | `/actuator/health` | Health check | 200 |
| GET | `/pedidos` | Lista todos os pedidos | 200 |
| POST | `/pedidos` | Cria um pedido consultando o catálogo | 200 |

Body de `POST /pedidos`:

```json
{"produtoId": 2, "quantidade": 3}
```

Regras de validação:

- `produtoId` é obrigatório e não pode ser nulo.
- `quantidade` é obrigatória e deve ser maior que zero.
- Caso contrário, o serviço retorna `400 Bad Request`.
- Produto inexistente retorna `404 Not Found`.
- Catálogo indisponível retorna `503 Service Unavailable`.
- JSON malformado retorna `400 Bad Request`.

Exemplo:

```bash
curl -X POST https://pedido-service-td0l.onrender.com/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2,"quantidade":3}'
```

Resposta:

```json
{"produtoId":2,"quantidade":3,"total":240.0,"criadoEm":"2026-12-20T18:02:57.993893724","id":1}
```

O `total` é calculado pelo `pedido-service` a partir do preço retornado pelo catálogo (3 x 80 = 240).

Exemplos de erros:

```bash
# quantidade faltando -> 400
curl -i -X POST https://pedido-service-td0l.onrender.com/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2}'

# quantidade zero -> 400
curl -i -X POST https://pedido-service-td0l.onrender.com/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2,"quantidade":0}'

# produto inexistente -> 404
curl -i -X POST https://pedido-service-td0l.onrender.com/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":99,"quantidade":1}'
```

## Deploy no Render

Os dois serviços foram criados como Web Services Docker a partir deste repositório:

| Serviço | ID | Root Directory | Runtime | Plano | Health Check | URL |
|---|---|---|---|---|---|---|
| catalogo-service | `srv-dcjm30qfngtc73earmi0` | `catalogo-service` | Docker | Free | `/actuator/health` | https://catalogo-service-z4j4.onrender.com |
| pedido-service | `srv-dcjm32s0916s73bah1ug` | `pedido-service` | Docker | Free | `/actuator/health` | https://pedido-service-td0l.onrender.com |

No `pedido-service`, a variável de ambiente `CATALOGO_URL` aponta para a URL pública do catálogo, sem barra no final. O Spring converte `CATALOGO_URL` em `catalogo.url` automaticamente.

Para usar o perfil `postgres`, adicione `SPRING_PROFILES_ACTIVE=postgres`, `JDBC_DATABASE_URL`, `DB_USER` e `DB_PASSWORD` em cada serviço, apontando para os bancos `catalogo` e `pedido`. Veja "Persistência opcional com PostgreSQL". A imagem já inclui o driver PostgreSQL.

O build usa o `Dockerfile` de cada pasta (multi-etapa). A aplicação lê a porta da variável `PORT` do Render (`server.port=${PORT:8081}` ou `8082`); o Render entrega a porta `10000` em execução.

Atualizações:

```bash
git add .
git commit -m "mensagem"
git push
```

Se o build automático não disparar (os serviços foram criados por API/CLI e a integração automática não reagiu ao push), dispare um deploy manualmente:

```bash
render deploys create srv-dcjm32s0916s73bah1ug --commit <commit> --wait
render deploys create srv-dcjm30qfngtc73earmi0 --commit <commit> --wait
```

Para que o push dispare automaticamente, reconecte o repositório GitHub no serviço no dashboard e mantenha **Auto-Deploy** em Yes.

Depois do deploy, rode `./scripts/warm.sh` e `./scripts/smoke.sh`. As mudanças de código (handler, perfil Postgres, scripts) só valem depois que o Render terminar o deploy e a instância acordar. Se o auto-deploy não disparar, use o botão **Manual deploy** do serviço ou `render deploys create <service-id> --commit <sha> --wait`. Se estiver autenticado no Render CLI, `./scripts/deploy.sh` dispara os dois deploys no commit atual. Até essa implantação, as URLs podem continuar respondendo na versão anterior (por exemplo, 400 genérico na validação).

### Operação: acordar e testar

Antes de demonstrar, acorde na ordem certa:

```bash
./scripts/warm.sh
./scripts/smoke.sh
```

`warm.sh` espera o catálogo em `/produtos` e só depois o pedido em `/pedidos` (até 120s, com tentativas de 5s). `smoke.sh` roda 10 checagens: catálogo, lista de pedidos, POST válido, total, 400 de quantidade faltante/zero, 404 de produto inexistente e 400 de ID não numérico.

Se um `curl` isolado retornar 502 no primeiro toque, pode ser wake-up; espere e repita. Se o 503 aparecer, o catálogo provavelmente está dormindo/suspenso ou `CATALOGO_URL` está errada; acorde o catálogo primeiro.

### Persistência opcional com PostgreSQL

O padrão continua H2 em memória (rápido, sem dependências). Para que pedidos sobrevivam a restart/redeploy, ative o perfil `postgres` nos dois serviços e aponte cada um para seu banco:

```bash
# exemplo local com Docker
docker run -d --name micro-pg -e POSTGRES_PASSWORD=postgres -p 5433:5432 postgres:16
docker exec micro-pg psql -U postgres -c 'CREATE DATABASE catalogo;' -c 'CREATE DATABASE pedido;'
```

No Render: crie uma instância Postgres, crie os bancos `catalogo` e `pedido` (ou use dois bancos no mesmo instance) e configure, em cada serviço:

- `SPRING_PROFILES_ACTIVE=postgres`
- `JDBC_DATABASE_URL=jdbc:postgresql://<host>:<port>/<banco>`
- `DB_USER` e `DB_PASSWORD`

O código usa `ddl-auto=update`; o seed do catálogo roda só se a tabela estiver vazia, então restart não duplica produtos. O pedido-service persiste pedidos no PostgreSQL. O Render Postgres Free expira em 30 dias; para um projeto durável, use um banco externo ou plano pago e faça backup/export.

No Render, validei com uma instância Free `micro-pg2`, com os bancos `catalogo` e `pedido`, e as variáveis `SPRING_PROFILES_ACTIVE=postgres`, `JDBC_DATABASE_URL`, `DB_USER` e `DB_PASSWORD` nas duas envs (a senha fica só na variável de ambiente, no Git). Depois do deploy, um restart do pedido-service manteve os pedidos `1` e `2` na tabela `pedidos`.

Manter um banco por serviço é a regra; usar dois bancos no mesmo Postgres é aceitável para um portfólio, mas em produção prefira a separação/ política da instituição.

### Testes

- `cd pedido-service && mvn test`: 6 testes de controller/handler (200 com total, 400 com campo, 400 de JSON malformado, 503 com `Retry-After` para catálogo 500, 404 de produto e 503 direto para conexão recusada).
- `./scripts/smoke.sh`: 10 checagens contra os serviços acordados.
- `./scripts/warm.sh`: wake-up controlado.

### Limitações do Free

- O serviço dorme após 15 minutos sem tráfego e acorda em ~1 minuto na primeira requisição.
- 750 horas de instância gratuita por mês, compartilhadas entre os serviços. Dois serviços 24/7 consomem ~1440h/mês; é fácil esgotar e o Render suspende todos os Free até o mês seguinte. Não use monitores de ping externo para manter tudo acordado.
- 512 MB de RAM e menos de 1 CPU por serviço. O Dockerfile limita o heap do Java para 192 MB.
- 5 GB de banda e 500 minutos de build por mês.
- O H2 é em memória: os pedidos somem quando o serviço dorme, reinicia ou é redesenhado. Não há disco persistente no Free. Com o perfil Postgres, os pedidos ficam no banco.
- Os dois serviços ficam públicos, sem login. Não coloque dados sensíveis nem segredos neles.
- Se o cadastro pedir cartão, siga o fluxo oficial; o Free não é um teste de carga.

Para testar o 503 no Render: suspenda o catálogo (`Settings` → `Suspend Service`), faça um POST em `/pedidos` (deve voltar 503, geralmente imediato ou até ~5s) e use `Resume Service`. Com o catálogo dormindo, o pedido pode responder na hora; os 5s são só o teto do timeout de conexão.

## Testes realizados

| Ambiente | O que foi testado | Resultado |
|---|---|---|
| Docker local (antes da validação) | Fluxo principal, 404, 503 com catálogo parado e recuperação | 13/13 |
| Render (antes da correção) | 19 checagens, incluindo casos de erro | Encontrou 2 anomalias: quantidade nula/faltando retornava 500; quantidade 0 ou negativa era aceita (total 0 ou negativo) |
| Local (após correção) | Validação e fluxo principal | 10/10 |
| Render (após correção) | 20 checagens: catálogo, pedidos válidos, validações 400, produto inexistente 404 e lista final | 20/20 |
| Render (Postgres, f02bcd6) | 10/10 smoke, JSON malformado 400 com `{"error":"JSON malformado"}`, restart do pedido-service e leitura dos pedidos 1 e 2 no banco | ok |
| Local (unitário) | Controller/handler: 200 com total, 400 com campo, 400 de JSON malformado, 503 + Retry-After, 404 | 6/6 |
| Local (Postgres via Docker) | Pedido sobrevive a restart do pedido; restart do catálogo não duplica produtos | ok |
| Smoke final | 10 checagens contra serviços acordados | 10/10 |

A correção adicionou `spring-boot-starter-validation`, `@NotNull` e `@Positive` em `PedidoRequest`, `@Valid` no parâmetro do controller e um `@RestControllerAdvice` que devolve o campo inválido no 400 e 503 com `Retry-After` quando o catálogo está fora do ar/5xx. Com isso, quantidade faltante/nula/zero/negativa e produtoId nulo retornam 400 com mensagem, em vez de 500 ou aceitar valores inválidos.

No deploy corrigido, os Logs mostram apenas `WARN` de `MethodArgumentNotValidException` para as respostas 400 esperadas, sem `ERROR`/500. Os 500 antigos aparecem no log do deploy anterior (17:56), antes da correção.

Para reproduzir localmente com H2:

```bash
# catálogo
curl http://localhost:8081/produtos
curl -i http://localhost:8081/produtos/99

# pedidos validos
curl -X POST http://localhost:8082/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2,"quantidade":3}'

# validacoes
curl -i -X POST http://localhost:8082/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2}'
curl -i -X POST http://localhost:8082/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2,"quantidade":0}'
```

Para testar o 503 localmente, pare o `catalogo-service` e repita o POST; deve retornar 503 com `Retry-After: 60`. O `RestClient` tem timeout de conexão de 5 s e leitura de 60 s (o tempo de leitura permite que o catálogo acorde no Render). Com o catálogo parado, a conexão é recusada em poucos milissegundos e o pedido responde 503; se o pacote travar, o teto é ~5s.

## Correções em relação ao PDF

- O `Dtos.java` do PDF tinha duas classes `public` no mesmo arquivo, o Java não compila. Separado em `PedidoRequest.java` e `ProdutoDTO.java`.
- O `RestClient` sem timeout travava quando o catálogo caía. Adicionados timeout de conexão (5 s) e leitura (60 s).
- Faltava validação de entrada: quantidade nula/faltando gerava 500 e quantidade 0/negativa era aceita. Adicionada validação com Bean Validation, retornando 400.
- O 400 de validação voltava genérico e o 503 não informava quando tentar de novo. Adicionado `@RestControllerAdvice`: 400 com campo/mensagem e 503 com `Retry-After: 60` para catálogo fora do ar/5xx.
- JSON malformado agora também volta 400 com `{"error":"JSON malformado"}` em vez do corpo genérico do Spring.
- Adicionado perfil `postgres` nos dois serviços, seed do catálogo protegido contra duplicação em restart, scripts `warm.sh`/`smoke.sh` e testes de controller/handler.
- Corrigidos detalhes do Dockerfile (`COPY pom.xml .` e espaços em `JAVA_TOOL_OPTIONS`).
- README atualizado com URLs públicas, referência de API, deploy, testes, troubleshooting, Postgres e limites do Free.

## Problemas comuns

- **502 no primeiro toque:** pode ser wake-up do Free, não necessariamente serviço excluído. Espere ~1-2 min e repita; se persistir, veja dashboard/Logs.
- **503 no pedido:** catálogo dormindo/suspenso ou `CATALOGO_URL` errada. Acorde o catálogo primeiro (`./scripts/warm.sh` ou abra `/produtos` até 200), depois o pedido. O erro pode vir imediato (conexão recusada) ou em até ~5s (timeout de conexão); os 60s de leitura não evitam a recusa. Confira `https`, URL base e sem barra final.
- **404 no pedido:** produto inexistente (use 1, 2 ou 3) ou URL do serviço errada. Com Postgres/H2, o catálogo semeia 1-3; produtos adicionados manualmente podem desaparecer se o catálogo reiniciar no H2.
- **400 no pedido:** `produtoId` ou `quantidade` faltando/nulo, quantidade zero/negativa, ID não numérico ou JSON malformado. Com o advice, a resposta indica o campo; no JSON malformado, o corpo volta `{"error":"JSON malformado"}`.
- **400 no catálogo:** id de produto não numérico. Use número ou `POST /produtos` para criar.
- **Primeira requisição lenta:** hibernação do Free; aguarde ~1 minuto. Não faça retry em loop apertado.
- **Build falhou:** confira Root Directory (`catalogo-service` ou `pedido-service`), Dockerfile e Logs. "No open ports detected" indica que a aplicação não está usando a porta `PORT` (o código usa `${PORT:8081/8082}`).
- **Dados sumiram:** com H2, produtos 1-3 são re-seedados e pedidos somem em sleep/restart. Com Postgres, os pedidos persistem; o seed do catálogo não duplica.
- **Pedido deu 500 com catálogo 5xx:** corrigido para 503 com `Retry-After`; se ainda aparecer, veja Logs e confirme se o deploy pegou a nova versão.
- **Preciso ver logs:** dashboard do Render → Logs, ou `render logs --resources <id> --limit 200 --output text`.

## Segurança

Não há segredos no repositório. As chaves de API usadas durante o deploy ficaram fora do Git (em arquivo local com permissão restrita). Os serviços são públicos por design, então evite dados sensíveis no H2 em memória. Se quiser revogar a chave do Render, faça isso em Account Settings → API Keys.

Uso acadêmico/portfólio.