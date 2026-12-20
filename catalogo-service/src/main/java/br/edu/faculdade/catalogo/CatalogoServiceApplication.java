package br.edu.faculdade.catalogo;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.math.BigDecimal;

@SpringBootApplication
public class CatalogoServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CatalogoServiceApplication.class, args);
    }

    // Roda uma vez na partida: o banco H2 nasce vazio, então inserimos dados de teste
    @Bean
    CommandLineRunner seed(ProdutoRepository repo) {
        return args -> {
            if (repo.count() == 0) {
                repo.save(new Produto("Notebook", new BigDecimal("3500.00"), 10));
                repo.save(new Produto("Mouse", new BigDecimal("80.00"), 50));
                repo.save(new Produto("Teclado", new BigDecimal("150.00"), 30));
            }
        };
    }
}