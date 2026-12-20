package br.edu.faculdade.pedido;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PedidoRequest(
        @NotNull(message = "produtoId e obrigatorio")
        Long produtoId,

        @Positive(message = "quantidade deve ser maior que zero")
        @NotNull(message = "quantidade e obrigatorio")
        Integer quantidade) {
}