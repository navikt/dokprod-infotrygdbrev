package no.nav.dokprod.infotrygdbrev.config;

import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Bdok100TestWorkspace implements AutoCloseable {

	private final Path root;
	private final Path input;
	private final Path staticInput;

	public Bdok100TestWorkspace() throws IOException {
		root = Files.createTempDirectory("bdok100-itest-");
		input = root.resolve("input");
		staticInput = input.resolve("static");
		reset();
	}

	public void reset() throws IOException {
		FileUtils.cleanDirectory(root.toFile());
		Files.createDirectories(staticInput);
	}

	public Path input() {
		return input;
	}

	public Path staticInput() {
		return staticInput;
	}

	@Override
	public void close() throws IOException {
		FileUtils.deleteDirectory(root.toFile());
	}
}
