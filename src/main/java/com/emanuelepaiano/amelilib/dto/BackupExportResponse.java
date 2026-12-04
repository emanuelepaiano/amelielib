package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * AM5 (TAM5.1): backup completo dei dati (books, members, loans, users)
 * con gli ID correnti (stabilii): i prestiti riferiscono gli
 * {@code bookId}/{@code memberId} del backup. Le date sono ISO-8601.
 * Gli utenti includono salt e hash SHA-256 della password (mai in chiaro)
 * e l'eventuale avatar, così la migrazione tra engine di DB è completa.
 * AM15: ogni libro include i nomi dei suoi tag (ordinati).
 */
public record BackupExportResponse(
        int version,
        LocalDateTime exportedAt,
        List<BookDto> books,
        List<MemberDto> members,
        List<LoanDto> loans,
        List<UserDto> users) {

    public record BookDto(Long id, String title, String author, String isbn,
                          LocalDate publishedDate, String genre, BookStatus status,
                          int copies, String language, List<String> tags) {
    }

    public record MemberDto(Long id, String firstName, String lastName, String email,
                            String phone, String street, String zipCode,
                            String city, String province,
                            LocalDate registrationDate, boolean active) {
    }

    public record LoanDto(Long id, Long bookId, Long memberId,
                          LocalDate checkoutDate, LocalDate dueDate, LocalDate returnDate,
                          LoanStatus status) {
    }

    public record UserDto(Long id, String username, Role role, boolean active,
                          String salt, String passwordHash, String avatar,
                          LocalDateTime createdAt) {
    }
}
