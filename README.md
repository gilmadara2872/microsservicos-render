# Microsservicos em Java com Render

Sistema de loja com dois servicos Spring Boot, cada um com seu proprio banco H2 em memoria (regra de microsservicos: banco por servico).

- `catalogo-service` (porta 8081): produtos e precos.
- `pedido-service` (porta 8082): registra pedidos e consulta o catalogo por HTTP.

## Estrutura

```
microsservicos-render/
├── catalogo-service/
│   ├── Dockerfile
│   └── src/main/java/br/edu/faculdade/catalogo/
└── pedido-service/
    ├── Dockerfile
    └── src/main/java/br/edu/faculdade/pedido/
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

## Testar

```bash
# Catalogo: deve retornar Notebook, Mouse e Teclado
curl http://localhost:8081/produtos

# Produto 2 (Mouse)
curl http://localhost:8081/produtos/2

# Produto inexistente: deve retornar 404
curl -i http://localhost:8081/produtos/99

# Pedido de 2 Notebooks: deve retornar total 7000.00
curl -X POST http://localhost:8082/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":1,"quantidade":2}'

# Pedido de 3 Mice: deve retornar total 240.00
curl -X POST http://localhost:8082/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":2,"quantidade":3}'

# Lista de pedidos
curl http://localhost:8082/pedidos

# Produto inexistente no pedido: deve retornar 404
curl -i -X POST http://localhost:8082/pedidos \
  -H "Content-Type: application/json" \
  -d '{"produtoId":99,"quantidade":1}'
```

Para testar o 503, pare o `catalogo-service` e repita o POST: deve retornar 503 (`Catálogo indisponivel`).

## Docker

Em cada pasta do servico:

```bash
docker build -t catalogo-service .
docker run --rm -p 8081:10000 -e PORT=10000 catalogo-service
```

O `Dockerfile` usa build multi-etapa: Maven compila o jar na primeira etapa e a imagem final tem apenas o JRE, ficando menor para o plano gratuito de 512 MB do Render.

## Deploy no Render

Cada servico e um Web Service conectado a este repositorio, com:

- Root Directory: `catalogo-service` ou `pedido-service`
- Build/Deploy: `Dockerfile`
- Instance Type: Free
- Health Check Path: `/actuator/health`

No `pedido-service`, adicione a variavel de ambiente `CATALOGO_URL` com a URL publica do catalogo, sem barra no final. O Spring converte `CATALOGO_URL` em `catalogo.url` automaticamente.