package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.BookRequest;
import com.emanuelepaiano.amelielib.dto.BookResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T3.2: unit test (Mockito) di BookService — guard di delete (T2.5),
 * update via DTO (T1.6), paginazione/filtri (T2.6).
 */
@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    private BookRepository bookRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private LocationRepository locationRepository;
    @Mock
    private TagRepository tagRepository;

    @InjectMocks
    private BookService bookService;

    private Book book(Long id, String title, BookStatus status) {
        Book book = new Book(title, "Autore", "isbn", LocalDate.now(), "Fantasy", status);
        book.setId(id);
        return book;
    }

    // Fix S58: il guard blocca qualsiasi prestito (anche RETURNED), non solo PENDING
    @Test
    void delete_conPrestitiPending_lanciaBusiness() {
        when(bookRepository.existsById(1L)).thenReturn(true);
        when(loanRepository.countByBookId(1L)).thenReturn(1L);

        assertThatThrownBy(() -> bookService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("prestiti associati");
    }

    @Test
    void delete_conPrestitiReturned_lanciaBusiness() {
        when(bookRepository.existsById(1L)).thenReturn(true);
        when(loanRepository.countByBookId(1L)).thenReturn(3L);

        assertThatThrownBy(() -> bookService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("prestiti associati");
    }

    @Test
    void delete_inesistente_lanciaResourceNotFound() {
        when(bookRepository.existsById(99L)).thenReturn(false);
        assertThatThrownBy(() -> bookService.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Libro non trovato");
    }

    @Test
    void delete_senzaPrestiti_eliminaIlLibro() {
        when(bookRepository.existsById(1L)).thenReturn(true);
        when(loanRepository.countByBookId(1L)).thenReturn(0L);

        bookService.delete(1L);

        verify(bookRepository).deleteById(1L);
    }

    @Test
    void save_creaLibroConIValoriDelDTO() {
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("Dune", "Frank Herbert", "123",
                        LocalDate.of(1965, 8, 1), "Fantasy", BookStatus.AVAILABLE, 2, null, null, null));

        assertThat(response.title()).isEqualTo("Dune");
        assertThat(response.status()).isEqualTo(BookStatus.AVAILABLE);
        // FE7: copie del request, nessuna copia in prestito
        assertThat(response.copies()).isEqualTo(2);
        assertThat(response.availableCopies()).isEqualTo(2);
    }

    @Test
    void update_aggiornaTuttiICampiDalDTO() {
        Book book = book(1L, "Old", BookStatus.AVAILABLE);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        BookResponse response = bookService.update(1L,
                new BookRequest("New", "New Author", "999",
                        LocalDate.of(2000, 1, 1), "Sci-Fi", BookStatus.AVAILABLE, null, null, null, null));

        assertThat(response.title()).isEqualTo("New");
        assertThat(response.author()).isEqualTo("New Author");
        assertThat(response.isbn()).isEqualTo("999");
        assertThat(response.genre()).isEqualTo("Sci-Fi");
        assertThat(book.getTitle()).isEqualTo("New");
    }

    @Test
    void update_inesistente_lanciaResourceNotFound() {
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bookService.update(99L,
                new BookRequest("X", "Y", null, null, null, BookStatus.AVAILABLE, null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findById_inesistente_lanciaResourceNotFound() {
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bookService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findAll_conFiltri_delegaAlRepositoryEPaginato() {
        Book book = book(1L, "Dune", BookStatus.AVAILABLE);
        when(bookRepository.findAll(any(Specification.class), eq(PageRequest.of(0, 10))))
                .thenReturn(new PageImpl<>(List.of(book), PageRequest.of(0, 10), 1));

        var page = bookService.findAll("dune", null, null, BookStatus.AVAILABLE, null, null, 0, 10, null);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).id()).isEqualTo(1L);
    }

    @Test
    void findAll_senzaFiltri_ritornaTutto() {
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        var page = bookService.findAll(null, null, null, null, null, null, 0, 10, null);

        assertThat(page.getTotalElements()).isZero();
    }

    // ---- FE6 (TFE6.3): sort lato API -----------------------------------------

    @Test
    void findAll_conSort_costruiscePageableConSort() {
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        bookService.findAll(null, null, null, null, null, null, 0, 10, "title,desc");

        verify(bookRepository).findAll(any(Specification.class),
                eq(PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "title"))));
    }

    @Test
    void findAll_conCampoNonOrdinabile_lanciaBusinessException() {
        assertThatThrownBy(() -> bookService.findAll(null, null, null, null, null, null, 0, 10, "isbn,asc"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void findAll_conDirezioneNonValida_lanciaBusinessException() {
        assertThatThrownBy(() -> bookService.findAll(null, null, null, null, null, null, 0, 10, "title,mega"))
                .isInstanceOf(BusinessException.class);
    }

    // ---- FE7 (TFE7.4): copie per libro ---------------------------------------

    @Test
    void save_senzaCopie_defaultAUnicaCopia() {
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("T", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, null));

        assertThat(response.copies()).isEqualTo(1);
        assertThat(response.availableCopies()).isEqualTo(1);
    }

    @Test
    void findById_conPrestitiAttivi_calcolaCopieDisponibili() {
        Book book = book(1L, "Dune", BookStatus.CHECKED_OUT);
        book.setCopies(2);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).thenReturn(1L);

        BookResponse response = bookService.findById(1L);

        assertThat(response.copies()).isEqualTo(2);
        assertThat(response.availableCopies()).isEqualTo(1);
    }

    @Test
    void update_conCopie_aggiornaIlTotale() {
        Book book = book(1L, "Old", BookStatus.AVAILABLE);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        bookService.update(1L, new BookRequest("New", "A", null, null, null,
                BookStatus.AVAILABLE, 3, null, null, null));

        assertThat(book.getCopies()).isEqualTo(3);
    }

    @Test
    void update_senzaCopie_lasciaInvariatoIlTotale() {
        Book book = book(1L, "Old", BookStatus.AVAILABLE);
        book.setCopies(2);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        bookService.update(1L, new BookRequest("New", "A", null, null, null,
                BookStatus.AVAILABLE, null, null, null, null));

        assertThat(book.getCopies()).isEqualTo(2);
    }

    // ---- FE8 (TFE8.4): lingua del libro ----------------------------------------

    @Test
    void save_conLingua_salvaIlCampo() {
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("Dune", "Frank Herbert", null, null, null,
                        BookStatus.AVAILABLE, null, "English", null, null));

        assertThat(response.language()).isEqualTo("English");
    }

    @Test
    void save_senzaLingua_lasciaIlCampoVuoto() {
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("Dune", "Frank Herbert", null, null, null,
                        BookStatus.AVAILABLE, null, null, null, null));

        assertThat(response.language()).isNull();
    }

    @Test
    void update_conLingua_aggiornaIlCampo() {
        Book book = book(1L, "Old", BookStatus.AVAILABLE);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        BookResponse response = bookService.update(1L,
                new BookRequest("New", "A", null, null, null,
                        BookStatus.AVAILABLE, null, "Italiano", null, null));

        assertThat(book.getLanguage()).isEqualTo("Italiano");
        assertThat(response.language()).isEqualTo("Italiano");
    }

    // ---- AM6 (TAM6.3): descrizione del libro -------------------------------------

    @Test
    void save_conDescrizione_salvaIlCampo() {
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("Dune", "Frank Herbert", null, null, null,
                        BookStatus.AVAILABLE, null, null, "Un pianeta spezzato dalla guerra.", null));

        assertThat(response.description()).isEqualTo("Un pianeta spezzato dalla guerra.");
    }

    @Test
    void save_senzaDescrizione_lasciaIlCampoVuoto() {
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("Dune", "Frank Herbert", null, null, null,
                        BookStatus.AVAILABLE, null, null, null, null));

        assertThat(response.description()).isNull();
    }

    @Test
    void update_conDescrizione_aggiornaIlCampo() {
        Book book = book(1L, "Old", BookStatus.AVAILABLE);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        BookResponse response = bookService.update(1L,
                new BookRequest("New", "A", null, null, null,
                        BookStatus.AVAILABLE, null, null, "Descrizione aggiornata.", null));

        assertThat(book.getDescription()).isEqualTo("Descrizione aggiornata.");
        assertThat(response.description()).isEqualTo("Descrizione aggiornata.");
    }

    @Test
    void findAll_conSortGenere_costruiscePageableConSort() {
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        bookService.findAll(null, null, null, null, null, null, 0, 10, "genre,desc");

        verify(bookRepository).findAll(any(Specification.class),
                eq(PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "genre"))));
    }

    // ---- AM7 (TAM7.3): posizione del libro -------------------------------------

    private Location location(String name, String corridor) {
        Location location = new Location();
        location.setId(7L);
        location.setName(name);
        location.setCorridor(corridor);
        return location;
    }

    @Test
    void save_conPosizioneValida_salvaILocationIdEIlDisplayName() {
        when(locationRepository.existsById(7L)).thenReturn(true);
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> {
            Book saved = inv.getArgument(0);
            saved.setId(50L);
            return saved;
        });
        when(locationRepository.findById(7L)).thenReturn(Optional.of(location("Scaffale 3", "Corridoio A")));

        BookResponse response = bookService.save(
                new BookRequest("T", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, 7L));

        assertThat(response.locationId()).isEqualTo(7L);
        assertThat(response.locationName()).isEqualTo("Corridoio A · Scaffale 3");
    }

    @Test
    void save_conPosizioneInesistente_lanciaBusinessException() {
        when(locationRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> bookService.save(
                new BookRequest("T", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, 99L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("La posizione con ID 99 non esiste");
    }

    @Test
    void update_conPosizioneInesistente_lanciaBusinessException() {
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, "Old", BookStatus.AVAILABLE)));
        when(locationRepository.existsById(88L)).thenReturn(false);

        assertThatThrownBy(() -> bookService.update(1L,
                new BookRequest("New", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, 88L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("La posizione con ID 88 non esiste");
    }

    @Test
    void update_senzaPosizione_rimuoveLaPosizione() {
        Book book = book(1L, "Old", BookStatus.AVAILABLE);
        book.setLocationId(7L);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        bookService.update(1L,
                new BookRequest("New", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, null));

        assertThat(book.getLocationId()).isNull();
    }

    @Test
    void findAll_conPosizione_arricchisceConIlDisplayName() {
        Book book = book(1L, "Dune", BookStatus.AVAILABLE);
        book.setLocationId(7L);
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(book), PageRequest.of(0, 10), 1));
        when(locationRepository.findAllById(List.of(7L)))
                .thenReturn(List.of(location("Scaffale 3", "Corridoio A")));

        var page = bookService.findAll(null, null, null, null, 7L, null, 0, 10, null);

        assertThat(page.getContent().get(0).locationId()).isEqualTo(7L);
        assertThat(page.getContent().get(0).locationName()).isEqualTo("Corridoio A · Scaffale 3");
    }

    @Test
    void findById_conPosizione_arricchisceConIlDisplayName() {
        Book book = book(1L, "Dune", BookStatus.AVAILABLE);
        book.setLocationId(7L);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(locationRepository.findById(7L)).thenReturn(Optional.of(location("Scaffale 3", "Corridoio A")));

        BookResponse response = bookService.findById(1L);

        assertThat(response.locationName()).isEqualTo("Corridoio A · Scaffale 3");
    }

    // ---- AM15 (TAG15.2): tag del libro ----------------------------------------

    private Tag tag(String name) {
        Tag tag = new Tag(name);
        tag.setId(100L);
        return tag;
    }

    @Test
    void save_conTagEsistente_salvaITag() {
        when(tagRepository.findByName("fantasy")).thenReturn(tag("fantasy"));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.save(
                new BookRequest("T", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, null, List.of("fantasy")));

        assertThat(response.tags()).containsExactly("fantasy");
    }

    @Test
    void save_conTagInesistente_lanciaBusinessException() {
        when(tagRepository.findByName("mistero")).thenReturn(null);

        assertThatThrownBy(() -> bookService.save(
                new BookRequest("T", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, null, List.of("mistero"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Il tag 'mistero' non esiste");
    }

    @Test
    void update_conTagInesistente_lanciaBusinessException() {
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, "Old", BookStatus.AVAILABLE)));
        when(tagRepository.findByName("mistero")).thenReturn(null);

        assertThatThrownBy(() -> bookService.update(1L,
                new BookRequest("New", "A", null, null, null, BookStatus.AVAILABLE, null, null, null, null, List.of("mistero"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Il tag 'mistero' non esiste");
    }

    @Test
    void findById_conTag_arricchisceConINomi() {
        Book book = book(1L, "Dune", BookStatus.AVAILABLE);
        book.setTags(Set.of(tag("fantasy"), tag("epic")));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        BookResponse response = bookService.findById(1L);

        assertThat(response.tags()).containsExactly("epic", "fantasy");
    }

    @Test
    void findAll_conTag_arricchisceConINomi() {
        Book book = book(1L, "Dune", BookStatus.AVAILABLE);
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(book), PageRequest.of(0, 10), 1));
        when(bookRepository.findTagNamesByBookIds(List.of(1L)))
                .thenReturn(List.of(new Object[][]{{1L, "fantasy"}}));

        var page = bookService.findAll(null, null, null, null, null, "fantasy", 0, 10, null);

        assertThat(page.getContent().get(0).tags()).containsExactly("fantasy");
    }
}
