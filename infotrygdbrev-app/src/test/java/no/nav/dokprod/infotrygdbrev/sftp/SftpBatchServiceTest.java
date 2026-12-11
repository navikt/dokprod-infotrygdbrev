package no.nav.dokprod.infotrygdbrev.sftp;

import no.nav.dokprod.infotrygdbrev.batch.Bdok100JobService;
import no.nav.dokprod.infotrygdbrev.bdok100.config.Bdok100BatchParameters;
import no.nav.dokprod.infotrygdbrev.bdok100.config.DokprodInfotrygdbrevProperties;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;

import java.nio.file.Path;
import java.util.Date;
import java.util.Optional;
import java.util.Set;

import static no.nav.brevogarkiv.batch.common.CommonBatchInputParameters.START_TIME_KEY;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.JOURNALDATA_CSV;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.KONTOR_CSV;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.LINJEDATA_TXT;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.READY_FILE_NAME;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.VEDLEGG_CSV;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.formatDateToSeconds;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class SftpBatchServiceTest {

	private final SftpFileService sftpFileService = mock(SftpFileService.class);
	private final SftpToLocalFileStagingService stagingService = mock(SftpToLocalFileStagingService.class);
	private final DokprodInfotrygdbrevProperties properties = mock(DokprodInfotrygdbrevProperties.class);
	private final DokprodInfotrygdbrevProperties.SftpProperties sftpProperties =
		mock(DokprodInfotrygdbrevProperties.SftpProperties.class);
	private final Bdok100JobService jobService = mock(Bdok100JobService.class);
	private Bdok100BatchParameters batchParameters;
	private SftpBatchService service;

	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Before
	public void setUp() {
		when(properties.sftp()).thenReturn(sftpProperties);
		when(sftpProperties.remoteInputDirectory()).thenReturn("inbound");
		when(sftpProperties.remoteOutputDirectory()).thenReturn("output");
		Path root = temporaryFolder.getRoot().toPath();
		batchParameters = new Bdok100BatchParameters(
				root.resolve("input"),
				root.resolve("static"),
				2,
				10);
		service = new SftpBatchService(sftpFileService, stagingService, properties, jobService, batchParameters);
	}

	@Test
	public void shouldNotStartBatchWhenReadyFileIsMissing() throws Exception {
		when(sftpFileService.listFiles("inbound")).thenReturn(Set.of(JOURNALDATA_CSV));

		Optional<JobExecution> execution = service.startBatchIfReady();

		assertTrue(execution.isEmpty());
		verifyNoInteractions(stagingService, jobService);
	}

	@Test
	public void shouldRestoreFilesFromProcessedDirectoryUsingCompletePaths() throws Exception {
		when(properties.resetStartedJobs()).thenReturn(true);
		when(sftpProperties.remoteProcessedDirectory()).thenReturn("inbound/behandlet");
		when(sftpFileService.listFiles("inbound")).thenReturn(Set.of("started-previous.txt"));

		Optional<JobExecution> execution = service.startBatchIfReady();

		assertTrue(execution.isEmpty());
		String archive = "inbound/behandlet/bdok100-behandlet-2026-12-01_11-18-04/";
		verify(sftpFileService).moveFileIfExists(archive + JOURNALDATA_CSV, "inbound/" + JOURNALDATA_CSV);
		verify(sftpFileService).moveFileIfExists(archive + LINJEDATA_TXT, "inbound/" + LINJEDATA_TXT);
		verifyNoInteractions(stagingService, jobService);
	}

	@Test
	public void shouldNotStartBatchWhenStartedMarkerExists() throws Exception {
		when(sftpFileService.listFiles("inbound")).thenReturn(Set.of(
				READY_FILE_NAME,
				"started-2026-10-27_14-30-00.txt"));

		Optional<JobExecution> execution = service.startBatchIfReady();

		assertTrue(execution.isEmpty());
		verifyNoInteractions(stagingService, jobService);
		verify(sftpFileService, never()).createEmptyFile(any(String.class));
	}

	@Test
	public void shouldStageFilesAndStartBatchWhenReadyFileExists() throws Exception {
		JobExecution expectedExecution = mock(JobExecution.class);
		ArgumentCaptor<JobParameters> jobParametersCaptor = ArgumentCaptor.forClass(JobParameters.class);
		when(sftpFileService.listFiles("inbound")).thenReturn(requiredRemoteFiles());
		when(jobService.start(any(JobParameters.class))).thenReturn(expectedExecution);
		when(expectedExecution.getStatus()).thenReturn(BatchStatus.COMPLETED);

		Optional<JobExecution> execution = service.startBatchIfReady();

		assertEquals(Optional.of(expectedExecution), execution);
		verify(stagingService).prepareLocalWorkspace();
		verify(stagingService).stageFile("inbound/" + JOURNALDATA_CSV, batchParameters.inputFileLocation().resolve(JOURNALDATA_CSV));
		verify(stagingService).stageFile("inbound/" + LINJEDATA_TXT, batchParameters.inputFileLocation().resolve(LINJEDATA_TXT));
		verify(stagingService).stageFile("inbound/" + KONTOR_CSV, batchParameters.staticInputFileLocation().resolve(KONTOR_CSV));
		verify(stagingService).stageFile("inbound/" + VEDLEGG_CSV, batchParameters.staticInputFileLocation().resolve(VEDLEGG_CSV));
		verify(jobService).start(jobParametersCaptor.capture());
		Date startTime = jobParametersCaptor.getValue().getDate(START_TIME_KEY);
		assertNotNull(startTime);
		String startedFileName = "started-" + formatDateToSeconds(startTime) + ".txt";
		verify(sftpFileService).createEmptyFile("inbound/" + startedFileName);
		verify(sftpFileService).deleteFile("inbound/" + startedFileName);
		verify(sftpFileService).listFiles("output");
	}

	@Test
	public void shouldNotStageOrStartBatchWhenRequiredFileIsMissing() {
		when(sftpFileService.listFiles("inbound")).thenReturn(Set.of(
				READY_FILE_NAME,
				JOURNALDATA_CSV,
				LINJEDATA_TXT,
				KONTOR_CSV));

		IllegalStateException exception = assertThrows(
				IllegalStateException.class,
				() -> service.startBatchIfReady());

		assertThat(exception.getMessage(), containsString(VEDLEGG_CSV));
		verifyNoInteractions(stagingService, jobService);
	}

	@Test
	public void shouldNotStartBatchWhenStagingFails() {
		when(sftpFileService.listFiles("inbound")).thenReturn(requiredRemoteFiles());
		doThrow(new IllegalStateException("staging failed"))
				.when(stagingService)
				.stageFile("inbound/" + JOURNALDATA_CSV, batchParameters.inputFileLocation().resolve(JOURNALDATA_CSV));

		assertThrows(
				IllegalStateException.class,
				() -> service.startBatchIfReady());

		verifyNoInteractions(jobService);
	}

	@Test
	public void shouldNotStartBatchWhenStartedMarkerCannotBeCreated() {
		when(sftpFileService.listFiles("inbound")).thenReturn(requiredRemoteFiles());
		doThrow(new IllegalStateException("write failed"))
				.when(sftpFileService)
				.createEmptyFile(any(String.class));

		assertThrows(
				IllegalStateException.class,
				() -> service.startBatchIfReady());

		verifyNoInteractions(jobService);
	}

	@Test
	public void shouldKeepStartedMarkerWhenBatchFails() throws Exception {
		JobExecution failedExecution = mock(JobExecution.class);
		when(sftpFileService.listFiles("inbound")).thenReturn(requiredRemoteFiles());
		when(jobService.start(any(JobParameters.class))).thenReturn(failedExecution);
		when(failedExecution.getStatus()).thenReturn(BatchStatus.FAILED);

		Optional<JobExecution> execution = service.startBatchIfReady();

		assertEquals(Optional.of(failedExecution), execution);
		verify(sftpFileService, never()).deleteFile(any(String.class));
	}

	private Set<String> requiredRemoteFiles() {
		return Set.of(
				READY_FILE_NAME,
				JOURNALDATA_CSV,
				LINJEDATA_TXT,
				KONTOR_CSV,
				VEDLEGG_CSV);
	}
}
