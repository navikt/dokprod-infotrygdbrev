package no.nav.dokprod.infotrygdbrev.consumer;

import no.nav.dokprod.infotrygdbrev.consumer.pdl.PdlConsumer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.client.HttpServerErrorException;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import static no.nav.dokprod.infotrygdbrev.consumer.FinnEllerOpprettSakTo.BrukerType.ORGANISASJON;
import static no.nav.dokprod.infotrygdbrev.consumer.FinnEllerOpprettSakTo.BrukerType.PERSON;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;

@RunWith(MockitoJUnitRunner.class)
public class SakServiceTest {

	private static final String ID = "id";

	@Mock
	private SakConsumer sakConsumerMock;
	@Mock
	private PdlConsumer pdlConsumerMock;
	private AnnotationConfigApplicationContext context;
	private SakService service;

	@Before
	public void setUp() {
		context = new AnnotationConfigApplicationContext();
		context.registerBean(SakConsumer.class, () -> sakConsumerMock);
		context.registerBean(PdlConsumer.class, () -> pdlConsumerMock);
		context.register(RetryTestConfig.class);
		context.refresh();
		service = context.getBean(SakService.class);
	}

	@After
	public void tearDown() {
		context.close();
	}

	@Test
	public void shouldFindSak() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.finnArkivsakId(any())).thenReturn(ID);

		Future<String> future = service.finnEllerOpprettArkivsak(to);
		assertThat(future.get(), is(ID));
		verify(sakConsumerMock).finnArkivsakId(any());
	}

	@Test
	public void shouldCreateSakIfNotFound() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.opprettArkivsak(any())).thenReturn(ID);

		assertThat(service.finnEllerOpprettArkivsak(to).get(), is(ID));
		verify(sakConsumerMock).opprettArkivsak(any());
	}

	@Test
	public void shouldFindPersonSak() throws Exception {
		FinnEllerOpprettSakTo to = FinnEllerOpprettSakTo.builder().brukerType(PERSON).brukerId("ident").build();
		when(pdlConsumerMock.hentAktoerIdForIdent("ident")).thenReturn("aktoerId");
		when(sakConsumerMock.finnArkivsakId(any())).thenReturn(ID);

		assertThat(service.finnEllerOpprettArkivsak(to).get(), is(ID));
		verify(sakConsumerMock).finnArkivsakId(argThat(request -> "aktoerId".equals(request.getAktoerId())));
	}

	@Test
	public void shouldRetry() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.finnArkivsakId(any()))
				.thenThrow(new RuntimeException("e")).thenReturn(ID);

		assertThat(service.finnEllerOpprettArkivsak(to).get(), is(ID));
		verify(sakConsumerMock, times(2)).finnArkivsakId(any());
	}

	@Test
	public void shouldRetrySakServerErrorInService() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.finnArkivsakId(any()))
				.thenThrow(new HttpServerErrorException(INTERNAL_SERVER_ERROR)).thenReturn(ID);

		assertThat(service.finnEllerOpprettArkivsak(to).get(), is(ID));
		verify(sakConsumerMock, times(2)).finnArkivsakId(any());
	}

	@Test
	public void shouldRetryPdlServerErrorInService() throws Exception {
		FinnEllerOpprettSakTo to = FinnEllerOpprettSakTo.builder().brukerType(PERSON).brukerId("ident").build();
		when(pdlConsumerMock.hentAktoerIdForIdent("ident"))
				.thenThrow(new HttpServerErrorException(INTERNAL_SERVER_ERROR)).thenReturn("aktoerId");
		when(sakConsumerMock.finnArkivsakId(any())).thenReturn(ID);

		assertThat(service.finnEllerOpprettArkivsak(to).get(), is(ID));
		verify(pdlConsumerMock, times(2)).hentAktoerIdForIdent("ident");
		verify(sakConsumerMock).finnArkivsakId(any());
	}

	@Test
	public void shouldRetryServerErrorAtBothLayers() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.finnArkivsakId(any()))
				.thenThrow(new HttpServerErrorException(INTERNAL_SERVER_ERROR));

		Future<String> future = service.finnEllerOpprettArkivsak(to);
		ExecutionException exception = assertThrows(ExecutionException.class, future::get);
		assertThat(exception.getCause(), instanceOf(HttpServerErrorException.class));
		verify(sakConsumerMock, times(6)).finnArkivsakId(any());
	}

	@Test
	public void shouldRetryWhenCreatedSakIdIsNull() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.opprettArkivsak(any())).thenReturn(null, ID);

		assertThat(service.finnEllerOpprettArkivsak(to).get(), is(ID));
		verify(sakConsumerMock, times(2)).opprettArkivsak(any());
	}

	@Test
	public void shouldFailAfterNullSakIdRetries() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.opprettArkivsak(any())).thenReturn(null, null, ID);

		Future<String> future = service.finnEllerOpprettArkivsak(to);
		ExecutionException exception = assertThrows(ExecutionException.class, future::get);
		assertThat(exception.getCause(), instanceOf(IllegalStateException.class));
		assertThat(exception.getCause().getMessage(), is("SakService returnerte ikke sakId"));
		verify(sakConsumerMock, times(2)).opprettArkivsak(any());
	}

	@Test
	public void shouldShareRetryLimitBetweenExceptionAndNullSakId() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.finnArkivsakId(any()))
				.thenThrow(new RuntimeException("gsak failed")).thenReturn(null);
		when(sakConsumerMock.opprettArkivsak(any())).thenReturn(null, ID);

		Future<String> future = service.finnEllerOpprettArkivsak(to);
		ExecutionException exception = assertThrows(ExecutionException.class, future::get);
		assertThat(exception.getCause(), instanceOf(IllegalStateException.class));
		verify(sakConsumerMock, times(2)).finnArkivsakId(any());
		verify(sakConsumerMock).opprettArkivsak(any());
	}

	@Test
	public void shouldFailAfterRetries() throws Exception {
		FinnEllerOpprettSakTo to = organisationRequest();
		when(sakConsumerMock.finnArkivsakId(any()))
				.thenThrow(new RuntimeException("gsak failed")).thenThrow(new RuntimeException("gsak failed2")).thenReturn(ID);

		Future<String> future = service.finnEllerOpprettArkivsak(to);
		ExecutionException exception = assertThrows(ExecutionException.class, future::get);
		assertThat(exception.getCause().getMessage(), is("gsak failed2"));
		verify(sakConsumerMock, times(2)).finnArkivsakId(any());
	}

	private FinnEllerOpprettSakTo organisationRequest() {
		return FinnEllerOpprettSakTo.builder().brukerType(ORGANISASJON).brukerId("orgnr").build();
	}

	@Configuration(proxyBeanMethods = false)
	@EnableAsync
	@EnableResilientMethods
	static class RetryTestConfig {

		@Bean
		TaskExecutor gsakAsyncExecutor() {
			return new SyncTaskExecutor();
		}

		@Bean
		SakService sakService(SakConsumer sakConsumer, PdlConsumer pdlConsumer) {
			return new SakService(sakConsumer, pdlConsumer);
		}
	}
}
