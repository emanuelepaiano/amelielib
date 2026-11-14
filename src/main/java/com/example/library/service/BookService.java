package com.example.library.service;

import com.example.library.model.Book;
import com.example.library.repository.BookRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class BookService {

    @Autowired
    private BookRepository bookRepository;

    public List<Book> findAll() {
        return bookRepository.findAll();
    }

    public Book findById(Long id) {
        return bookRepository.findById(id).orElse(null);
    }

    public Book save(Book book) {
        return bookRepository.save(book);
    }

    public Book update(Long id, String title, String author, String isbn,
                      LocalDate publishedDate, String genre, String status) {
        Book book = findById(id);
        if (book == null) {
            return null;
        }
        book.setTitle(title);
        book.setAuthor(author);
        book.setIsbn(isbn);
        book.setPublishedDate(publishedDate);
        book.setGenre(genre);
        book.setStatus(status);
        return save(book);
    }

    public void delete(Long id) {
        bookRepository.deleteById(id);
    }
}
