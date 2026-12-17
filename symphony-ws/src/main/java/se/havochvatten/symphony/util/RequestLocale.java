package se.havochvatten.symphony.util;

import jakarta.ws.rs.core.HttpHeaders;

import java.util.Locale;

public class RequestLocale {
    private RequestLocale() {}

    /**
     * The preferred locale of the request, with the semantics of the servlet {@code getLocale()}:
     * the first acceptable language that is not the wildcard, otherwise the server default.
     */
    public static Locale of(HttpHeaders headers) {
        return headers.getAcceptableLanguages().stream()
            .filter(locale -> !"*".equals(locale.getLanguage()))
            .findFirst()
            .orElse(Locale.getDefault());
    }
}
