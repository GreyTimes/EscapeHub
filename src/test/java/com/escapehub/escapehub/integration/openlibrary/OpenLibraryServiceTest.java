package com.escapehub.escapehub.integration.openlibrary;

import com.escapehub.escapehub.integration.openlibrary.client.OpenLibraryClient;
import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryApiSearchResponse;
import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryBookResult;
import com.escapehub.escapehub.integration.openlibrary.service.OpenLibraryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenLibraryServiceTest {

    @Mock
    private OpenLibraryClient openLibraryClient;

    @InjectMocks
    private OpenLibraryService openLibraryService;

    @Test
    void searchBooks_mapsMultipleResultsToNormalizedDtos() {
        OpenLibraryApiSearchResponse apiResponse = new OpenLibraryApiSearchResponse(
                2,
                List.of(
                        new OpenLibraryApiSearchResponse.Doc(
                                "/works/OL27448W", "The Lord of the Rings", List.of("J.R.R. Tolkien"), 1954, 320),
                        new OpenLibraryApiSearchResponse.Doc(
                                "/works/OL262758W", "The Hobbit", List.of("J.R.R. Tolkien"), 1937, 250)
                )
        );
        when(openLibraryClient.searchBooks("Tolkien", 5)).thenReturn(apiResponse);

        List<OpenLibraryBookResult> results = openLibraryService.searchBooks("Tolkien");

        assertThat(results).hasSize(2);
        assertThat(results.get(0)).isEqualTo(
                new OpenLibraryBookResult("/works/OL27448W", "The Lord of the Rings", List.of("J.R.R. Tolkien"), 1954, 320));
        assertThat(results.get(1).title()).isEqualTo("The Hobbit");
    }

    @Test
    void searchBooks_returnsEmptyListWhenNoResults() {
        when(openLibraryClient.searchBooks("unknownbook", 5))
                .thenReturn(new OpenLibraryApiSearchResponse(0, Collections.emptyList()));

        List<OpenLibraryBookResult> results = openLibraryService.searchBooks("unknownbook");

        assertThat(results).isEmpty();
    }

    @Test
    void searchBooks_returnsEmptyListWhenQueryIsBlank() {
        List<OpenLibraryBookResult> results = openLibraryService.searchBooks("   ");

        assertThat(results).isEmpty();
        verifyNoInteractions(openLibraryClient);
    }

    @Test
    void searchBooks_handlesMissingOptionalFields() {
        OpenLibraryApiSearchResponse apiResponse = new OpenLibraryApiSearchResponse(
                1,
                List.of(new OpenLibraryApiSearchResponse.Doc(
                        "/works/OL12345W", "Untitled Mystery", null, null, null))
        );
        when(openLibraryClient.searchBooks("mystery", 5)).thenReturn(apiResponse);

        List<OpenLibraryBookResult> results = openLibraryService.searchBooks("mystery");

        assertThat(results).hasSize(1);
        OpenLibraryBookResult book = results.get(0);
        assertThat(book.workKey()).isEqualTo("/works/OL12345W");
        assertThat(book.title()).isEqualTo("Untitled Mystery");
        assertThat(book.authors()).isEmpty();
        assertThat(book.firstPublishYear()).isNull();
        assertThat(book.editionCount()).isNull();
    }
}