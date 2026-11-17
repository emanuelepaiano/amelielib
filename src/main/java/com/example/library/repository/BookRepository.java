package com.example.library.repository;

import com.example.library.model.Book;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {
    // Ricerca per titolo (sottoset, case-insensitive) — usata dal filtro q di /api/loans
    List<Book> findAllByTitleContainingIgnoreCase(String title);

    // Ricerca per autore (sottoset, case-insensitive) — usata dal filtro q di /api/loans
    List<Book> findAllByAuthorContainingIgnoreCase(String author);
}
