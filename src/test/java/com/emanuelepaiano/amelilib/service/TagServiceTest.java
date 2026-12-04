package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.TagRequest;
import com.emanuelepaiano.amelielib.dto.TagResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AM15 (TAG15.1): unit test (Mockito) di TagService — normalizzazione del nome
 * in minuscolo, guard di univocità (400), delete che rimuove le associazioni
 * (righe di join) dai libri che usano il tag.
 */
@ExtendWith(MockitoExtension.class)
class TagServiceTest {

    @Mock
    private TagRepository tagRepository;
    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private TagService tagService;

    @Test
    void save_nomeGiàEsistente_lanciaBusiness() {
        when(tagRepository.existsByName("fantasy")).thenReturn(true);

        assertThatThrownBy(() -> tagService.save(new TagRequest("Fantasy")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("esiste già");
    }

    @Test
    void save_nomeNuovo_salvaInMinuscolo() {
        when(tagRepository.existsByName("fantasy")).thenReturn(false);
        when(tagRepository.save(any(Tag.class))).thenAnswer(inv -> {
            Tag tag = inv.getArgument(0);
            tag.setId(4L);
            return tag;
        });
        when(bookRepository.countByTagsId(4L)).thenReturn(0L);

        TagResponse response = tagService.save(new TagRequest(" Fantasy "));

        assertThat(response.id()).isEqualTo(4L);
        assertThat(response.name()).isEqualTo("fantasy");
        assertThat(response.bookCount()).isZero();
    }

    @Test
    void findById_inesistente_lanciaResourceNotFound() {
        when(tagRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tagService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Tag non trovato");
    }

    @Test
    void update_inesistente_lanciaResourceNotFound() {
        when(tagRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tagService.update(99L, new TagRequest("X")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Tag non trovato");
    }

    @Test
    void update_nomeGiàUsatoDaAltroTag_lanciaBusiness() {
        Tag tag = new Tag("vecchio");
        tag.setId(1L);
        when(tagRepository.findById(1L)).thenReturn(Optional.of(tag));
        when(tagRepository.existsByName("nuovo")).thenReturn(true);

        assertThatThrownBy(() -> tagService.update(1L, new TagRequest("nuovo")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("esiste già");
    }

    @Test
    void update_mappaIlNomeNormalizzato() {
        Tag tag = new Tag("vecchio");
        tag.setId(1L);
        when(tagRepository.findById(1L)).thenReturn(Optional.of(tag));
        when(tagRepository.save(tag)).thenReturn(tag);
        when(bookRepository.countByTagsId(1L)).thenReturn(3L);

        TagResponse response = tagService.update(1L, new TagRequest("Nuovo"));

        assertThat(tag.getName()).isEqualTo("nuovo");
        assertThat(response.name()).isEqualTo("nuovo");
        assertThat(response.bookCount()).isEqualTo(3L);
    }

    @Test
    void delete_inesistente_lanciaResourceNotFound() {
        when(tagRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tagService.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Tag non trovato");
    }

    @Test
    void delete_rimuoveIlTagDaiLibriCheLoUsano() {
        Tag tag = new Tag("fantasy");
        tag.setId(1L);
        when(tagRepository.findById(1L)).thenReturn(Optional.of(tag));

        Book book = new Book();
        book.setId(10L);
        book.getTags().add(tag);
        when(bookRepository.findByTagsId(1L)).thenReturn(List.of(book));

        tagService.delete(1L);

        assertThat(book.getTags()).isEmpty();
        verify(tagRepository).delete(tag);
    }
}
