package com.peermart.backend.repository.specification;

import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.enums.ProductCondition;
import com.peermart.backend.entity.enums.ProductStatus;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class ProductSpecification {

    public static List<String> tokenizeSearch(String search) {
        if (search == null || search.isBlank()) {
            return List.of();
        }
        String normalized = search.trim().replaceAll("\\s+", " ").toLowerCase();
        String[] rawTokens = normalized.split(" ");
        List<String> tokens = new ArrayList<>();
        for (String token : rawTokens) {
            if (!token.isEmpty()) {
                tokens.add(token);
                if (tokens.size() == 6) {
                    break;
                }
            }
        }
        return tokens;
    }

    public static String normalizeSearchPhrase(String search) {
        if (search == null || search.isBlank()) {
            return "";
        }
        return search.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private static String escapeLike(String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    public static Specification<Product> filterProducts(
            String search,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            ProductCondition condition,
            ProductStatus status,
            boolean applyRelevanceOrder
    ) {
        return (root, query, criteriaBuilder) -> {

            List<Predicate> predicates = new ArrayList<>();
            List<String> tokens = tokenizeSearch(search);

            if (!tokens.isEmpty()) {
                Expression<String> lowerTitle = criteriaBuilder.lower(root.get("title"));
                Expression<String> lowerDesc = criteriaBuilder.lower(root.get("description"));
                List<Predicate> titleTokenPredicates = new ArrayList<>();

                for (String token : tokens) {
                    String pattern = "%" + escapeLike(token) + "%";
                    Predicate inTitle = criteriaBuilder.like(lowerTitle, pattern, '\\');
                    Predicate inDesc = criteriaBuilder.like(lowerDesc, pattern, '\\');
                    titleTokenPredicates.add(inTitle);
                    predicates.add(criteriaBuilder.or(inTitle, inDesc));
                }

                if (applyRelevanceOrder && query != null
                        && query.getResultType() != Long.class
                        && query.getResultType() != long.class) {
                    String fullPhrase = normalizeSearchPhrase(search);
                    String startsWithPattern = escapeLike(fullPhrase) + "%";
                    String containsPhrasePattern = "%" + escapeLike(fullPhrase) + "%";
                    Predicate allTokensInTitle = criteriaBuilder.and(
                            titleTokenPredicates.toArray(new Predicate[0])
                    );

                    Expression<Integer> relevance = criteriaBuilder.<Integer>selectCase()
                            .when(criteriaBuilder.like(lowerTitle, startsWithPattern, '\\'), 1)
                            .when(criteriaBuilder.like(lowerTitle, containsPhrasePattern, '\\'), 2)
                            .when(allTokensInTitle, 3)
                            .otherwise(4);

                    query.orderBy(
                            criteriaBuilder.asc(relevance),
                            criteriaBuilder.desc(root.get("createdAt"))
                    );
                }
            }

            // Category filter
            if (categoryId != null) {
                predicates.add(
                        criteriaBuilder.equal(
                                root.get("category").get("id"),
                                categoryId
                        )
                );
            }

            // Minimum price
            if (minPrice != null) {
                predicates.add(
                        criteriaBuilder.greaterThanOrEqualTo(
                                root.get("price"), minPrice
                        )
                );
            }

            // Maximum price
            if (maxPrice != null) {
                predicates.add(
                        criteriaBuilder.lessThanOrEqualTo(
                                root.get("price"), maxPrice
                        )
                );
            }

            // Condition filter
            if (condition != null) {
                predicates.add(
                        criteriaBuilder.equal(
                                root.get("condition"), condition
                        )
                );
            }

            // Public product discovery must only return AVAILABLE products (excludes SOLD, RESERVED, etc.)
            ProductStatus effectiveStatus = ProductStatus.AVAILABLE;
            if (status != null && status != ProductStatus.AVAILABLE) {
                effectiveStatus = ProductStatus.AVAILABLE;
            }
            predicates.add(
                    criteriaBuilder.equal(
                            root.get("status"), effectiveStatus
                    )
            );

            // Exclude admin-removed products from all public listings
            predicates.add(
                    criteriaBuilder.isFalse(root.get("removedByAdmin"))
            );

            return criteriaBuilder.and(
                    predicates.toArray(new Predicate[0])
            );
        };
    }

    public static Specification<Product> suggestProductTitles(
            List<String> tokens,
            String normalizedQuery
    ) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            Expression<String> lowerTitle = criteriaBuilder.lower(root.get("title"));

            for (String token : tokens) {
                String pattern = "%" + escapeLike(token) + "%";
                predicates.add(criteriaBuilder.like(lowerTitle, pattern, '\\'));
            }

            predicates.add(criteriaBuilder.equal(root.get("status"), ProductStatus.AVAILABLE));
            predicates.add(criteriaBuilder.isFalse(root.get("removedByAdmin")));

            if (query != null
                    && query.getResultType() != Long.class
                    && query.getResultType() != long.class) {
                String escapedQ = escapeLike(normalizedQuery);
                String startsWithQ = escapedQ + "%";
                String wordStartsWithQ = "% " + escapedQ + "%";

                Expression<Integer> rank = criteriaBuilder.<Integer>selectCase()
                        .when(criteriaBuilder.like(lowerTitle, startsWithQ, '\\'), 1)
                        .when(criteriaBuilder.like(lowerTitle, wordStartsWithQ, '\\'), 2)
                        .otherwise(3);

                query.orderBy(
                        criteriaBuilder.asc(rank),
                        criteriaBuilder.desc(root.get("createdAt"))
                );
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
