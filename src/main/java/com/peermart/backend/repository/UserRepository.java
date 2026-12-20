package com.peermart.backend.repository;

import com.peermart.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByEmailVerifiedTrue();

    long countByEmailVerifiedFalse();

    long countByBlockedTrue();

    long countByCreatedAtAfter(LocalDateTime dateTime);
}