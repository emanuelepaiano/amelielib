package com.emanuelepaiano.amelielib.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * AM5 (TAM5.1): corpo di {@code POST /api/admin/backup/import}.
 * Le quattro sezioni (books, members, loans, users) sono obbligatorie
 * (possono essere array vuoti). Le date sono stringhe ISO-8601, validate
 * riga per riga in {@code BackupService} (errore → 400 con dettaglio per riga,
 * nessun dato viene importato). Gli ID nel backup sono quelli di origine
 * (stabili): all'import le entità vengono riassegnate gli ID dal database
 * e i riferimenti dei prestiti vengono rimappati sugli ID importati.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BackupImportRequest(
        List<BookImport> books,
        List<MemberImport> members,
        List<LoanImport> loans,
        List<UserImport> users) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BookImport(Long id, String title, String author, String isbn,
                             String publishedDate, String genre, String status,
                             Integer copies, String language, List<String> tags) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MemberImport(Long id, String firstName, String lastName, String email,
                               String phone, String street, String zipCode,
                               String city, String province,
                               String registrationDate, Boolean active) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LoanImport(Long id, Long bookId, Long memberId,
                             String checkoutDate, String dueDate, String returnDate,
                             String status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserImport(Long id, String username, String role, Boolean active,
                             String salt, String passwordHash, String avatar,
                             String createdAt) {
    }
}
