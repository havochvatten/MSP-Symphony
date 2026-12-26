package se.havochvatten.symphony.appconfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SymphonyObjectMapperCustomizerTest {

    @Test
    void stringLengthIsUnlimited() {
        ObjectMapper mapper = new ObjectMapper();

        new SymphonyObjectMapperCustomizer().customize(mapper);

        assertEquals(Integer.MAX_VALUE, mapper.getFactory().streamReadConstraints().getMaxStringLength());
    }
}
