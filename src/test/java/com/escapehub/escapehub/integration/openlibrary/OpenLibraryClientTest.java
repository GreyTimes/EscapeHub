package com.escapehub.escapehub.integration.openlibrary;

import com.escapehub.escapehub.integration.openlibrary.client.OpenLibraryClient;
import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryApiSearchResponse;
import com.escapehub.escapehub.integration.openlibrary.exception.OpenLibraryIntegrationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenLibraryClientTest {

    private MockRestServiceServer mockServer;
    private OpenLibraryClient openLibraryClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        this.mockServer = MockRestServiceServer.bindTo(builder).build();
        this.openLibraryClient = new OpenLibraryClient(builder.build());
    }

    @Test
    void searchBooks_returnsParsedResults() {
        String jsonFixture = """
                {
                  "numFound": 2,
                  "docs": [
                    {
                      "key": "/works/OL27448W",
                      "title": "The Lord of the Rings",
                      "author_name": ["J.R.R. Tolkien"],
                      "first_publish_year": 1954,
                      "edition_count": 320
                    },
                    {
                      "key": "/works/OL262758W",
                      "title": "The Hobbit",
                      "author_name": ["J.R.R. Tolkien"],
                      "first_publish_year": 1937,
                      "edition_count": 250
                    }
                  ]
                }
                """;

        mockServer.expect(requestTo(containsString("/search.json")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(jsonFixture, MediaType.APPLICATION_JSON));

        OpenLibraryApiSearchResponse response = openLibraryClient.searchBooks("Tolkien", 5);

        assertThat(response.numFound()).isEqualTo(2);
        assertThat(response.docs()).hasSize(2);
        assertThat(response.docs().get(0).key()).isEqualTo("/works/OL27448W");
        assertThat(response.docs().get(0).title()).isEqualTo("The Lord of the Rings");
        assertThat(response.docs().get(0).authorName()).containsExactly("J.R.R. Tolkien");
        assertThat(response.docs().get(0).firstPublishYear()).isEqualTo(1954);
        assertThat(response.docs().get(0).editionCount()).isEqualTo(320);
        mockServer.verify();
    }

    @Test
    void searchBooks_throwsExceptionOnHttp4xx() {
        mockServer.expect(requestTo(containsString("/search.json")))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> openLibraryClient.searchBooks("bad", 5))
                .isInstanceOf(OpenLibraryIntegrationException.class)
                .hasMessageContaining("HTTP 400");
        mockServer.verify();
    }

    @Test
    void searchBooks_throwsExceptionOnHttp5xx() {
        mockServer.expect(requestTo(containsString("/search.json")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> openLibraryClient.searchBooks("tolkien", 5))
                .isInstanceOf(OpenLibraryIntegrationException.class)
                .hasMessageContaining("HTTP 503");
        mockServer.verify();
    }

    @Test
    void searchBooks_throwsExceptionOnTimeout() {
        mockServer.expect(requestTo(containsString("/search.json")))
                .andRespond(request -> {
                    throw new SocketTimeoutException("Read timed out");
                });

        assertThatThrownBy(() -> openLibraryClient.searchBooks("tolkien", 5))
                .isInstanceOf(OpenLibraryIntegrationException.class)
                .hasMessageContaining("timed out");
        mockServer.verify();
    }

    @Test
    void searchBooks_throwsExceptionOnInvalidJson() {
        mockServer.expect(requestTo(containsString("/search.json")))
                .andRespond(withSuccess("{not-valid-json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> openLibraryClient.searchBooks("tolkien", 5))
                .isInstanceOf(OpenLibraryIntegrationException.class)
                .hasMessageContaining("parse");
        mockServer.verify();
    }
}