package br.edu.faculdade.pedido;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/pedidos")
public class PedidoController {

    private final PedidoRepository repo;
    private final RestClient catalogo;

    @Autowired
    public PedidoController(PedidoRepository repo, @Value("${catalogo.url}") String url) {
        this(repo, buildCatalogClient(url));
    }

    public PedidoController(PedidoRepository repo, RestClient catalogo) {
        this.repo = repo;
        this.catalogo = catalogo;
    }

    private static RestClient buildCatalogClient(String url) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000);
        return RestClient.builder()
                .requestFactory(factory)
                .baseUrl(url)
                .build();
    }

    @PostMapping
    public Pedido criar(@Valid @RequestBody PedidoRequest req) {
        ProdutoDTO produto;
        try {
            // Liga para o catalogo: GET /produtos/{id}
            produto = catalogo.get()
                    .uri("/produtos/{id}", req.produtoId())
                    .retrieve()
                    .body(ProdutoDTO.class);
        } catch (HttpClientErrorException.NotFound e) {
            // O catalogo atendeu, mas esse produto nao existe
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Produto nao existe");
        }
        // Se o catalogo nao atende (dormindo, reiniciando ou fora do ar),
        // o @RestControllerAdvice transforma em 503 com Retry-After.

        if (produto == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Produto nao encontrado");
        }

        // total = preco x quantidade
        BigDecimal total = produto.preco().multiply(BigDecimal.valueOf(req.quantidade()));
        return repo.save(new Pedido(req.produtoId(), req.quantidade(), total));
    }

    @GetMapping
    public List<Pedido> listar() {
        return repo.findAll();
    }
}