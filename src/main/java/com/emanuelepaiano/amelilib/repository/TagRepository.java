package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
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

    /**
     * AM15 (TAG15.3): elimina tutte le righe di join `book_tag` — il
     * `deleteAllInBatch()` (bulk JPQL) non pulisce la join table, quindi
     * il reset (AM11) usa questa query nativa prima di eliminare i tag.
     * Il nome della tabella è fisso nella definizione `@JoinTable` di
     * {@link com.emanuelepaiano.amelielib.model.Book#getTags()}, quindi
     * la query è portabile su H2/SQLite/PostgreSQL/MySQL.
     */
    @Modifying
    @Query(value = "DELETE FROM book_tag", nativeQuery = true)
    void deleteJoinRows();
}
