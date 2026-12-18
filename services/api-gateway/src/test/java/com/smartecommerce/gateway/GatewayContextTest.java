package com.smartecommerce.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "jwt.secret=phase-ten-gateway-test-secret-at-least-32-bytes",
        "spring.main.web-application-type=reactive"
})
class GatewayContextTest {
    @Test
    void startsWithAccountStatusClient() {}
}
