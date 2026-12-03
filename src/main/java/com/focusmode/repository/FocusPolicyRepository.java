package com.focusmode.repository;

import com.focusmode.entity.FocusPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FocusPolicyRepository extends JpaRepository<FocusPolicy, Long> {

    List<FocusPolicy> findByActiveTrueOrderByNameAsc();

    List<FocusPolicy> findAllByOrderByNameAsc();

    Optional<FocusPolicy> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);
}
