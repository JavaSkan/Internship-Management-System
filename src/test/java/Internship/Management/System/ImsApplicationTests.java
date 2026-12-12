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
		assertEquals("Spring Boot is working!", get("/api/message", "text/plain"));
		assertEquals("Spring Boot is working!", get("/api/message", "*/*"));
		assertEquals("{\"message\":\"Spring Boot is working!\"}", get("/api/message", "application/json"));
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
