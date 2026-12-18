package com.smartecommerce.product.service;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.ProductCreated;
import com.smartecommerce.product.api.PageResponse;
import com.smartecommerce.product.api.ProductRequest;
import com.smartecommerce.product.api.ProductResponse;
import com.smartecommerce.product.domain.ProductEntity;
import com.smartecommerce.product.domain.ProductRepository;
import com.smartecommerce.product.domain.ProductStatus;
import com.smartecommerce.product.domain.SellerAccountState;
import com.smartecommerce.product.domain.SellerAccountStateRepository;
import com.smartecommerce.product.outbox.OutboxEntity;
import com.smartecommerce.product.outbox.OutboxRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ProductService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "name", "name",
            "price", "price",
            "createdAt", "createdAt"
    );

    private final ProductRepository productRepository;
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;
    private final SellerAccountStateRepository sellerStates;

    public ProductService(ProductRepository productRepository,
                          OutboxRepository outboxRepository,
                          JsonMapper jsonMapper,
                          SellerAccountStateRepository sellerStates) {
        this.productRepository = productRepository;
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
        this.sellerStates = sellerStates;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(String name, BigDecimal minPrice,
                                                BigDecimal maxPrice, int page,
                                                int size, String sort) {
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        Specification<ProductEntity> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.equal(root.get("status"), ProductStatus.ACTIVE));
            var inactive = query.subquery(String.class);
            var seller = inactive.from(SellerAccountState.class);
            inactive.select(seller.get("sellerId")).where(
                    builder.equal(seller.get("sellerId"), root.get("sellerId")),
                    builder.notEqual(seller.get("status"), "ACTIVE"));
            predicates.add(builder.not(builder.exists(inactive)));
            if (name != null && !name.isBlank()) {
                predicates.add(builder.like(builder.lower(root.get("name")),
                        "%" + name.trim().toLowerCase() + "%"));
            }
            if (minPrice != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            return builder.and(predicates.toArray(new Predicate[0]));
        };
        Page<ProductEntity> result = productRepository.findAll(specification, pageable);
        return page(result);
    }

    @Transactional(readOnly = true)
    public ProductResponse getPublic(String id) {
        ProductEntity product = productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found"));
        if (product.getStatus() != ProductStatus.ACTIVE
                || sellerStates.findById(product.getSellerId())
                        .map(state -> !"ACTIVE".equals(state.getStatus())).orElse(false)) {
            throw new ProductNotFoundException("Product not found");
        }
        return toResponse(product);
    }

    @Transactional
    public ProductResponse create(String sellerId, ProductRequest request) {
        if (sellerId == null || sellerId.isBlank()) {
            throw new ForbiddenException("Seller identity is missing");
        }
        ProductEntity product = new ProductEntity(
                UUID.randomUUID().toString(),
                sellerId,
                request.name().trim(),
                request.description(),
                request.price()
        );
        productRepository.saveAndFlush(product);
        addProductCreatedOutbox(product);
        return toResponse(product);
    }

    @Transactional
    public ProductResponse update(String sellerId, String role,
                                  String productId, ProductRequest request) {
        ProductEntity product = findOwnedOrAdmin(sellerId, role, productId);
        product.update(request.name().trim(), request.description(), request.price());
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public void delete(String sellerId, String role, String productId) {
        ProductEntity product = findOwnedOrAdmin(sellerId, role, productId);
        productRepository.delete(product);
    }

    @Transactional
    public ProductResponse disable(String sellerId, String role, String productId) {
        ProductEntity product = findOwnedOrAdmin(sellerId, role, productId);
        product.disable();
        return toResponse(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listOwn(String sellerId, int page,
                                                  int size, String sort) {
        Specification<ProductEntity> specification =
                (root, query, builder) ->
                        builder.equal(root.get("sellerId"), sellerId);
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        return page(productRepository.findAll(specification, pageable));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listAll(int page, int size, String sort) {
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        return page(productRepository.findAll(pageable));
    }

    private ProductEntity findOwnedOrAdmin(String sellerId, String role,
                                           String productId) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException("Product not found"));
        if ("ROLE_ADMIN".equals(role)) {
            return product;
        }
        if (!"ROLE_SELLER".equals(role)
                || !sellerId.equals(product.getSellerId())) {
            throw new ProductNotFoundException("Product not found");
        }
        return product;
    }

    private void addProductCreatedOutbox(ProductEntity product) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<ProductCreated> event = new EventEnvelope<>(
                eventId,
                EventTypes.PRODUCT_CREATED,
                Instant.now(),
                UUID.randomUUID(),
                1,
                new ProductCreated(
                        product.getId(),
                        product.getSellerId(),
                        product.getName(),
                        product.getPrice()
                )
        );
        String payload = jsonMapper.writeValueAsString(event);
        outboxRepository.save(new OutboxEntity(
                UUID.randomUUID().toString(),
                eventId.toString(),
                EventTypes.PRODUCT_CREATED,
                TopicConstants.PRODUCTS_TOPIC,
                payload
        ));
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(",", 2);
        String field = SORT_FIELDS.get(parts[0]);
        if (field == null) {
            throw new IllegalArgumentException("Unsupported sort field");
        }
        Sort.Direction direction = parts.length > 1
                && "asc".equalsIgnoreCase(parts[1])
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        return Sort.by(direction, field);
    }

    private PageResponse<ProductResponse> page(Page<ProductEntity> result) {
        return new PageResponse<>(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private ProductResponse toResponse(ProductEntity product) {
        return new ProductResponse(
                product.getId(),
                product.getSellerId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getStatus(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
