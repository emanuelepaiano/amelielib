package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.CsvImportResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AM10 (TAM10.1): export CSV (header, BOM, escaping) e import atomico
 * (validazione riga per riga, default, posizione, errori con numero riga);
 * AM12 (TAM12.1): separatore di colonne configurabile (default virgola).
 */
class CsvServiceTest {

    private static final String BOOKS_HEADER =
            "title,author,isbn,publishedDate,genre,language,copies,status,description,location,tags";
    private static final String MEMBERS_HEADER =
            "firstName,lastName,email,active,registrationDate";

    private BookRepository bookRepository;
    private MemberRepository memberRepository;
    private LoanRepository loanRepository;
    private LocationRepository locationRepository;
    private TagRepository tagRepository;
    private CsvService service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(BookRepository.class);
        memberRepository = mock(MemberRepository.class);
        loanRepository = mock(LoanRepository.class);
        locationRepository = mock(LocationRepository.class);
        tagRepository = mock(TagRepository.class);
        service = new CsvService(bookRepository, memberRepository, loanRepository, locationRepository,
                tagRepository, () -> ",");
    }

    /** Servizio con un separatore CSV configurato (AM12). */
    private CsvService serviceWith(String separator) {
        return new CsvService(bookRepository, memberRepository, loanRepository, locationRepository,
                tagRepository, () -> separator);
    }

    private Location location(long id, String name, String corridor) {
        Location l = new Location();
        l.setId(id);
        l.setName(name);
        l.setCorridor(corridor);
        return l;
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "import.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    /** Costruisce una riga CSV con il numero esatto di colonne (null → vuoto). */
    private static String csvRow(String... values) {
        return String.join(",", Arrays.stream(values).map(v -> v == null ? "" : v).toArray(String[]::new));
    }

    // --- Export ---

    @Test
    void exportBooks_produceCsvConBomHeaderERigheEscapate() {
        Book b1 = new Book("Il Nome della Rosa", "Umberto Eco", "978-88-04",
                LocalDate.of(1980, 10, 4), "Romanzo", BookStatus.AVAILABLE);
        b1.setId(1L);
        Book b2 = new Book("Oroverde", "Adichie, Nnedi", null, null, "Fantascienza", BookStatus.CHECKED_OUT);
        b2.setId(2L);
        b2.setCopies(2);
        b2.setLanguage("English");
        b2.setDescription("Un monastero, \"misteri\" e un omicidio\ncon molti complotti");
        b2.setLocationId(7L);
        when(bookRepository.findAll()).thenReturn(List.of(b1, b2));
        when(locationRepository.findAllById(anyList())).thenReturn(List.of(location(7L, "Scaffale 3", "Corridoio A")));

        String csv = service.exportBooks();

        assertThat(csv).startsWith(CsvService.BOM);
        String body = csv.substring(1);
        assertThat(body).contains("title,author,isbn,publishedDate,genre,language,copies,status,description,location,tags\n");
        assertThat(body).contains("Il Nome della Rosa,Umberto Eco,978-88-04,1980-10-04,Romanzo,,1,AVAILABLE,,");
        assertThat(body).contains("\"Adichie, Nnedi\"");
        assertThat(body).contains("\"Un monastero, \"\"misteri\"\" e un omicidio\ncon molti complotti\"");
        // Senza virgole/virgolette: il campo non va racchiuso tra virgolette (RFC-4180)
        assertThat(body).contains("con molti complotti\",Corridoio A · Scaffale 3");
        // Round-trip: il parsing ricompone le righe (anche i campi multi-riga)
        List<List<String>> rows = CsvService.parse(body, ",");
        assertThat(rows).hasSize(3);
        assertThat(rows.get(2).get(8)).isEqualTo(b2.getDescription());
    }

    @Test
    void exportBooks_listaVuota_soloIntestazione() {
        when(bookRepository.findAll()).thenReturn(List.of());
        assertThat(service.exportBooks())
                .isEqualTo(CsvService.BOM + String.join(",", CsvService.BOOK_COLUMNS));
    }

    @Test
    void exportBooks_conTag_includelaColonnaTags() {
        Book b1 = new Book("Oroverde", "Adichie, Nnedi", null, null, "Fantascienza", BookStatus.AVAILABLE);
        b1.setId(1L);
        when(bookRepository.findAll()).thenReturn(List.of(b1));
        when(bookRepository.findTagNamesByBookIds(anyList()))
                .thenReturn(List.of(new Object[]{1L, "fantascienza"}, new Object[]{1L, "nigeriana"}));

        String csv = service.exportBooks();
        String body = csv.substring(1);

        // I tag sono uniti con `;` (separatore fisso, distinto dal delimiter)
        assertThat(body).contains("Oroverde,\"Adichie, Nnedi\",,,Fantascienza,,1,AVAILABLE,,,fantascienza;nigeriana");
    }

    @Test
    void exportMembers_produceCsvConAttivoEData() {
        Member m1 = new Member("Maria", "Rossi", "m@example.com", "06 123", LocalDate.of(2024, 1, 15));
        m1.setId(1L);
        Member m2 = new Member("Luca", "Bianchi", "l@example.com", null, null);
        m2.setId(2L);
        m2.setActive(false);
        when(memberRepository.findAll()).thenReturn(List.of(m1, m2));

        List<List<String>> rows = CsvService.parse(service.exportMembers().substring(1), ",");

        assertThat(rows.get(0)).isEqualTo(CsvService.MEMBER_COLUMNS);
        assertThat(rows.get(1)).containsExactly("Maria", "Rossi", "m@example.com", "true", "2024-01-15");
        assertThat(rows.get(2)).containsExactly("Luca", "Bianchi", "l@example.com", "false", "");
    }

    @Test
    void exportLoans_produceCsvConDateEStato() {
        Loan l = new Loan(3L, 4L, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15));
        l.setId(1L);
        Loan l2 = new Loan(5L, 6L, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 15));
        l2.setId(2L);
        l2.setReturnDate(LocalDate.of(2026, 10, 10));
        l2.setStatus(LoanStatus.RETURNED);
        when(loanRepository.findAll()).thenReturn(List.of(l, l2));

        List<List<String>> rows = CsvService.parse(service.exportLoans().substring(1), ",");

        assertThat(rows.get(0)).isEqualTo(CsvService.LOAN_COLUMNS);
        assertThat(rows.get(1)).containsExactly("3", "4", "2026-11-01", "2026-11-15", "", "PENDING");
        assertThat(rows.get(2)).containsExactly("5", "6", "2026-10-01", "2026-10-15", "2026-10-10", "RETURNED");
    }

    // --- Import libri ---

    @Test
    void importBooks_righeValidateConDefaultsEPosizione() {
        when(locationRepository.findAll()).thenReturn(List.of(location(7L, "Scaffale 3", "Corridoio A")));
        String content = BOOKS_HEADER + "\n"
                + "Il Canto,Adichie,,2015-05-05,Romanzo,Italiano,,available,,\n"
                + "Il Mito,Verri,978-2,2020-01-01,,English,3,AVAILABLE,Desc con \"virgolette\",Corridoio A · Scaffale 3\n";

        CsvImportResponse r = service.importBooks(csv(content));

        assertThat(r.imported()).isEqualTo(2);
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository, times(2)).save(captor.capture());
        Book b1 = captor.getAllValues().get(0);
        assertThat(b1.getStatus()).isEqualTo(BookStatus.AVAILABLE); // "available" case-insensitive
        assertThat(b1.getCopies()).isEqualTo(1); // vuoto → 1
        assertThat(b1.getPublishedDate()).isEqualTo(LocalDate.of(2015, 5, 5));
        assertThat(b1.getLocationId()).isNull();
        Book b2 = captor.getAllValues().get(1);
        assertThat(b2.getCopies()).isEqualTo(3);
        assertThat(b2.getDescription()).isEqualTo("Desc con \"virgolette\"");
        assertThat(b2.getLocationId()).isEqualTo(7L);
    }

    @Test
    void importBooks_rigaInvalida_400ENessunDatoImportato() {
        when(locationRepository.findAll()).thenReturn(List.of());
        String content = BOOKS_HEADER + "\n"
                + csvRow("Cattivo", null, null, "2026-13-01") + "\n"
                + csvRow(null, "Senza Titolo") + "\n"
                + csvRow("Copie Nulle", "Autore", "1", null, null, null, "0") + "\n";

        assertThatThrownBy(() -> service.importBooks(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: author mancante")
                .hasMessageContaining("Riga 2: publishedDate non valida")
                .hasMessageContaining("Riga 3: title mancante")
                .hasMessageContaining("Riga 4: copies non valida");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_posizioneAssente_erroreConNome() {
        when(locationRepository.findAll()).thenReturn(List.of());
        String content = BOOKS_HEADER + "\n" + csvRow("Titolo", "Autore", "1", null, null, null, null, null, null, "Corridoio X") + "\n";

        assertThatThrownBy(() -> service.importBooks(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: posizione \"Corridoio X\" non trovata");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_descriptionTroppaLunga_errore() {
        when(locationRepository.findAll()).thenReturn(List.of());
        String content = BOOKS_HEADER + "\n" + csvRow("Titolo", "Autore", null, null, null, null, null, null, "x".repeat(4001), null) + "\n";

        assertThatThrownBy(() -> service.importBooks(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: description oltre 4000 caratteri");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_statusNonValido_errore() {
        when(locationRepository.findAll()).thenReturn(List.of());
        String content = BOOKS_HEADER + "\n" + csvRow("Titolo", "Autore", null, null, null, null, null, "LOST", null, null) + "\n";

        assertThatThrownBy(() -> service.importBooks(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: status \"LOST\" non valido");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_conTagEsistenti_assegnaITag() {
        Tag t1 = new Tag("fantascienza");
        Tag t2 = new Tag("nigeriana");
        when(tagRepository.findAll()).thenReturn(List.of(t1, t2));
        // 11 colonne: title,author,isbn,publishedDate,genre,language,copies,status,description,location,tags
        String content = BOOKS_HEADER + "\n" + csvRow("Oroverde", "Adichie", null, null, null, null, null, null, null, null, "fantascienza;nigeriana") + "\n";

        CsvImportResponse r = service.importBooks(csv(content));

        assertThat(r.imported()).isEqualTo(1);
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(captor.capture());
        Book b = captor.getValue();
        assertThat(b.getTags()).extracting(Tag::getName).containsExactlyInAnyOrder("fantascienza", "nigeriana");
    }

    @Test
    void importBooks_conTagAssente_errore() {
        Tag t1 = new Tag("fantascienza");
        when(tagRepository.findAll()).thenReturn(List.of(t1));
        // "nigeriana" non esiste → errore per riga
        String content = BOOKS_HEADER + "\n" + csvRow("Oroverde", "Adichie", null, null, null, null, null, null, null, null, "fantascienza;nigeriana") + "\n";

        assertThatThrownBy(() -> service.importBooks(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: tag \"nigeriana\" non esiste");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_colonnaObbligatoriaMancante_errore() {
        String content = "title,isbn,publishedDate,genre,language,copies,status,description,location\nX,1,,,\n";

        assertThatThrownBy(() -> service.importBooks(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("colonna obbligatoria 'author' mancante");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_fileVuoto_errore() {
        assertThatThrownBy(() -> service.importBooks(csv("")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("file vuoto");
    }

    @Test
    void importBooks_conBomECarriageReturn_importa() {
        when(locationRepository.findAll()).thenReturn(List.of());
        String content = CsvService.BOM + BOOKS_HEADER + "\r\nDune,Herbert,978-3,\r\n";

        CsvImportResponse r = service.importBooks(csv(content));

        assertThat(r.imported()).isEqualTo(1);
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(captor.capture());
        assertThat(captor.getValue().getIsbn()).isEqualTo("978-3");
    }

    @Test
    void importBooks_rigaVuoalFinale_ignorata() {
        when(locationRepository.findAll()).thenReturn(List.of());
        String content = BOOKS_HEADER + "\nDune,Herbert,\n\n";

        assertThat(service.importBooks(csv(content)).imported()).isEqualTo(1);
    }

    @Test
    void importBooks_troppiErrori_messaggioLimitatoADieci() {
        when(locationRepository.findAll()).thenReturn(List.of());
        StringBuilder sb = new StringBuilder(BOOKS_HEADER).append('\n');
        for (int i = 0; i < 12; i++) {
            sb.append(",Autoro").append('\n'); // title mancante
        }

        assertThatThrownBy(() -> service.importBooks(csv(sb.toString())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 11: title mancante")
                .hasMessageContaining("… e altri 2 errori");
        verify(bookRepository, never()).save(any());
    }

    @Test
    void importBooks_roundTripDallExport() {
        Book original = new Book("Oroverde", "Adichie, Nnedi", null, LocalDate.of(2022, 5, 12),
                "Fantascienza", BookStatus.CHECKED_OUT);
        original.setCopies(2);
        original.setLanguage("English");
        original.setDescription("Un monastero, \"misteri\" e un omicidio\ncon molti complotti");
        when(bookRepository.findAll()).thenReturn(List.of(original));
        when(locationRepository.findAll()).thenReturn(List.of());

        // Round-trip: il CSV exportato (già escapato) viene riusato come input
        CsvImportResponse r = service.importBooks(csv(service.exportBooks().substring(1)));

        assertThat(r.imported()).isEqualTo(1);
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(captor.capture());
        Book imported = captor.getValue();
        assertThat(imported.getTitle()).isEqualTo(original.getTitle());
        assertThat(imported.getAuthor()).isEqualTo(original.getAuthor());
        assertThat(imported.getGenre()).isEqualTo(original.getGenre());
        assertThat(imported.getLanguage()).isEqualTo(original.getLanguage());
        assertThat(imported.getCopies()).isEqualTo(2);
        assertThat(imported.getStatus()).isEqualTo(BookStatus.CHECKED_OUT);
        assertThat(imported.getDescription()).isEqualTo(original.getDescription());
    }

    // --- Import iscritti ---

    @Test
    void importMembers_righeValidateConDefaults() {
        String content = MEMBERS_HEADER + "\n"
                + "Maria,Verdi,m@example.com,FALSE,2023-05-10\n"
                + "Paolo,Gialli,p@example.com,,\n";

        CsvImportResponse r = service.importMembers(csv(content));

        assertThat(r.imported()).isEqualTo(2);
        ArgumentCaptor<Member> captor = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository, times(2)).save(captor.capture());
        Member m1 = captor.getAllValues().get(0);
        assertThat(m1.isActive()).isFalse();
        assertThat(m1.getRegistrationDate()).isEqualTo(LocalDate.of(2023, 5, 10));
        Member m2 = captor.getAllValues().get(1);
        assertThat(m2.isActive()).isTrue(); // vuoto → true
        assertThat(m2.getRegistrationDate()).isEqualTo(LocalDate.now()); // vuoto → oggi
    }

    @Test
    void importMembers_righeInvalide_400ENessunDatoImportato() {
        String content = MEMBERS_HEADER + "\n"
                + ",Senza Nome,bad-email\n"
                + "Carmen,,c@x.it,,2026-02-30\n";

        assertThatThrownBy(() -> service.importMembers(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: firstName mancante")
                .hasMessageContaining("Riga 2: email \"bad-email\" non valida")
                .hasMessageContaining("Riga 3: lastName mancante")
                .hasMessageContaining("Riga 3: registrationDate non valida");
        verify(memberRepository, never()).save(any());
    }

    @Test
    void importMembers_activeNonValido_errore() {
        String content = MEMBERS_HEADER + "\nAnna,Neri,a@x.it,maybe,\n";

        assertThatThrownBy(() -> service.importMembers(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Riga 2: active non valida (attesa true/false)");
        verify(memberRepository, never()).save(any());
    }

    @Test
    void importMembers_colonnaObbligatoriaMancante_errore() {
        String content = "firstName,lastName,registrationDate\nX,Y,\n";

        assertThatThrownBy(() -> service.importMembers(csv(content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("colonna obbligatoria 'email' mancante");
        verify(memberRepository, never()).save(any());
    }

    @Test
    void importMembers_fileVuoto_errore() {
        assertThatThrownBy(() -> service.importMembers(csv("")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("file vuoto");
    }

    // --- Parsing CSV ---

    @Test
    void parse_gestisceCitazioniVirgoletteEaCapoNeiCampi() {
        List<List<String>> rows = CsvService.parse("a,b\n\"c,d\",\"e\"\"f\"\ng", ",");

        assertThat(rows).hasSize(3);
        assertThat(rows.get(1)).containsExactly("c,d", "e\"f");
        assertThat(rows.get(2)).containsExactly("g");
        assertThat(CsvService.parse("", ",")).isEmpty();
    }

    // --- AM12: separatore configurabile ---

    @Test
    void exportBooks_conPuntoEVirgola_usaIlSeparatoreConfigurato() {
        Book b1 = new Book("Il Nome della Rosa", "Umberto Eco", "978-88-04",
                LocalDate.of(1980, 10, 4), "Romanzo", BookStatus.AVAILABLE);
        b1.setId(1L);
        when(bookRepository.findAll()).thenReturn(List.of(b1));

        String csv = serviceWith(";").exportBooks();

        String body = csv.substring(1);
        assertThat(body).startsWith("title;author;isbn;publishedDate;genre;language;copies;status;description;location;tags\n");
        assertThat(body).contains("Il Nome della Rosa;Umberto Eco;978-88-04;1980-10-04;Romanzo;;1;AVAILABLE;;");
    }

    @Test
    void exportBooks_conPuntoEVirgola_racchiudeICampiCheLoContengono() {
        Book b1 = new Book("Vol. 1; Vol. 2", "Eco, U.", null, null, "Romanzo", BookStatus.AVAILABLE);
        b1.setId(1L);
        when(bookRepository.findAll()).thenReturn(List.of(b1));

        String csv = serviceWith(";").exportBooks();

        // Il campo col separatore va tra virgolette; con separatore `;` la virgola da sola NON è più trigger
        assertThat(csv).contains("\"Vol. 1; Vol. 2\"");
        assertThat(csv).contains("\"Vol. 1; Vol. 2\";Eco, U.;");
    }

    @Test
    void importBooks_conPuntoEVirgola_importa() {
        CsvService semi = serviceWith(";");
        String content = "title;author;isbn;publishedDate;genre;language;copies;status;description;location\n"
                + "Dune;Herbert;978-3;;Sci-fi;English;2;AVAILABLE;;\n";

        CsvImportResponse r = semi.importBooks(csv(content));

        assertThat(r.imported()).isEqualTo(1);
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(captor.capture());
        Book b = captor.getValue();
        assertThat(b.getAuthor()).isEqualTo("Herbert");
        assertThat(b.getGenre()).isEqualTo("Sci-fi");
        assertThat(b.getCopies()).isEqualTo(2);
        assertThat(b.getStatus()).isEqualTo(BookStatus.AVAILABLE);
    }

    @Test
    void exportImport_roundTripConPuntoEVirgola() {
        Book original = new Book("Oroverde", "Adichie; Nnedi", null, LocalDate.of(2022, 5, 12),
                "Fantascienza", BookStatus.CHECKED_OUT);
        original.setCopies(2);
        original.setDescription("Un monastero; \"misteri\" e un omicidio\ncon molti complotti");
        when(bookRepository.findAll()).thenReturn(List.of(original));
        when(locationRepository.findAll()).thenReturn(List.of());

        CsvService semi = serviceWith(";");
        CsvImportResponse r = semi.importBooks(csv(semi.exportBooks().substring(1)));

        assertThat(r.imported()).isEqualTo(1);
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(captor.capture());
        Book imported = captor.getValue();
        assertThat(imported.getAuthor()).isEqualTo("Adichie; Nnedi");
        assertThat(imported.getDescription()).isEqualTo(original.getDescription());
        assertThat(imported.getCopies()).isEqualTo(2);
        assertThat(imported.getStatus()).isEqualTo(BookStatus.CHECKED_OUT);
    }

    @Test
    void parse_conPuntoEVirgola_sparaLeColonne() {
        List<List<String>> rows = CsvService.parse("a;b\n\"c;d\";\"e\"\"f\"\ng", ";");

        assertThat(rows).hasSize(3);
        assertThat(rows.get(1)).containsExactly("c;d", "e\"f");
        assertThat(rows.get(2)).containsExactly("g");
    }
}
