package se.havochvatten.symphony.quarkus;

import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Polygons and GeoPackages up to 10 MB are accepted, as WildFly accepted them; larger bodies are refused with 413.
 * The polygons are a small user-defined area padded with JSON whitespace to the size under test. The uploaded files
 * hold only zeros: the check that refuses them as not being a GeoPackage comes after the size limit.
 */
@QuarkusTest
class BodySizeLimitTest {
    private static final int MB = 1024 * 1024;
    private static final String AREA = "{\"name\": \"Large area\", \"description\": \"Padded to size\", "
        + "\"polygon\": {\"type\": \"Feature\", \"properties\": {}, \"geometry\": " + DbRows.SQUARE + "}";

    @TestHTTPResource("service/user/area")
    URL area;

    @TestHTTPResource("service/user/area/import")
    URL areaImport;

    @Test
    void nineMegabyteBodyIsNotRejectedForSize() {
        Response response = given()
            .auth().preemptive().basic("testuser", "test-password")
            .contentType("application/json")
            .body(body(9 * MB))
            .when().post("/service/user/area");

        assertEquals(201, response.statusCode());
        given().auth().preemptive().basic("testuser", "test-password")
            .when().delete("/service/user/area/" + response.jsonPath().getInt("id"))
            .then().statusCode(204);
    }

    @Test
    void elevenMegabyteBodyIs413() throws Exception {
        assertIs413(statusLine(area, "application/json", body(11 * MB)));
    }

    /** The limit counts the whole body, so there is room left for the headers of the file's part. */
    @Test
    void uploadJustUnderTenMegabytesReachesTheGeoPackageCheck() {
        Response response = given()
            .auth().preemptive().basic("testuser", "test-password")
            .multiPart("package", "areas.gpkg", new byte[10 * MB - 1024])
            .when().post("/service/user/area/import");

        assertEquals(400, response.statusCode());
        assertEquals("NOT_A_GEOPACKAGE", response.jsonPath().getString("errorCode"));
    }

    @Test
    void uploadOverTenMegabytesIs413() throws Exception {
        String boundary = "areas-boundary";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(("--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"package\"; filename=\"areas.gpkg\"\r\n"
            + "Content-Type: application/octet-stream\r\n"
            + "\r\n").getBytes(StandardCharsets.US_ASCII));
        body.writeBytes(new byte[10 * MB]);
        body.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.US_ASCII));

        assertIs413(statusLine(areaImport, "multipart/form-data; boundary=" + boundary, body.toByteArray()));
    }

    private static void assertIs413(String statusLine) {
        assertTrue(statusLine != null && statusLine.startsWith("HTTP/1.1 413"), "status line: " + statusLine);
    }

    /**
     * The first line of the answer to a POST by testuser. Sent over a plain socket: the server answers 413 as soon as
     * it sees the Content-Length and closes the connection, and an HTTP client that only reads after sending the whole
     * body fails with a broken pipe instead. The body is still sent, from another thread, as a browser would.
     */
    private static String statusLine(URL url, String contentType, byte[] body) throws Exception {
        String credentials = Base64.getEncoder()
            .encodeToString("testuser:test-password".getBytes(StandardCharsets.UTF_8));
        String head = "POST " + url.getPath() + " HTTP/1.1\r\n"
            + "Host: " + url.getHost() + ":" + url.getPort() + "\r\n"
            + "Authorization: Basic " + credentials + "\r\n"
            + "Content-Type: " + contentType + "\r\n"
            + "Content-Length: " + body.length + "\r\n"
            + "\r\n";

        try (Socket socket = new Socket(url.getHost(), url.getPort())) {
            socket.setSoTimeout(30_000);
            OutputStream out = socket.getOutputStream();
            out.write(head.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            Thread sender = new Thread(() -> {
                try {
                    out.write(body);
                    out.flush();
                } catch (IOException e) {
                    // The server closed the connection after its answer.
                }
            });
            sender.start();

            String statusLine = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII)).readLine();

            socket.close();
            sender.join(30_000);
            return statusLine;
        }
    }

    /** {@link #AREA} padded with spaces before its closing brace to exactly {@code size} bytes. */
    private static byte[] body(int size) {
        byte[] area = AREA.getBytes(StandardCharsets.UTF_8);
        byte[] body = new byte[size];
        System.arraycopy(area, 0, body, 0, area.length);
        for (int i = area.length; i < size - 1; i++)
            body[i] = ' ';
        body[size - 1] = '}';
        return body;
    }
}
