package com.smartecommerce.order;

import com.smartecommerce.order.product.ProductCatalogClient;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OrderApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderApplication.class, args);
    }

    @Bean
    ProductCatalogClient productCatalogClient(
            @Value("${product-service.url}") URI url,
            @Value("${product-service.connect-timeout-ms}") long connectTimeout,
            @Value("${product-service.request-timeout-ms}") long requestTimeout) {
        return new ProductCatalogClient(url, Duration.ofMillis(connectTimeout),
                Duration.ofMillis(requestTimeout));
    }
}
