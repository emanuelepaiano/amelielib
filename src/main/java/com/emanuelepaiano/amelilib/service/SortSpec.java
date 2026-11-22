package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.exception.BusinessException;
import org.springframework.data.domain.Sort;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * FE6 (TFE6.1): analizza il parametro opzionale {@code sort} ({@code campo} oppure
 * {@code campo,asc|desc}) rispetto alla whitelist di campi ordinabili dell'entità.
 * Campo o direzione non valida → {@link BusinessException} (400 JSON).
 */
public final class SortSpec {

    private SortSpec() {
    }

    /**
     * Restituisce il {@link Sort} da usare con la {@code Pageable}.
     *
     * @param sort     valore del query param (es. "title,desc"); {@code null}/vuoto → nessun ordine
     * @param sortable whitelist dei campi ordinabili dell'entità (nomi esatti delle proprietà)
     */
    public static Sort parse(String sort, Set<String> sortable) {
        if (sort == null || sort.isBlank()) {
            return Sort.unsorted();
        }
        String field = sort.trim();
        String direction = "asc";
        int comma = field.lastIndexOf(',');
        if (comma >= 0) {
            direction = field.substring(comma + 1).trim().toLowerCase(Locale.ROOT);
            field = field.substring(0, comma).trim();
        }
        Sort.Direction dir;
        if (direction.equals("asc")) {
            dir = Sort.Direction.ASC;
        } else if (direction.equals("desc")) {
            dir = Sort.Direction.DESC;
        } else {
            throw new BusinessException(
                    "Direzione di ordinamento non valida: \"" + direction + "\" (aspettate asc o desc).");
        }
        if (!sortable.contains(field)) {
            throw new BusinessException("Campo non ordinabile: \"" + field + "\". Campi ammessi: "
                    + sortable.stream().sorted().collect(Collectors.joining(", ")));
        }
        return Sort.by(dir, field);
    }
}
