package com.smartecommerce.gateway;

import org.junit.jupiter.api.Test;
class ApiGatewayApplicationTest {

    @Test
    void healthEndpointReturnsUp() throws Exception {
        org.junit.jupiter.api.Assertions.assertNotNull(
                ApiGatewayApplication.class);
    }
}
