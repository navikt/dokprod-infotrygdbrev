package no.nav.dokprod.infotrygdbrev.common.support;

import java.io.InputStream;

/** Paths are complete remote paths, relative to the SFTP login directory when not absolute. */
public interface PostRunFileTransfer {

	boolean moveFileIfExists(String sourcePath, String targetPath);

	void uploadContent(InputStream content, String targetPath);
}
