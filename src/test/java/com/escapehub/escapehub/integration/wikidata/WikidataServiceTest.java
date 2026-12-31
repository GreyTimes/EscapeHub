package com.escapehub.escapehub.integration.wikidata;

import com.escapehub.escapehub.integration.wikidata.client.WikidataClient;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiEntityResponse;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiSearchResponse;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataEntityDetails;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataSearchResult;
import com.escapehub.escapehub.integration.wikidata.service.WikidataService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WikidataServiceTest {

    @Mock
    private WikidataClient wikidataClient;

    @InjectMocks
    private WikidataService wikidataService;

    @Test
    void searchEntities_returnsNormalizedResults() {
        WikidataApiSearchResponse apiResponse = new WikidataApiSearchResponse(List.of(
                new WikidataApiSearchResponse.SearchItem(
                        "Q42",
                        "Douglas Adams",
                        "English writer",
                        "http://www.wikidata.org/entity/Q42",
                        "//www.wikidata.org/wiki/Q42"
                )
        ));
        when(wikidataClient.searchEntities("Douglas Adams", "en", 10)).thenReturn(apiResponse);

        List<WikidataSearchResult> results = wikidataService.searchEntities("Douglas Adams");

        assertThat(results).hasSize(1);
        assertThat(results.getFirst()).isEqualTo(new WikidataSearchResult(
                "Q42",
                "Douglas Adams",
                "English writer",
                "http://www.wikidata.org/entity/Q42"
        ));
    }

    @Test
    void searchEntities_returnsEmptyList_whenNoResultsOrBlankQuery() {
        assertThat(wikidataService.searchEntities("   ")).isEmpty();
        verifyNoInteractions(wikidataClient);

        when(wikidataClient.searchEntities("unknown", "en", 10))
                .thenReturn(new WikidataApiSearchResponse(List.of()));

        assertThat(wikidataService.searchEntities("unknown")).isEmpty();
    }

    @Test
    void searchEntities_handlesMissingOptionalFields() {
        WikidataApiSearchResponse apiResponse = new WikidataApiSearchResponse(List.of(
                new WikidataApiSearchResponse.SearchItem("Q100", "Boston", null, null, "//www.wikidata.org/wiki/Q100")
        ));
        when(wikidataClient.searchEntities("Boston", "en", 10)).thenReturn(apiResponse);

        List<WikidataSearchResult> results = wikidataService.searchEntities("Boston");

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().description()).isNull();
        assertThat(results.getFirst().entityUrl()).isEqualTo("https://www.wikidata.org/wiki/Q100");
    }

    @Test
    void getEntityDetails_returnsNormalizedDetails() {
        WikidataApiEntityResponse.EntityItem item = new WikidataApiEntityResponse.EntityItem(
                "Q42",
                null,
                Map.of("en", new WikidataApiEntityResponse.LanguageValue("en", "Douglas Adams")),
                Map.of("en", new WikidataApiEntityResponse.LanguageValue("en", "English writer"))
        );
        when(wikidataClient.getEntity("Q42", "en"))
                .thenReturn(new WikidataApiEntityResponse(Map.of("Q42", item)));

        Optional<WikidataEntityDetails> result = wikidataService.getEntityDetails("Q42");

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(new WikidataEntityDetails(
                "Q42",
                "Douglas Adams",
                "English writer",
                "https://www.wikidata.org/wiki/Q42"
        ));
    }

    @Test
    void getEntityDetails_returnsEmpty_whenEntityIsMissing() {
        WikidataApiEntityResponse.EntityItem missingItem = new WikidataApiEntityResponse.EntityItem(
                "Q999999999", "", null, null
        );
        when(wikidataClient.getEntity("Q999999999", "en"))
                .thenReturn(new WikidataApiEntityResponse(Map.of("Q999999999", missingItem)));

        assertThat(wikidataService.getEntityDetails("Q999999999")).isEmpty();
    }

    @Test
    void getEntityDetails_handlesMissingOptionalDescription() {
        WikidataApiEntityResponse.EntityItem item = new WikidataApiEntityResponse.EntityItem(
                "Q42",
                null,
                Map.of("en", new WikidataApiEntityResponse.LanguageValue("en", "Douglas Adams")),
                null
        );
        when(wikidataClient.getEntity("Q42", "en"))
                .thenReturn(new WikidataApiEntityResponse(Map.of("Q42", item)));

        Optional<WikidataEntityDetails> result = wikidataService.getEntityDetails("Q42");

        assertThat(result).isPresent();
        assertThat(result.get().label()).isEqualTo("Douglas Adams");
        assertThat(result.get().description()).isNull();
    }
}