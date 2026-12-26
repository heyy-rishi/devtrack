package com.devtrack.repository;

import com.devtrack.entity.Project;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    @EntityGraph(attributePaths = "owner")
    Optional<Project> findWithOwnerById(Long id);

    @EntityGraph(attributePaths = "owner")
    Page<Project> findAllBy(Pageable pageable);

    Optional<Project> findByProjectKeyIgnoreCase(String projectKey);

    boolean existsByProjectKeyIgnoreCase(String projectKey);

    List<Project> findAllByOwnerId(Long ownerId);
}
