package com.nidaam.homesense.repository;

import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByRole(Enums.Role role);

    @Query("select u.id from User u where u.role = :role")
    List<Long> findIdsByRole(Enums.Role role);

    @Query("select u.id from User u where u.role = :role and u.createdAt <= :before")
    List<Long> findIdsByRoleRegisteredBefore(Enums.Role role, Instant before);
}
