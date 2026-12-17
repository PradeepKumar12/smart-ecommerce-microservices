package com.smartecommerce.contracts;

import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.contracts.events.UserRegistered;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class EventEnvelopeSerializationTest {

    private final JsonMapper jsonMapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    @Test
    void eventEnvelopeRoundTripsWithGenericPayload() {
        EventEnvelope<UserRegistered> original = new EventEnvelope<>(
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                EventTypes.USER_REGISTERED,
                Instant.parse("2026-12-17T14:30:00Z"),
                UUID.fromString("22222222-2222-2222-2222-222222222222"),
                1,
                new UserRegistered("user-100", "buyer@example.com", RoleConstants.ROLE_CUSTOMER)
        );

        String json = jsonMapper.writeValueAsString(original);
        EventEnvelope<UserRegistered> restored = jsonMapper.readValue(
                json,
                new TypeReference<EventEnvelope<UserRegistered>>() {
                }
        );

        assertEquals(original, restored);
    }

    @Test
    void moneyPayloadPreservesDecimalValue() {
        PaymentSucceeded original = new PaymentSucceeded(
                "payment-100",
                "order-100",
                new BigDecimal("2499.95")
        );

        String json = jsonMapper.writeValueAsString(original);
        PaymentSucceeded restored = jsonMapper.readValue(json, PaymentSucceeded.class);

        assertEquals(original, restored);
        assertEquals(new BigDecimal("2499.95"), restored.amount());
    }

    @Test
    void unknownFieldsAreTolerated() {
        String json = """
                {
                  "userId":"user-200",
                  "email":"seller@example.com",
                  "role":"ROLE_SELLER",
                  "futureField":"ignored"
                }
                """;

        UserRegistered restored = jsonMapper.readValue(json, UserRegistered.class);

        assertNotNull(restored);
        assertEquals("user-200", restored.userId());
        assertEquals("seller@example.com", restored.email());
        assertEquals(RoleConstants.ROLE_SELLER, restored.role());
    }

    @Test
    void commonErrorResponseRoundTrips() {
        CommonErrorResponse original = new CommonErrorResponse(
                Instant.parse("2026-12-17T14:31:00Z"),
                404,
                "Not Found",
                "Product was not found",
                "/products/missing",
                "33333333-3333-3333-3333-333333333333"
        );

        String json = jsonMapper.writeValueAsString(original);
        CommonErrorResponse restored = jsonMapper.readValue(json, CommonErrorResponse.class);

        assertEquals(original, restored);
    }
}
