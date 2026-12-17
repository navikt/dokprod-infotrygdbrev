package no.nav.dokprod.infotrygdbrev.bdok100.support.readers;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;

public class LfOnlyBufferedReader extends BufferedReader {

	public LfOnlyBufferedReader(Reader source) {
		super(source);
	}

	@Override
	public String readLine() throws IOException {
		StringBuilder line = new StringBuilder();
		int character;
		while ((character = read()) != -1) {
			if (character == '\n') {
				return line.toString();
			}
			line.append((char) character);
		}
		return line.isEmpty() ? null : line.toString();
	}
}
