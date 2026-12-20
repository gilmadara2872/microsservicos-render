# Microsserviços em Java com Render

Sistema de loja com dois microsserviços Spring Boot, cada um com seu próprio banco H2 em memória (regra de microsserviços: banco por serviço).

- `catalogo-service` (porta 8081 local): produtos e preços.
- `pedido-service` (porta 8082 local): registra pedidos e consulta o catálogo por HTTP.

## Links em produção

| Serviço | URL |
|---|---|
| Catálogo | https://catalogo-service-z4j4.onrender.com |
| Pedidos | https://pedido-service-td0l.onrender.com |
| Repositório | https://github.com/gilmadara2872/microsservicos-render |

Ambos hospedados no Render, plano Free, região Oregon. O código em execução é o commit `7a10691` (validação de pedidos). Os serviços free dormem após 15 minutos sem acesso; a primeira requisição pode levar cerca de 1 minuto para acordar.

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
- H2 em memória
- Docker multi-etapa (build com Maven, imagem final com JRE)
- Git/GitHub
- Render (Web Services Docker, plano Free)

## Estrutura

```
microsservicos-render/
├── README.md
├── .gitignore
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
│       └── resources/application.properties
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
        │   └── PedidoController.java
        └── resources/application.properties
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

### Limitações do Free

- O serviço dorme após 15 minutos sem tráfego e acorda em ~1 minuto na primeira requisição.
- 750 horas de instância gratuita por mês, compartilhadas entre os serviços. Não use monitores de ping externo.
- 512 MB de RAM e menos de 1 CPU por serviço. O Dockerfile limita o heap do Java para 192 MB.
- 5 GB de banda e minutos de build por mês.
- O H2 é em memória: os pedidos somem quando o serviço dorme, reinicia ou é redesenhado. Não há disco persistente no Free.
- Os dois serviços ficam públicos, sem login. Não coloque dados sensíveis nem segredos neles.
- A documentação atual indica que o Free não exige cartão; se o cadastro pedir algo, siga o fluxo oficial.

Para testar o 503 no Render: suspenda o catálogo (`Settings` → `Suspend Service`), faça um POST em `/pedidos` (deve voltar 503 em ~5 s) e use `Resume Service`.

## Testes realizados

| Ambiente | O que foi testado | Resultado |
|---|---|---|
| Docker local (antes da validação) | Fluxo principal, 404, 503 com catálogo parado e recuperação | 13/13 |
| Render (antes da correção) | 19 checagens, incluindo casos de erro | Encontrou 2 anomalias: quantidade nula/faltando retornava 500; quantidade 0 ou negativa era aceita (total 0 ou negativo) |
| Local (após correção) | Validação e fluxo principal | 10/10 |
| Render (após correção) | 20 checagens: catálogo, pedidos válidos, validações 400, produto inexistente 404 e lista final | 20/20 |

A correção adicionou `spring-boot-starter-validation`, `@NotNull` e `@Positive` em `PedidoRequest`, e `@Valid` no parâmetro do controller. Com isso, quantidade faltante/nula/zero/negativa e produtoId nulo retornam 400, em vez de 500 ou aceitar valores inválidos.

No deploy corrigido, os Logs mostram apenas `WARN` de `MethodArgumentNotValidException` para as respostas 400 esperadas, sem `ERROR`/500. Os 500 antigos aparecem no log do deploy anterior (17:56), antes da correção.

Para reproduzir localmente:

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

Para testar o 503 localmente, pare o `catalogo-service` e repita o POST; deve retornar 503. O `RestClient` tem timeout de conexão de 5 s e leitura de 60 s (o tempo de leitura permite que o catálogo acorde no Render). Com o catálogo parado, a conexão falha em ~5 s e o pedido responde 503.

## Correções em relação ao PDF

- O `Dtos.java` do PDF tinha duas classes `public` no mesmo arquivo, o Java não compila. Separado em `PedidoRequest.java` e `ProdutoDTO.java`.
- O `RestClient` sem timeout travava quando o catálogo caía. Adicionados timeout de conexão (5 s) e leitura (60 s).
- Faltava validação de entrada: quantidade nula/faltando gerava 500 e quantidade 0/negativa era aceita. Adicionada validação com Bean Validation, retornando 400.
- Corrigidos detalhes do Dockerfile (`COPY pom.xml .` e espaços em `JAVA_TOOL_OPTIONS`).
- README atualizado com URLs públicas, referência de API, deploy, testes e troubleshooting.

## Problemas comuns

- **503 no pedido:** catálogo dormindo/suspenso ou `CATALOGO_URL` errada. Abra a URL do catálogo para acordá-lo; confira se a variável tem `https`, a URL correta e sem barra no final.
- **404 no pedido:** produto inexistente (use 1, 2 ou 3) ou URL do serviço errada.
- **400 no pedido:** `produtoId` ou `quantidade` faltando/nulo, quantidade zero/negativa ou JSON malformado.
- **400 no catálogo:** id de produto não numérico.
- **Primeira requisição lenta:** hibernação do Free; aguarde ~1 minuto.
- **Build falhou:** confira Root Directory, Dockerfile e a aba Logs. "No open ports detected" indica que a aplicação não está usando a porta `PORT` (o código atual usa).
- **Dados sumiram:** esperado com H2 em memória e Free; um restart/redeploy zera os pedidos.
- **Preciso ver logs:** dashboard do Render → Logs, ou `render logs --resources <id> --limit 200 --output text`.

## Segurança

Não há segredos no repositório. As chaves de API usadas durante o deploy ficaram fora do Git (em arquivo local com permissão restrita). Os serviços são públicos por design, então evite dados sensíveis no H2 em memória. Se quiser revogar a chave do Render, faça isso em Account Settings → API Keys.

Uso acadêmico/portfólio.