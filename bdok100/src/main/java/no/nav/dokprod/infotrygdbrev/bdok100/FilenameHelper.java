package no.nav.dokprod.infotrygdbrev.bdok100;

import static no.nav.dokprod.infotrygdbrev.bdok100.Bdok100Constants.BDOK100_AVVIKSRAPPORT_FILENAME_FORMAT;
import static no.nav.dokprod.infotrygdbrev.bdok100.Bdok100Constants.BDOK100_AVVIK_JFF_FILENAME_FORMAT;
import static no.nav.dokprod.infotrygdbrev.bdok100.Bdok100Constants.BDOK100_AVVIK_LPF_FILENAME_FORMAT;
import static no.nav.dokprod.infotrygdbrev.bdok100.Bdok100Constants.BDOK100_KONTROLLRAPPORT_FILENAME_FORMAT;
import static no.nav.dokprod.infotrygdbrev.bdok100.Bdok100Constants.FILE_DATE_FORMAT;
import static no.nav.dokprod.infotrygdbrev.bdok100.Bdok100Constants.FILE_DATE_ONLY_FORMAT;

import java.text.SimpleDateFormat;
import java.util.Date;

public class FilenameHelper {

	public static final String LINJEDATA_TXT = "linjedata.txt";
	public static final String JOURNALDATA_CSV = "journaldata.csv";
	public static final String VEDLEGG_CSV = "vedlegg.csv";
	public static final String KONTOR_CSV = "kontor.csv";
	public static final String READY_FILE_NAME = "bdok100_klar.txt";

	public static String getLPFAvvikFilename(Date startTime) {
		return String.format(BDOK100_AVVIK_LPF_FILENAME_FORMAT, formatDate(startTime));
	}

	public static String getJFFAvvikFilename(Date startTime) {
		return String.format(BDOK100_AVVIK_JFF_FILENAME_FORMAT, formatDate(startTime));
	}

	public static String getAvviksrapport(Date startTime) {
		return String.format(BDOK100_AVVIKSRAPPORT_FILENAME_FORMAT, formatDate(startTime));
	}

	public static String getKontrollrapport(Date startTime) {
		return String.format(BDOK100_KONTROLLRAPPORT_FILENAME_FORMAT, formatDate(startTime));
	}

	public static String formatDate(Date startTime) {
		return new SimpleDateFormat(FILE_DATE_ONLY_FORMAT).format(startTime);
	}

	public static String formatDateToSeconds(Date startTime) {
		return new SimpleDateFormat(FILE_DATE_FORMAT).format(startTime);
	}
}
