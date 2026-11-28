package com.escapehub.escapehub.integration.wikidata;

import com.escapehub.escapehub.integration.wikidata.client.WikidataClient;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiEntityResponse;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiSearchResponse;
import com.escapehub.escapehub.integration.wikidata.exception.WikidataIntegrationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WikidataClientTest {

    private static final String BASE_URL = "https://www.wikidata.org/w/api.php";

    private MockRestServiceServer mockServer;
    private WikidataClient wikidataClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        mockServer = MockRestServiceServer.bindTo(builder).build();
        wikidataClient = new WikidataClient(builder.build());
    }

    @Test
    void searchEntities_returnsParsedResponse_onSuccess() {
        String jsonFixture = """
                {
                  "search": [
                    {
                      "id": "Q42",
                      "label": "Douglas Adams",
                      "description": "English writer and humorist",
                      "concepturi": "http://www.wikidata.org/entity/Q42",
                      "url": "//www.wikidata.org/wiki/Q42"
                    }
                  ]
                }
                """;

        mockServer.expect(requestTo(containsString("action=wbsearchentities")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(jsonFixture, MediaType.APPLICATION_JSON));

        WikidataApiSearchResponse response = wikidataClient.searchEntities("Douglas Adams", "en", 5);

        assertThat(response.search()).hasSize(1);
        assertThat(response.search().getFirst().id()).isEqualTo("Q42");
        assertThat(response.search().getFirst().label()).isEqualTo("Douglas Adams");
        mockServer.verify();
    }

    @Test
    void getEntity_returnsParsedResponse_onSuccess() {
        String jsonFixture = """
                {
                  "entities": {
                    "Q42": {
                      "id": "Q42",
                      "labels": {
                        "en": { "language": "en", "value": "Douglas Adams" }
                      },
                      "descriptions": {
                        "en": { "language": "en", "value": "English writer and humorist" }
                      }
                    }
                  }
                }
                """;

        mockServer.expect(requestTo(containsString("action=wbgetentities")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(jsonFixture, MediaType.APPLICATION_JSON));

        WikidataApiEntityResponse response = wikidataClient.getEntity("Q42", "en");

        assertThat(response.entities()).containsKey("Q42");
        assertThat(response.entities().get("Q42").labels().get("en").value()).isEqualTo("Douglas Adams");
        mockServer.verify();
    }

    @Test
    void searchEntities_throwsIntegrationException_onHttp4xx() {
        mockServer.expect(requestTo(containsString("action=wbsearchentities")))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> wikidataClient.searchEntities("test", "en", 5))
                .isInstanceOf(WikidataIntegrationException.class)
                .hasMessageContaining("HTTP 400");
        mockServer.verify();
    }

    @Test
    void getEntity_throwsIntegrationException_onHttp5xx() {
        mockServer.expect(requestTo(containsString("action=wbgetentities")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> wikidataClient.getEntity("Q42", "en"))
                .isInstanceOf(WikidataIntegrationException.class)
                .hasMessageContaining("HTTP 503");
        mockServer.verify();
    }

    @Test
    void searchEntities_throwsIntegrationException_onTimeout() {
        mockServer.expect(requestTo(containsString("action=wbsearchentities")))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
                });

        assertThatThrownBy(() -> wikidataClient.searchEntities("test", "en", 5))
                .isInstanceOf(WikidataIntegrationException.class)
                .hasMessageContaining("timed out");
        mockServer.verify();
    }

    @Test
    void getEntity_throwsIntegrationException_onInvalidJson() {
        mockServer.expect(requestTo(containsString("action=wbgetentities")))
                .andRespond(withSuccess("{ invalid json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> wikidataClient.getEntity("Q42", "en"))
                .isInstanceOf(WikidataIntegrationException.class)
                .hasMessageContaining("parse");
        mockServer.verify();
    }
}