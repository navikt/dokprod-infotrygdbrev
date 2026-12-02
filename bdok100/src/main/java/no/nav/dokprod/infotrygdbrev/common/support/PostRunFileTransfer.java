package no.nav.dokprod.infotrygdbrev.common.support;

import java.io.InputStream;

/** Relative target paths are resolved from the SFTP login directory. */
public interface PostRunFileTransfer {

	boolean moveFileIfExists(String sourceFileName, String targetPath);

	void uploadContent(InputStream content, String fileName);
}
