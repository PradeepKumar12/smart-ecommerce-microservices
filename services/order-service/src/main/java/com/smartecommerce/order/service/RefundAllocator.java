package com.smartecommerce.order.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Allocates whole cents in proportion to original seller subtotals. */
public final class RefundAllocator {
    private RefundAllocator() {}

    private record Share(String seller, BigInteger capacity, BigInteger remainder) {}

    public static Map<String, BigDecimal> allocate(BigDecimal amount,
                                                   Map<String, BigDecimal> subtotals,
                                                   Map<String, BigDecimal> priorRefunds) {
        BigInteger cents = cents(amount);
        BigInteger total = subtotals.values().stream().map(RefundAllocator::cents)
                .reduce(BigInteger.ZERO, BigInteger::add);
        if (cents.signum() <= 0 || total.signum() <= 0) {
            throw new IllegalArgumentException("Refund and order totals must be positive");
        }
        Map<String, BigInteger> allocations = new LinkedHashMap<>();
        List<Share> shares = new ArrayList<>();
        BigInteger allocated = BigInteger.ZERO;
        BigInteger totalCapacity = BigInteger.ZERO;
        for (String seller : subtotals.keySet().stream().sorted().toList()) {
            BigInteger original = cents(subtotals.get(seller));
            BigInteger capacity = original.subtract(cents(priorRefunds.getOrDefault(seller, BigDecimal.ZERO)));
            if (original.signum() < 0 || capacity.signum() < 0) {
                throw new IllegalArgumentException("Invalid seller refund balance");
            }
            totalCapacity = totalCapacity.add(capacity);
            BigInteger[] division = cents.multiply(original).divideAndRemainder(total);
            BigInteger share = division[0].min(capacity);
            allocations.put(seller, share);
            allocated = allocated.add(share);
            shares.add(new Share(seller, capacity, division[1]));
        }
        if (cents.compareTo(totalCapacity) > 0) {
            throw new IllegalArgumentException("Refund exceeds remaining seller balance");
        }
        shares.sort(Comparator.comparing(Share::remainder).reversed().thenComparing(Share::seller));
        BigInteger remaining = cents.subtract(allocated);
        while (remaining.signum() > 0) {
            List<Share> eligible = shares.stream()
                    .filter(s -> allocations.get(s.seller()).compareTo(s.capacity()) < 0).toList();
            if (eligible.isEmpty()) throw new IllegalStateException("No refund capacity");
            BigInteger rounds = remaining.divide(BigInteger.valueOf(eligible.size()));
            if (rounds.signum() == 0) rounds = BigInteger.ONE;
            for (Share share : eligible) {
                BigInteger available = share.capacity().subtract(allocations.get(share.seller()));
                BigInteger increment = rounds.min(available).min(remaining);
                allocations.put(share.seller(), allocations.get(share.seller()).add(increment));
                remaining = remaining.subtract(increment);
                if (remaining.signum() == 0) break;
            }
        }
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        allocations.forEach((seller, value) -> result.put(seller, new BigDecimal(value, 2)));
        return result;
    }

    private static BigInteger cents(BigDecimal value) {
        if (value == null) throw new IllegalArgumentException("Missing monetary value");
        return value.movePointRight(2).toBigIntegerExact();
    }
}
