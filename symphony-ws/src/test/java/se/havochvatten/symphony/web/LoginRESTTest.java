package se.havochvatten.symphony.web;

import io.restassured.response.Response;
import org.junit.Test;
import se.havochvatten.symphony.dto.UserDto;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertEquals;

public class LoginRESTTest extends RESTTest {
    private static final String SESSION_COOKIE = "quarkus-credential";

    @Test
    public void login() {
        String uid = getUsername();
        Response response = formLogin(uid, getPassword());
        assertThat(response.getStatusCode(), is(200));
        String session = response.getCookie(SESSION_COOKIE);
        assertThat(session, notNullValue());

        response = given().
                when().
                cookie(SESSION_COOKIE, session).
                get(endpoint("/getuser"));
        assertThat(response.getStatusCode(), is(200));
        assertEquals(uid, response.as(UserDto.class).getUsername());
    }

    @Test
    public void loginFail() {
        Response response = formLogin(getUsername(), getPassword() + "X");
        assertThat(response.getStatusCode(), is(401));
    }

    @Test
    public void logout() {
        Response response = formLogin(getUsername(), getPassword());
        assertThat(response.getStatusCode(), is(200));
        String session = response.getCookie(SESSION_COOKIE);

        response = given().
                when().
                cookie(SESSION_COOKIE, session).
                post(endpoint("/logout"));
        assertThat(response.getStatusCode(), is(200));
        assertThat(response.getDetailedCookie(SESSION_COOKIE).getMaxAge(), is(0L));

        response = given().
                when().
                auth().
                preemptive().
                basic(getUsername(), getPassword()).
                post(endpoint("/logout"));
        assertThat(response.getStatusCode(), is(200));
    }
}
