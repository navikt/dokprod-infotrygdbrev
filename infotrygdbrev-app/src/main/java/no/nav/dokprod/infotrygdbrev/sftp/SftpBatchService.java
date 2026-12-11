package no.nav.dokprod.infotrygdbrev.sftp;

import lombok.extern.slf4j.Slf4j;
import no.nav.dokprod.infotrygdbrev.batch.Bdok100JobService;
import no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper;
import no.nav.dokprod.infotrygdbrev.bdok100.config.Bdok100BatchParameters;
import no.nav.dokprod.infotrygdbrev.bdok100.config.DokprodInfotrygdbrevProperties;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static no.nav.brevogarkiv.batch.common.CommonBatchInputParameters.START_TIME_KEY;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.JOURNALDATA_CSV;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.LINJEDATA_TXT;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.READY_FILE_NAME;
import static no.nav.dokprod.infotrygdbrev.common.BDOKCommonBatchInputParameters.CLEAN_KEY;

@Slf4j
@Service
public class SftpBatchService {

	private static final String STARTED_FILE_PREFIX = "started-";
	private static final String MARKER_FILE_SUFFIX = ".txt";

	private final SftpFileService sftpFileService;
	private final SftpToLocalFileStagingService stagingService;
	private final Bdok100JobService jobService;
	private final Bdok100BatchParameters batchParameters;
	private final DokprodInfotrygdbrevProperties dokprodInfotrygdbrevProperties;

	public SftpBatchService(
			SftpFileService sftpFileService,
			SftpToLocalFileStagingService stagingService,
			DokprodInfotrygdbrevProperties dokprodInfotrygdbrevProperties,
			Bdok100JobService jobService,
			Bdok100BatchParameters batchParameters
	) {
		this.sftpFileService = sftpFileService;
		this.stagingService = stagingService;
		this.jobService = jobService;
		this.batchParameters = batchParameters;
		this.dokprodInfotrygdbrevProperties = dokprodInfotrygdbrevProperties;
	}

	@Scheduled(cron = "${dokprod.infotrygdbrev.batch.cron}")
	public Optional<JobExecution> startBatchIfReady() throws JobExecutionException {
		Set<String> basedirs = sftpFileService.listBaseDirs();
		Set<String> remoteFiles = sftpFileService.listFiles(dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory());
		Set<String> remoteOutputFiles = sftpFileService.listFiles(dokprodInfotrygdbrevProperties.sftp().remoteOutputDirectory());
		Set<String> behandletFiles = sftpFileService.listFiles(dokprodInfotrygdbrevProperties.sftp().remoteProcessedDirectory() + "/" + "bdok100-behandlet-2026-12-01_11-18-04");
		log.debug("bdok100 found files. dirs: {} files: {} {} {}", basedirs, remoteFiles, remoteOutputFiles, behandletFiles);
		if (!remoteFiles.contains(READY_FILE_NAME) || dokprodInfotrygdbrevProperties.resetStartedJobs()) {
			if (!remoteFiles.isEmpty()) {
				log.debug("bdok100 found files, but no ready-marker. files: {}", remoteFiles);
				if (dokprodInfotrygdbrevProperties.resetStartedJobs()) {
					log.debug("bdok100 reset-state er true, lager ready-marker: {}", READY_FILE_NAME);
					// sftpFileService.createEmptyFile(dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + READY_FILE_NAME);
					var result = sftpFileService.moveFileIfExists(dokprodInfotrygdbrevProperties.sftp().remoteProcessedDirectory() + "/" + "bdok100-behandlet-2026-12-01_11-18-04" + "/" + JOURNALDATA_CSV,
						dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + JOURNALDATA_CSV);
					if (!result) log.warn("bdok100 mv {} {} feilet", dokprodInfotrygdbrevProperties.sftp().remoteProcessedDirectory() + "/" + "bdok100-behandlet-2026-12-01_11-18-04" + "/" + JOURNALDATA_CSV,
						dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + JOURNALDATA_CSV);
					result = sftpFileService.moveFileIfExists(dokprodInfotrygdbrevProperties.sftp().remoteProcessedDirectory() + "/" + "bdok100-behandlet-2026-12-01_11-18-04" + "/" + LINJEDATA_TXT,
						dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + LINJEDATA_TXT);
					if (!result) log.warn("bdok100 mv {} {} feilet", dokprodInfotrygdbrevProperties.sftp().remoteProcessedDirectory() + "/" + "bdok100-behandlet-2026-12-01_11-18-04" + "/" + LINJEDATA_TXT,
						dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + LINJEDATA_TXT);
				}
			} else {
				Set<String> remoteIncludingDirs = sftpFileService.listBaseDirs();
				log.debug("bdok100 found no files on sftp: ls: {}", remoteIncludingDirs);
			}
			return Optional.empty();
		}
		if (dokprodInfotrygdbrevProperties.resetStartedJobs()) {
			remoteFiles.stream()
				.filter(filename -> filename.startsWith(STARTED_FILE_PREFIX))
				.peek(filename -> log.info("bdok100 Deleting previous batch claim {}", filename))
				.map(filename -> dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + filename)
				.forEach(sftpFileService::deleteFile);
			log.info("bdok100 resetStartedJobs=true, will not process any files");
		} else {
			var previousStartedMarker = remoteFiles.stream().filter(fileName -> fileName.startsWith(STARTED_FILE_PREFIX)).findAny();
			if (previousStartedMarker.isPresent()) {
				log.error("bdok100 aborted! A previous job has already claimed this round, marker: {}", previousStartedMarker.get());
				return Optional.empty();
			}
		}

		stageFiles(remoteFiles);
		Date startTime = new Date();
		String startedFileName = startedFileName(startTime);
		sftpFileService.createEmptyFile(dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + startedFileName);
		log.info("bdok100 starting, files staged, claimed round with marker: {}", startedFileName);
		JobExecution jobExecution = jobService.start(
				new JobParametersBuilder()
						.addDate(START_TIME_KEY, startTime)
						.addJobParameter(CLEAN_KEY, dokprodInfotrygdbrevProperties.resetStartedJobs(), Boolean.class)
						.toJobParameters());
		if (jobExecution.getStatus() == BatchStatus.COMPLETED) {
			sftpFileService.deleteFile(dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + startedFileName);
			log.info("bdok100 complete, removed marker {}", startedFileName);
		} else {
			log.error("bdok100 Something went wrong, batch status={}. Not removing batch-claiming marker: {}", jobExecution.getStatus(), startedFileName);
		}
		return Optional.of(jobExecution);
	}

	private String startedFileName(Date startTime) {
		return STARTED_FILE_PREFIX + FilenameHelper.formatDateToSeconds(startTime) + MARKER_FILE_SUFFIX;
	}

	private void stageFiles(Set<String> remoteFiles) {
		Map<String, Path> filesToStage = batchfilesToLocalPaths();
		Set<String> missingFiles = filesToStage.keySet().stream()
				.filter(fileName -> !remoteFiles.contains(fileName))
				.collect(Collectors.toSet());
		if (!missingFiles.isEmpty()) {
			throw new IllegalStateException("SFTP ready marker found, but required files are missing: " + missingFiles);
		}

		stagingService.prepareLocalWorkspace();
		filesToStage.forEach((fileName, target) -> stagingService.stageFile(dokprodInfotrygdbrevProperties.sftp().remoteInputDirectory() + "/" + fileName, target));

		log.info("bdok100 Staged {} SFTP files in local workspace {}", filesToStage.size(), batchParameters.inputFileLocation().getParent());
	}

	private Map<String, Path> batchfilesToLocalPaths() {
		return Map.of(
			FilenameHelper.JOURNALDATA_CSV, batchParameters.inputFileLocation().resolve(FilenameHelper.JOURNALDATA_CSV),
			FilenameHelper.LINJEDATA_TXT, batchParameters.inputFileLocation().resolve(FilenameHelper.LINJEDATA_TXT),
			FilenameHelper.KONTOR_CSV, batchParameters.staticInputFileLocation().resolve(FilenameHelper.KONTOR_CSV),
			FilenameHelper.VEDLEGG_CSV, batchParameters.staticInputFileLocation().resolve(FilenameHelper.VEDLEGG_CSV)
		);
	}
}
