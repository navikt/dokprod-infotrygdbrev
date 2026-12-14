package no.nav.dokprod.infotrygdbrev.bdok100.config;

import no.nav.brevogarkiv.batch.common.LogContextListener;
import no.nav.brevogarkiv.batch.common.ProgressNotifier;
import no.nav.dokprod.infotrygdbrev.bdok100.support.KontrollrapportTasklet;
import no.nav.dokprod.infotrygdbrev.bdok100.support.RemoteReportWriter;
import no.nav.dokprod.infotrygdbrev.bdok100.config.DokprodInfotrygdbrevProperties;
import no.nav.dokprod.infotrygdbrev.bdok100.repo.Bdok100Repo;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.exception.ExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.beans.factory.annotation.Autowired;

/**
 * Configuration for the BDOK100 step that creates the kontrollrapport
 *
 */
@Configuration
public class KontrollrapportStepConfiguration {

	@Autowired
	private LogContextListener logContextListener;
	@Autowired
	private ExceptionHandler bdok100ExceptionHandler;
	@Autowired
	private ProgressNotifier bdok100BatchCounterLogger;

	@Bean
	public Step createKontrollrapportStep(KontrollrapportTasklet kontrollrapportTasklet, JobRepository jobRepository) {
		return new StepBuilder("createKontrollrapportStep", jobRepository)
				.tasklet(kontrollrapportTasklet)
				.exceptionHandler(bdok100ExceptionHandler)
				.listener(logContextListener)
				.listener(bdok100BatchCounterLogger)
				.allowStartIfComplete(true)
				.build();
	}

	@Bean
	@StepScope
	public KontrollrapportTasklet kontrollrapportTasklet(Bdok100Repo repo, RemoteReportWriter remoteReportWriter,
														 DokprodInfotrygdbrevProperties properties) {
		return new KontrollrapportTasklet(repo, remoteReportWriter, properties.sftp().remoteOutputDirectory());
	}
}
