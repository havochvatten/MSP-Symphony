package se.havochvatten.symphony.service;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
public class PropertiesService {
    private static final Logger LOG = Logger.getLogger(PropertiesService.class.getName());
    private static final String DEFAULTS_RESOURCE = "/symphony-global.properties";
    private static String GLOBAL_PROPERTIES = "/app/config/symphony/symphony-global.properties";

    private final java.util.Properties props = new Properties(); // java.util.Properties is thread-safe

    // Loaded in @PostConstruct rather than in the constructor: the client proxy runs the constructor too, which would
    // read and log the files twice. Tests without a container call load() themselves.
    @PostConstruct
    public void load() {
        Properties defaults = new Properties();

        String override = System.getProperty("se.symphony.global");

        if (override != null) {
            GLOBAL_PROPERTIES = override;
            LOG.config("Trying to use " + GLOBAL_PROPERTIES + " as property");
        }

        try {
            defaults.load(this.getClass().getResourceAsStream(DEFAULTS_RESOURCE));
        } catch (IOException ex) {
            LOG.log(Level.SEVERE, "Could not read default Symphony properties", ex);
        }

        props.putAll(defaults);
        LOG.log(Level.CONFIG, () -> String.format("Properties defaults: %d", defaults.size()));
        try (FileInputStream inputStream = new FileInputStream(GLOBAL_PROPERTIES)) {
            // Merge user properties with default properties
            LOG.config("Loading overrides");
            props.load(inputStream);
        } catch (IOException ex) {
            LOG.config("No user properties, using defaults only");
        }
        LOG.log(Level.CONFIG, () -> String.format("Properties with overrides: %d", props.size()));

    }

    public String getProperty(String name) {
        return props.getProperty(name);
    }

    public int getPropertyAsInt(String name) {
        return Integer.parseInt(getProperty(name));
    }

    public int getPropertyAsInt(String name, int fallback) {
        return props.containsKey(name) ? getPropertyAsInt(name) : fallback;
    }

    public double getPropertyAsDouble(String name) {
        return Double.parseDouble(getProperty(name));
    }

    public double getPropertyAsDouble(String name, double fallback) {
        return props.containsKey(name) ? getPropertyAsDouble(name) : fallback;
    }


    // TODO Add API using Optional instead?
    public String getProperty(String name, String fallback) {
        return props.containsKey(name) ? props.getProperty(name) : fallback;
    }

    public boolean getPropertyAsBool(String name) {
        return Boolean.parseBoolean(getProperty(name));
    }

    public boolean getPropertyAsBool(String name, boolean fallback) {
        return props.containsKey(name) ? getPropertyAsBool(name) : fallback;
    }
}
