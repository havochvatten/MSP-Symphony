package se.havochvatten.symphony.util;

import jakarta.ws.rs.core.HttpHeaders;
import org.junit.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class RequestLocaleTest {
    private static final Locale WILDCARD = new Locale("*");

    /**
     * Headers as JAX-RS reports them: the acceptable languages ordered by quality, with a single
     * wildcard locale when the request has no Accept-Language header.
     */
    private static HttpHeaders headers(String acceptLanguage) {
        HttpHeaders headers = mock(HttpHeaders.class);
        List<Locale> acceptable = acceptLanguage == null ?
            List.of(WILDCARD) :
            Locale.LanguageRange.parse(acceptLanguage).stream()
                .map(r -> r.getRange().equals("*") ? WILDCARD : Locale.forLanguageTag(r.getRange()))
                .toList();
        when(headers.getAcceptableLanguages()).thenReturn(acceptable);
        return headers;
    }

    @Test public void usesFirstAcceptableLanguage() {
        assertEquals(new Locale("sv", "SE"), RequestLocale.of(headers("sv-SE,en;q=0.8")));
    }

    @Test public void fallsBackToDefaultForWildcard() {
        assertEquals(Locale.getDefault(), RequestLocale.of(headers("*")));
    }

    @Test public void fallsBackToDefaultWhenHeaderMissing() {
        assertEquals(Locale.getDefault(), RequestLocale.of(headers(null)));
    }
}
