package se.havochvatten.symphony.security;

import io.quarkus.security.credential.PasswordCredential;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Principal names are the owner key of every stored scenario, area and setting, so the same person must always get
 * the same name, however the login was typed.
 */
@QuarkusTest
class OwnerNameAugmentorTest {

    private final OwnerNameAugmentor augmentor = new OwnerNameAugmentor();

    @Test
    void canonicalLowerCases() {
        assertEquals("anna", OwnerNameAugmentor.canonical("ANNA"));
        assertEquals("anna", OwnerNameAugmentor.canonical("anna"));
    }

    @Test
    void canonicalDropsSpacesAroundTheName() {
        assertEquals("anna", OwnerNameAugmentor.canonical("anna "));
        assertEquals("anna", OwnerNameAugmentor.canonical(" Anna"));
        assertEquals("anna lind", OwnerNameAugmentor.canonical("Anna Lind "));
    }

    @Test
    void anonymousIdentityIsUntouched() {
        SecurityIdentity anonymous = QuarkusSecurityIdentity.builder().setAnonymous(true).build();

        assertSame(anonymous, augment(anonymous));
    }

    @Test
    void rolesAndAttributesSurvive() {
        PasswordCredential credential = new PasswordCredential("secret".toCharArray());
        SecurityIdentity identity = QuarkusSecurityIdentity.builder()
            .setPrincipal(new QuarkusPrincipal("ANNA"))
            .addRoles(Set.of("GRP_SYMPHONY", "GRP_SYMPHONY_ADMIN"))
            .addAttribute("origin", "directory")
            .addCredential(credential)
            .build();

        SecurityIdentity augmented = augment(identity);

        assertEquals("anna", augmented.getPrincipal().getName());
        assertEquals(Set.of("GRP_SYMPHONY", "GRP_SYMPHONY_ADMIN"), augmented.getRoles());
        assertEquals(identity.getAttributes(), augmented.getAttributes());
        assertEquals(Set.of(credential), augmented.getCredentials());
    }

    @Test
    @TestSecurity(user = "ANNA", roles = "GRP_SYMPHONY", augmentors = OwnerNameAugmentor.class)
    void testSecurityIdentityIsCanonicalisedWhenAugmentorIsListed() {
        given()
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("anna"));
    }

    private SecurityIdentity augment(SecurityIdentity identity) {
        return augmentor.augment(identity, null).await().indefinitely();
    }
}
