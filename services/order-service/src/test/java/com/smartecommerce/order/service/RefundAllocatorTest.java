package com.smartecommerce.order.service;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefundAllocatorTest {
    private static BigDecimal money(String value) { return new BigDecimal(value); }

    @Test
    void largestRemainderUsesSellerIdToBreakTies() {
        var result = RefundAllocator.allocate(money("0.01"),
                Map.of("b", money("1.00"), "a", money("1.00")), Map.of());
        assertEquals(money("0.01"), result.get("a"));
        assertEquals(money("0.00"), result.get("b"));
    }

    @Test
    void allocatesOriginalSubtotalsAndHonorsPreviousRefundCaps() {
        var original = Map.of("a", money("0.01"), "b", money("0.02"));
        var first = RefundAllocator.allocate(money("0.02"), original, Map.of());
        assertEquals(money("0.01"), first.get("a"));
        assertEquals(money("0.01"), first.get("b"));
        var second = RefundAllocator.allocate(money("0.01"), original, first);
        assertEquals(money("0.00"), second.get("a"));
        assertEquals(money("0.01"), second.get("b"));
    }

    @Test
    void handlesLargeMoneyAndRejectsOverRefunds() {
        var result = RefundAllocator.allocate(money("99999999999999999.99"),
                Map.of("a", money("99999999999999999.98"), "b", money("0.01")), Map.of());
        assertEquals(money("99999999999999999.98"), result.get("a"));
        assertEquals(money("0.01"), result.get("b"));
        assertThrows(IllegalArgumentException.class, () -> RefundAllocator.allocate(
                money("1.01"), Map.of("a", money("1.00")), Map.of()));
        assertThrows(ArithmeticException.class, () -> RefundAllocator.allocate(
                money("0.001"), Map.of("a", money("1.00")), Map.of()));
    }
}
