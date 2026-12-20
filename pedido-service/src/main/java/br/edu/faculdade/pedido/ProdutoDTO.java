package br.edu.faculdade.pedido;

import java.math.BigDecimal;

public record ProdutoDTO(Long id, String nome, BigDecimal preco, Integer estoque) {
}