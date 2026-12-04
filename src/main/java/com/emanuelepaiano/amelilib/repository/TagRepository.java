package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * AM15: repository dei tag — `JpaSpecificationExecutor` per il filtro
 * `q` (sottoset case-insensitive sul nome). Il nome è normalizzato in
 * minuscolo, quindi `existsByName`/`findByName` sono già case-insensitive.
 */
@Repository
public interface TagRepository extends JpaRepository<Tag, Long>, JpaSpecificationExecutor<Tag> {
    boolean existsByName(String name);

    Tag findByName(String name);
}
