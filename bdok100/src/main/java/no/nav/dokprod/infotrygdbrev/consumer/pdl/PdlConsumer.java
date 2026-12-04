package no.nav.dokprod.infotrygdbrev.consumer.pdl;

import org.springframework.resilience.annotation.Retryable;
import org.springframework.web.client.HttpServerErrorException;

/**
 * https://navikt.github.io/pdl
 *
 */
public interface PdlConsumer {
    /**
     * Henter aktørId for ident
     *
     * https://navikt.github.io/pdl/#_hentidenter
     *
     * @param ident AktørId eller folkeregisterident
     * @return Aktørid for ident
     */
    @Retryable(includes = HttpServerErrorException.class, maxRetries = 2)
    String hentAktoerIdForIdent(final String ident);
}
