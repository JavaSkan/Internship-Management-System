package Internship.Management.System;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.beans.factory.annotation.Autowired;
import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImsApplicationTests {

	@LocalServerPort
	private int port;

	@Autowired
	private DataSource dataSource;

	@Test
	void contextLoads() {
	}

	@Test
	void servesStaticAssetsAndNegotiatesTheMessage() throws Exception {
		assertTrue(get("/", "text/html").contains("id=\"test-message\""));
		assertTrue(get("/css/style.css", "text/css").contains(".page-shell"));
		assertTrue(get("/js/main.js", "*/*").contains("fetch(\"/api/message\""));
		String message = get("/api/message", "text/plain");
		assertFalse(message.isBlank());
		assertEquals(message, get("/api/message", "*/*"));
		assertEquals(message, new tools.jackson.databind.ObjectMapper().readTree(get("/api/message", "application/json"))
				.path("message").asText());
	}

	@Test
	void numericControllerRoutesLeaveStaticPagesReachable() throws Exception {
		assertTrue(get("/offers/list.html", "text/html").contains("id=\"offers-heading\""));
		assertTrue(get("/offers/form.html", "text/html").contains("id=\"offer-publication\""));
		assertTrue(get("/companies/details.html", "text/html").contains("id=\"company-name\""));
		assertTrue(get("/notifications/list.html", "text/html").contains("id=\"notifications\""));
	}

	@Test
	void requiresSignInForPrivateReadsAndCsrfForLogin() throws Exception {
		var client = HttpClient.newHttpClient();
		var privateRead = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/me")).build();
		assertEquals(401, client.send(privateRead, HttpResponse.BodyHandlers.discarding()).statusCode());
		var loginWithoutCsrf = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString("username=test%40example.test&password=unused"))
				.build();
		assertEquals(403, client.send(loginWithoutCsrf, HttpResponse.BodyHandlers.discarding()).statusCode());
	}

	@Test
	void canQueryConfiguredDatabase() throws Exception {
		try (var connection = dataSource.getConnection();
		     var statement = connection.prepareStatement("SELECT 1");
		     var rows = statement.executeQuery()) {
			assertTrue(rows.next());
			assertEquals(1, rows.getInt(1));
		}
	}

	private String get(String path, String accept) throws Exception {
		var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Accept", accept).build();
		var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
		assertEquals(200, response.statusCode(), path);
		return response.body();
	}

}
