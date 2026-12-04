package no.nav.dokprod.infotrygdbrev.consumer;

import no.nav.dokprod.infotrygdbrev.consumer.pdl.PdlConsumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.AsyncResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.Future;

import static no.nav.dokprod.infotrygdbrev.consumer.FinnEllerOpprettSakTo.BrukerType.ORGANISASJON;
import static no.nav.dokprod.infotrygdbrev.consumer.FinnEllerOpprettSakTo.BrukerType.PERSON;

@Component
public class SakService {
	private final SakConsumer sakConsumer;
	private final PdlConsumer pdlConsumer;
	private final FinnArkivsakIdToMapper finnArkivsakIdToMapper;
	private final OpprettArkivsakToMapper opprettArkivsakToMapper;

	@Autowired
	public SakService(SakConsumer sakConsumer, PdlConsumer pdlConsumer) {
		this.sakConsumer = sakConsumer;
		this.pdlConsumer = pdlConsumer;
		this.finnArkivsakIdToMapper = new FinnArkivsakIdToMapper();
		this.opprettArkivsakToMapper = new OpprettArkivsakToMapper();
	}

	/**
	 * Finn arkivsakId. Hvis den ikke finnes, opprettet en ny arkivsak og returner arkivsakId til den nye arkivsaken.
	 *
	 * @param to Arkivsak info
	 * @return Framtidig arkivsakId for saken som ble funnet eller opprettet.
	 */
	@Async("gsakAsyncExecutor")
	@Retryable(maxRetries = 1, delay = 300)
	public Future<String> finnEllerOpprettArkivsak(FinnEllerOpprettSakTo to) {
		String sakId;
		if (PERSON.equals(to.getBrukerType())) {
			sakId = finnEllerOpprettSakPerson(to);
		} else if (ORGANISASJON.equals(to.getBrukerType())) {
			sakId = finnEllerOpprettSakOrganisasjon(to);
		} else {
			throw new SakFunctionalException("Brukertype må være PERSON eller ORGANISASJON. " + to);
		}
		if (sakId == null) {
			throw new IllegalStateException("SakService returnerte ikke sakId");
		}
		return new AsyncResult<>(sakId);
	}

	private String finnEllerOpprettSakPerson(FinnEllerOpprettSakTo to) {
		final String aktoerId = pdlConsumer.hentAktoerIdForIdent(to.getBrukerId());
		final String sakId = sakConsumer.finnArkivsakId(finnArkivsakIdToMapper.mapPerson(to, aktoerId));
		if (sakId == null) {
			return sakConsumer.opprettArkivsak(opprettArkivsakToMapper.mapPerson(to, aktoerId));
		}
		return sakId;
	}

	private String finnEllerOpprettSakOrganisasjon(FinnEllerOpprettSakTo to) {
		final String sakId = sakConsumer.finnArkivsakId(finnArkivsakIdToMapper.mapOrganisasjon(to));
		if (sakId == null) {
			return sakConsumer.opprettArkivsak(opprettArkivsakToMapper.mapOrganisasjon(to));
		}
		return sakId;
	}
}
