package com.peermart.backend.repository.specification;

import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.Report;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.ReportStatus;
import com.peermart.backend.entity.enums.ReportType;
import com.peermart.backend.entity.enums.UserRole;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public class AdminSpecification {

    private static String escapeLike(String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    public static Specification<User> filterUsers(
            String search,
            UserRole role,
            Boolean blocked,
            Boolean verified
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase()) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("email")), pattern, '\\')
                ));
            }
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (blocked != null) {
                predicates.add(cb.equal(root.get("blocked"), blocked));
            }
            if (verified != null) {
                predicates.add(cb.equal(root.get("emailVerified"), verified));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Product> filterProducts(
            String search,
            ProductStatus status,
            Boolean removed
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase()) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\')
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (removed != null) {
                predicates.add(cb.equal(root.get("removedByAdmin"), removed));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Report> filterReports(
            ReportStatus status,
            ReportType type
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
