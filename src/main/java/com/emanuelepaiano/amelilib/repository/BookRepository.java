package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Book;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {
    // Ricerca per titolo (sottoset, case-insensitive) — usata dal filtro q di /api/loans
    List<Book> findAllByTitleContainingIgnoreCase(String title);

    // Ricerca per autore (sottoset, case-insensitive) — usata dal filtro q di /api/loans
    List<Book> findAllByAuthorContainingIgnoreCase(String author);

    // AM7: libri posizionati su una data posizione (guard delete della posizione)
    long countByLocationId(Long locationId);

    // AM15: libri che hanno un dato tag (usato dal delete del tag per rimuovere le associazioni)
    List<Book> findByTagsId(Long tagId);

    // AM15: numero di libri che hanno un dato tag (arricchimento bookCount)
    long countByTagsId(Long tagId);

    // AM15: conteggio libri per tag (batch, una sola query per la pagina) —
    // restituisce righe [tagId, count] per i tag presenti in :tagIds
    @Query("SELECT t.id, COUNT(b.id) FROM Book b JOIN b.tags t WHERE t.id IN :tagIds GROUP BY t.id")
    List<Object[]> countBooksByTagIds(@Param("tagIds") List<Long> tagIds);

    // AM15: nomi dei tag per i libri della pagina (batch, una sola query) —
    // restituisce righe [bookId, tagName] ordinate per nome tag
    @Query("SELECT b.id, t.name FROM Book b JOIN b.tags t WHERE b.id IN :bookIds ORDER BY t.name")
    List<Object[]> findTagNamesByBookIds(@Param("bookIds") List<Long> bookIds);
}
