package se.havochvatten.symphony.util;

import org.junit.Test;
import org.slf4j.LoggerFactory;

import static org.junit.Assert.assertFalse;

public class LoggingBindingTest {

    @Test
    public void slf4jBindsToARealProvider() {
        String factory = LoggerFactory.getILoggerFactory().getClass().getName();
        assertFalse(factory, factory.contains("NOP"));
    }
}
