package no.nav.dokprod.infotrygdbrev.common.support;

import no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper;
import no.nav.dokprod.infotrygdbrev.bdok100.support.DatabaseOutputService;
import no.nav.dokprod.infotrygdbrev.bdok100.support.LocalFileService;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameter;
import org.springframework.batch.core.listener.JobExecutionListener;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;

import static no.nav.brevogarkiv.batch.common.CommonBatchInputParameters.START_TIME_KEY;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.JOURNALDATA_CSV;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.LINJEDATA_TXT;
import static no.nav.dokprod.infotrygdbrev.bdok100.FilenameHelper.READY_FILE_NAME;
import static no.nav.dokprod.infotrygdbrev.common.BDOKCommonBatchInputParameters.CLEAN_KEY;

public class JobCompletionFileHandler implements JobExecutionListener {

	private static final String WARNING = "WARNING";
	private static final String COMPLETED = "COMPLETED";
	private static final String STOPPED = "STOPPED";
	private final PostRunFileTransfer fileTransfer;
	private final LocalFileService localFileService;
	private final DatabaseOutputService databaseOutputService;
	private final String inputDirectory;
	private final String outputDirectory;
	private final String processedDirectory;
	private final String failedDirectory;

	public JobCompletionFileHandler(PostRunFileTransfer fileTransfer, LocalFileService localFileService,
									DatabaseOutputService databaseOutputService,
									String inputDirectory, String outputDirectory,
									String processedDirectory, String failedDirectory) {
		this.fileTransfer = fileTransfer;
		this.localFileService = localFileService;
		this.databaseOutputService = databaseOutputService;
		this.inputDirectory = inputDirectory;
		this.outputDirectory = outputDirectory;
		this.processedDirectory = processedDirectory;
		this.failedDirectory = failedDirectory;
	}

	@Override
	public void afterJob(JobExecution jobExecution) {
		if (jobExecution.getStepExecutions().size() <= 1) {
			return;
		}
		try {
			if (isCleanOnly(jobExecution)) {
				return;
			}
			switch (jobExecution.getExitStatus().getExitCode()) {
				case COMPLETED:
				case WARNING:
					ok(jobExecution);
					break;
				case STOPPED:
					break;
				default:
					fail(jobExecution);
			}
		} catch (RuntimeException e) {
			jobExecution.setStatus(BatchStatus.FAILED);
			jobExecution.setExitStatus(ExitStatus.FAILED.addExitDescription(e));
			jobExecution.addFailureException(e);
			throw e;
		}
	}

	private void ok(JobExecution jobExecution) {
		finalizeFiles(jobExecution, processedDirectory);
		databaseOutputService.deleteForJob(jobExecution.getJobInstance().getId());
	}

	private void fail(JobExecution jobExecution) {
		finalizeFiles(jobExecution, failedDirectory);
	}

	private void finalizeFiles(JobExecution jobExecution, String targetDirectory) {
		Date startTime = (Date) jobExecution.getExecutionContext().get(START_TIME_KEY);
		String timestampedFolder = Path.of(targetDirectory)
			.resolve(jobExecution.getJobInstance().getJobName().toLowerCase()
				+ "-" + Path.of(targetDirectory).getFileName() + "-" + FilenameHelper.formatDateToSeconds(startTime))
			.toString();

		uploadDatabaseOutputFiles(jobExecution.getJobInstance().getId(), startTime);
		moveRemoteInputFiles(timestampedFolder);
		deleteLocalFiles();
	}

	private boolean isCleanOnly(JobExecution jobExecution) {
		JobParameter<Boolean> cleanOnlyParameter = (JobParameter<Boolean>) jobExecution.getJobParameters().getParameter(CLEAN_KEY);
		return cleanOnlyParameter != null && cleanOnlyParameter.value();
	}

	private void moveRemoteInputFiles(String timestampedFolder) {
		List.of(JOURNALDATA_CSV, LINJEDATA_TXT, READY_FILE_NAME)
			.forEach(fileName -> fileTransfer.moveFileIfExists(
				Path.of(inputDirectory, fileName).toString(), Path.of(timestampedFolder, fileName).toString()));
	}

	private void uploadDatabaseOutputFiles(long jobInstanceId, Date startTime) {
		for (var type : databaseOutputService.filesForJob(jobInstanceId)) {
			try (var content = databaseOutputService.openStream(jobInstanceId, type)) {
				fileTransfer.uploadContent(content, Path.of(outputDirectory, type.filename(startTime)).toString());
			} catch (IOException e) {
				throw new IllegalStateException("Failed to upload BDOK100 output " + type, e);
			}
		}
	}

	private void deleteLocalFiles() {
		localFileService.deleteLocalFiles();
	}
}
