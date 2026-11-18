package com.example.library.repository;

import com.example.library.model.Location;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * AM7: repository delle posizioni — `JpaSpecificationExecutor` per il filtro
 * `q` (sottoset case-insensitive su nome o corridio).
 */
@Repository
public interface LocationRepository extends JpaRepository<Location, Long>, JpaSpecificationExecutor<Location> {
}
