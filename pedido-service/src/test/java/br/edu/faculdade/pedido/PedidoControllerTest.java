package br.edu.faculdade.pedido;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.MockRestServiceServer.bindTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PedidoControllerTest {

    @Test
    void pedidoValidoCalculaTotal() throws Exception {
        PedidoRepository repo = mock(PedidoRepository.class);
        when(repo.save(any())).thenAnswer(invocation -> {
            Pedido pedido = invocation.getArgument(0);
            pedido.setId(1L);
            return pedido;
        });

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = bindTo(builder).build();
        RestClient catalogo = builder.baseUrl("http://catalogo-test").build();
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PedidoController(repo, catalogo))
                .build();

        server.expect(requestTo("http://catalogo-test/produtos/2"))
                .andRespond(withSuccess("{\"id\":2,\"nome\":\"Mouse\",\"preco\":80.00,\"estoque\":50}",
                        MediaType.APPLICATION_JSON));

        mockMvc.perform(post("/pedidos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"produtoId\":2,\"quantidade\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(240.00));

        server.verify();
    }

    @Test
    void quantidadeFaltanteRetornaCampoNo400() throws Exception {
        PedidoRepository repo = mock(PedidoRepository.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = bindTo(builder).build();
        RestClient catalogo = builder.baseUrl("http://catalogo-test").build();
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PedidoController(repo, catalogo))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mockMvc.perform(post("/pedidos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"produtoId\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.quantidade").value("quantidade e obrigatorio"));

        server.verify();
    }

    @Test
    void jsonMalformadoRetorna400ComMensagem() throws Exception {
        PedidoRepository repo = mock(PedidoRepository.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = bindTo(builder).build();
        RestClient catalogo = builder.baseUrl("http://catalogo-test").build();
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PedidoController(repo, catalogo))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mockMvc.perform(post("/pedidos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"produtoId\":2,,}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("JSON malformado"));

        server.verify();
    }

    @Test
    void catalogoCom500Retorna503ComRetryAfter() throws Exception {
        PedidoRepository repo = mock(PedidoRepository.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = bindTo(builder).build();
        RestClient catalogo = builder.baseUrl("http://catalogo-test").build();
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PedidoController(repo, catalogo))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        server.expect(requestTo("http://catalogo-test/produtos/2"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        mockMvc.perform(post("/pedidos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"produtoId\":2,\"quantidade\":3}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.error").value("Catalogo indisponivel ou acordando"));

        server.verify();
    }

    @Test
    void produtoInexistenteRetorna404() throws Exception {
        PedidoRepository repo = mock(PedidoRepository.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = bindTo(builder).build();
        RestClient catalogo = builder.baseUrl("http://catalogo-test").build();
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PedidoController(repo, catalogo))
                .build();

        server.expect(requestTo("http://catalogo-test/produtos/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        mockMvc.perform(post("/pedidos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"produtoId\":99,\"quantidade\":1}"))
                .andExpect(status().isNotFound());

        server.verify();
    }

    @Test
    void catalogoForaDoArRetorna503ComRetryAfter() {
        ApiExceptionHandler handler = new ApiExceptionHandler();

        ResponseEntity<Map<String, Object>> response =
                handler.catalogoIndisponivel(new ResourceAccessException("connection refused", new IOException()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("60");
        assertThat(response.getBody().get("retryAfterSeconds")).isEqualTo(60);
    }
}