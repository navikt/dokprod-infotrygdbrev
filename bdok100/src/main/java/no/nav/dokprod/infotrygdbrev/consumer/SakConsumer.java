package no.nav.dokprod.infotrygdbrev.consumer;

import org.springframework.resilience.annotation.Retryable;
import org.springframework.web.client.HttpServerErrorException;

public interface SakConsumer {
    /**
     * Finn arkivsakId basert på sakskriterier.
     *
     * @param to Sakskriterier
     * @return ArkivsakId
     */
    @Retryable(includes = HttpServerErrorException.class, maxRetries = 2)
    String finnArkivsakId(FinnArkivsakIdTo to);

    /**
     * Opprett sak basert på innholdet av {@link OpprettArkivsakTo}.
     *
     * @param to Arkivsak info
     * @return ArkivsakId for saken som ble opprettet.
     */
    String opprettArkivsak(OpprettArkivsakTo to);
}
